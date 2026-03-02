package com.tariff.loader.batch;

import com.tariff.loader.service.JobLauncherService;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;
import org.springframework.batch.core.BatchStatus;
import org.springframework.batch.core.JobExecution;
import org.springframework.batch.core.explore.JobExplorer;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.HashMap;
import java.util.Map;

/**
 * REST API for triggering and monitoring the batch load job.
 *
 * POST /api/batch/start          → trigger a new run
 * GET  /api/batch/status/{id}    → check status of a specific run
 * GET  /api/batch/latest         → status of the most recent run
 */
@Slf4j
@RestController
@RequestMapping("/api/batch")
public class JobController {

    @Autowired private JobLauncherService jobLauncherService;
    @Autowired private JobExplorer        jobExplorer;

    /**
     * Trigger the load job manually.
     */
    @PostMapping("/start")
    public ResponseEntity<Map<String, Object>> startJob() {
        JobExecution execution = jobLauncherService.triggerJob("MANUAL_API");

        Map<String, Object> response = new HashMap<>();
        if (execution != null) {
            response.put("jobId",  execution.getId());
            response.put("status", execution.getStatus().name());
            response.put("message", "Job started successfully");
            return ResponseEntity.ok(response);
        } else {
            response.put("message", "Job could not be started — check logs");
            return ResponseEntity.status(409).body(response);
        }
    }

    /**
     * Get status of a specific job execution.
     */
    @GetMapping("/status/{jobId}")
    public ResponseEntity<Map<String, Object>> getStatus(@PathVariable Long jobId) {
        JobExecution execution = jobExplorer.getJobExecution(jobId);
        if (execution == null) {
            return ResponseEntity.notFound().build();
        }
        return ResponseEntity.ok(buildStatusResponse(execution));
    }

    /**
     * Get the most recent job execution status.
     */
    @GetMapping("/latest")
    public ResponseEntity<Map<String, Object>> getLatest() {
        return jobExplorer.getJobNames().stream()
                .filter(name -> name.equals("tariffLoadJob"))
                .flatMap(name -> jobExplorer.getJobInstances(name, 0, 1).stream())
                .flatMap(instance -> jobExplorer.getJobExecutions(instance).stream())
                .findFirst()
                .map(exec -> ResponseEntity.ok(buildStatusResponse(exec)))
                .orElse(ResponseEntity.noContent().build());
    }

    // ── Helper ────────────────────────────────────────────────────────────────

    private Map<String, Object> buildStatusResponse(JobExecution exec) {
        Map<String, Object> map = new HashMap<>();
        map.put("jobId",       exec.getId());
        map.put("status",      exec.getStatus().name());
        map.put("startTime",   exec.getStartTime());
        map.put("endTime",     exec.getEndTime());
        map.put("exitCode",    exec.getExitStatus().getExitCode());

        long written = exec.getStepExecutions().stream()
                .mapToLong(s -> s.getWriteCount()).sum();
        long skipped = exec.getStepExecutions().stream()
                .mapToLong(s -> s.getSkipCount()).sum();
        long read = exec.getStepExecutions().stream()
                .mapToLong(s -> s.getReadCount()).sum();

        map.put("recordsRead",     read);
        map.put("recordsWritten",  written);
        map.put("recordsSkipped",  skipped);

        if (exec.getStartTime() != null && exec.getEndTime() != null) {
            long durationSec = (exec.getEndTime().getTime() - exec.getStartTime().getTime()) / 1000;
            map.put("durationSeconds", durationSec);
            if (durationSec > 0) {
                map.put("throughputPerSec", written / durationSec);
            }
        }

        return map;
    }
}
