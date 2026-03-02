package com.tariff.loader.config;

import com.tariff.loader.batch.TariffItemWriter;
import com.tariff.loader.batch.TariffLineMapper;
import com.tariff.loader.model.TariffRecord;
import lombok.extern.slf4j.Slf4j;
import org.springframework.batch.core.*;
import org.springframework.batch.core.configuration.annotation.EnableBatchProcessing;
import org.springframework.batch.core.configuration.annotation.JobBuilderFactory;
import org.springframework.batch.core.configuration.annotation.StepBuilderFactory;
import org.springframework.batch.core.launch.support.RunIdIncrementer;
import org.springframework.batch.core.partition.support.MultiResourcePartitioner;
import org.springframework.batch.core.partition.support.TaskExecutorPartitionHandler;
import org.springframework.batch.item.file.FlatFileItemReader;
import org.springframework.batch.item.file.builder.FlatFileItemReaderBuilder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.task.TaskExecutor;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import java.nio.charset.Charset;

/**
 * Spring Batch Job configuration.
 *
 * Architecture:
 * ─────────────
 *   Job: tariffLoadJob
 *     └─ Step: masterStep (partitioned)
 *           └─ Partition: single large file → read sequentially per partition thread
 *                Worker Step: workerStep
 *                  Reader  → FlatFileItemReader (fixed-length lines)
 *                  Writer  → TariffItemWriter   (JDBC batch insert to AS400)
 *
 * For a single very large file, we use a single reader with a multi-threaded step
 * (synchronized reader + concurrent writers) rather than file partitioning.
 * This is the safest and fastest approach for one file on AS400.
 */
@Slf4j
@Configuration
@EnableBatchProcessing
public class BatchConfig {

    @Autowired private JobBuilderFactory  jobBuilderFactory;
    @Autowired private StepBuilderFactory stepBuilderFactory;
    @Autowired private TariffLineMapper   tariffLineMapper;
    @Autowired private TariffItemWriter   tariffItemWriter;

    @Value("${loader.file.path}")       private String filePath;
    @Value("${loader.file.encoding}")   private String fileEncoding;
    @Value("${loader.batch.chunk-size}")       private int chunkSize;
    @Value("${loader.batch.thread-pool-size}") private int threadPoolSize;
    @Value("${loader.batch.skip-limit}")       private int skipLimit;
    @Value("${loader.batch.retry-limit}")      private int retryLimit;

    // ── FlatFileItemReader ────────────────────────────────────────────────────

    /**
     * Thread-safe reader: SynchronizedItemStreamReader wraps the FlatFileItemReader
     * so multiple worker threads can pull lines safely from a single file.
     */
    @Bean
    public org.springframework.batch.item.support.SynchronizedItemStreamReader<TariffRecord>
    synchronizedTariffReader() {

        FlatFileItemReader<TariffRecord> reader = new FlatFileItemReaderBuilder<TariffRecord>()
                .name("tariffFileReader")
                .resource(new FileSystemResource(filePath))
                .encoding(fileEncoding)
                .lineMapper(tariffLineMapper)
                .strict(true)       // Fail if file not found
                .build();

        org.springframework.batch.item.support.SynchronizedItemStreamReader<TariffRecord> syncReader =
                new org.springframework.batch.item.support.SynchronizedItemStreamReader<>();
        syncReader.setDelegate(reader);
        return syncReader;
    }

    // ── Thread Pool ───────────────────────────────────────────────────────────

    @Bean
    public TaskExecutor tariffTaskExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(threadPoolSize);
        executor.setMaxPoolSize(threadPoolSize);
        executor.setQueueCapacity(threadPoolSize * 2);
        executor.setThreadNamePrefix("tariff-worker-");
        executor.setWaitForTasksToCompleteOnShutdown(true);
        executor.setAwaitTerminationSeconds(60);
        executor.initialize();
        return executor;
    }

    // ── Worker Step ───────────────────────────────────────────────────────────

    @Bean
    public Step tariffWorkerStep() {
        return stepBuilderFactory.get("tariffWorkerStep")
                .<TariffRecord, TariffRecord>chunk(chunkSize)
                .reader(synchronizedTariffReader())
                .writer(tariffItemWriter)
                // Skip malformed lines instead of failing entire job
                .faultTolerant()
                    .skipLimit(skipLimit)
                    .skip(Exception.class)
                    .noSkip(org.springframework.batch.item.NonTransientResourceException.class)
                // Retry transient DB errors (deadlocks, timeouts)
                    .retryLimit(retryLimit)
                    .retry(org.springframework.dao.TransientDataAccessException.class)
                    .retry(java.sql.SQLTimeoutException.class)
                .taskExecutor(tariffTaskExecutor())
                .throttleLimit(threadPoolSize)
                .listener(chunkListener())
                .build();
    }

    // ── Job ───────────────────────────────────────────────────────────────────

    @Bean
    public Job tariffLoadJob() {
        return jobBuilderFactory.get("tariffLoadJob")
                .incrementer(new RunIdIncrementer())
                .listener(jobListener())
                .start(tariffWorkerStep())
                .build();
    }

    // ── Listeners ─────────────────────────────────────────────────────────────

    @Bean
    public JobExecutionListener jobListener() {
        return new JobExecutionListener() {
            private long startTime;

            @Override
            public void beforeJob(JobExecution jobExecution) {
                startTime = System.currentTimeMillis();
                log.info("═══════════════════════════════════════════════════");
                log.info("  TARIFF LOAD JOB STARTED");
                log.info("  File : {}", filePath);
                log.info("  Chunk: {}  Threads: {}", chunkSize, threadPoolSize);
                log.info("═══════════════════════════════════════════════════");
            }

            @Override
            public void afterJob(JobExecution jobExecution) {
                long elapsed = System.currentTimeMillis() - startTime;
                long inserted = jobExecution.getStepExecutions().stream()
                        .mapToLong(StepExecution::getWriteCount).sum();
                long skipped = jobExecution.getStepExecutions().stream()
                        .mapToLong(StepExecution::getSkipCount).sum();

                log.info("═══════════════════════════════════════════════════");
                log.info("  TARIFF LOAD JOB FINISHED: {}", jobExecution.getStatus());
                log.info("  Records inserted : {}", inserted);
                log.info("  Records skipped  : {}", skipped);
                log.info("  Duration         : {}s", elapsed / 1000);
                log.info("  Throughput       : {} rec/sec",
                        elapsed > 0 ? (inserted * 1000 / elapsed) : 0);
                log.info("═══════════════════════════════════════════════════");
            }
        };
    }

    @Bean
    public ChunkListener chunkListener() {
        return new ChunkListener() {
            private long chunkStart;

            @Override
            public void beforeChunk(ChunkContext context) {
                chunkStart = System.currentTimeMillis();
            }

            @Override
            public void afterChunk(ChunkContext context) {
                StepExecution se = context.getStepContext().getStepExecution();
                if (se.getWriteCount() % 100_000 == 0 && se.getWriteCount() > 0) {
                    log.info("Progress: {:,} records written (step: {})",
                            se.getWriteCount(), se.getStepName());
                }
            }

            @Override
            public void afterChunkError(ChunkContext context) {
                log.error("Chunk failed after {}ms",
                        System.currentTimeMillis() - chunkStart);
            }
        };
    }
}
