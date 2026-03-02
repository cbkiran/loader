package com.tariff.loader.service;

import lombok.extern.slf4j.Slf4j;
import org.springframework.batch.core.*;
import org.springframework.batch.core.launch.JobLauncher;
import org.springframework.batch.core.repository.JobExecutionAlreadyRunningException;
import org.springframework.batch.core.repository.JobInstanceAlreadyCompleteException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/**
 * Service responsible for launching the Tariff Load Job.
 *
 * Two modes:
 *  1. Scheduled  — auto-trigger via @Scheduled cron (configurable)
 *  2. On-demand  — call triggerJob() directly from a REST endpoint or test
 */
@Slf4j
@Service
public class JobLauncherService {

    @Autowired private JobLauncher jobLauncher;
    @Autowired private Job         tariffLoadJob;

    @Value("${loader.file.path}") private String filePath;

    /**
     * Scheduled trigger — every Sunday at 01:00 AM.
     * Change cron expression as needed.
     * Disable by setting spring.batch.job.enabled=false and removing @Scheduled.
     */
    @Scheduled(cron = "0 0 1 * * SUN")
    public void scheduledRun() {
        log.info("Scheduled tariff load triggered");
        triggerJob("SCHEDULED");
    }

    /**
     * Manual / programmatic trigger.
     * @param triggeredBy label for audit (e.g. "SCHEDULED", "MANUAL", "API")
     * @return JobExecution or null if launch failed
     */
    public JobExecution triggerJob(String triggeredBy) {
        try {
            JobParameters params = new JobParametersBuilder()
                    .addString("filePath",     filePath)
                    .addString("triggeredBy",  triggeredBy)
                    .addString("runTimestamp",
                            LocalDateTime.now().format(DateTimeFormatter.ISO_LOCAL_DATE_TIME))
                    .toJobParameters();

            JobExecution execution = jobLauncher.run(tariffLoadJob, params);
            log.info("Job launched: id={} status={}", execution.getId(), execution.getStatus());
            return execution;

        } catch (JobInstanceAlreadyCompleteException e) {
            log.warn("Job already completed for these parameters. Use new timestamp to re-run.");
        } catch (JobExecutionAlreadyRunningException e) {
            log.warn("Job is already running. Skipping this trigger.");
        } catch (Exception e) {
            log.error("Failed to launch tariff load job", e);
        }
        return null;
    }
}
