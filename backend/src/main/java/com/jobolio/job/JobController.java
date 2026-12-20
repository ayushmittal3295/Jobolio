package com.jobolio.job;

import com.jobolio.application.ApplicationDtos;
import com.jobolio.security.SecurityUtils;
import jakarta.validation.Valid;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/jobs")
public class JobController {
    private final JobService jobService;

    public JobController(JobService jobService) {
        this.jobService = jobService;
    }

    @GetMapping
    public List<JobService.JobDto> search(
        @RequestParam(required = false) String q,
        @RequestParam(required = false) String location,
        @RequestParam(required = false) String experienceLevel,
        @RequestParam(required = false) String salary,
        @RequestParam(required = false) String workMode,
        @RequestParam(required = false) String employmentType,
        @RequestParam(defaultValue = "false") boolean savedOnly
    ) {
        return jobService.searchJobs(
            SecurityUtils.getCurrentUserId(), q, location, experienceLevel, salary, workMode, employmentType, savedOnly
        );
    }

    @PostMapping
    public ResponseEntity<JobService.JobDto> create(@Valid @RequestBody JobService.CreateJobRequest req) {
        return ResponseEntity.status(HttpStatus.CREATED)
            .body(jobService.createJob(SecurityUtils.getCurrentUserId(), req));
    }

    @PostMapping("/capture")
    public ResponseEntity<Map<String, Object>> capture(
        @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
        @Valid @RequestBody JobService.BrowserCaptureRequest req
    ) {
        Long userId = SecurityUtils.getCurrentUserId();
        try {
            Map<String, Object> result = jobService.captureFromBrowserExtension(userId, req, idempotencyKey);
            boolean deduplicated = Boolean.TRUE.equals(result.get("deduplicated"));
            return ResponseEntity.status(deduplicated ? HttpStatus.OK : HttpStatus.CREATED).body(result);
        } catch (DataIntegrityViolationException concurrentDuplicate) {
            return jobService.findExistingCapture(userId, req, idempotencyKey)
                .map(ResponseEntity::ok)
                .orElseThrow(() -> concurrentDuplicate);
        }
    }

    @PostMapping(value = "/import-csv", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<List<JobService.JobDto>> importCsv(@RequestParam("file") MultipartFile file) {
        return ResponseEntity.status(HttpStatus.CREATED)
            .body(jobService.importCsv(SecurityUtils.getCurrentUserId(), file));
    }

    @PostMapping("/{id}/save")
    public JobService.JobDto toggleSave(@PathVariable Long id) {
        return jobService.toggleSave(SecurityUtils.getCurrentUserId(), id);
    }

    @PostMapping("/{id}/apply")
    public ResponseEntity<ApplicationDtos.ApplicationDto> apply(
        @PathVariable Long id,
        @RequestParam(defaultValue = "APPLIED") String status
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
            .body(jobService.applyToJob(SecurityUtils.getCurrentUserId(), id, status));
    }

    @PostMapping("/security-check")
    public JobTrustGuardService.SecurityScanResult securityCheck(
        @Valid @RequestBody JobService.SecurityCheckRequest req
    ) {
        return jobService.analyzeTrust(req);
    }

    @PostMapping("/match")
    public ResponseEntity<JobService.JobMatchDto> analyzeMatch(@Valid @RequestBody JobService.AnalyzeMatchRequest req) {
        return ResponseEntity.status(HttpStatus.CREATED)
            .body(jobService.analyzeMatch(SecurityUtils.getCurrentUserId(), req));
    }

    @GetMapping("/matches")
    public List<JobService.JobMatchDto> listMatches() {
        return jobService.listMatches(SecurityUtils.getCurrentUserId());
    }
}
