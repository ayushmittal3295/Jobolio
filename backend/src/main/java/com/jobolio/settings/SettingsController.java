package com.jobolio.settings;

import com.jobolio.ai.GeminiClient;
import com.jobolio.application.ApplicationService;
import com.jobolio.common.AppProperties;
import com.jobolio.email.EmailIntelligenceService;
import com.jobolio.interview.InterviewService;
import com.jobolio.job.JobService;
import com.jobolio.notification.NotificationService;
import com.jobolio.resume.ResumeService;
import com.jobolio.security.SecurityUtils;
import com.jobolio.user.UserService;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/settings")
public class SettingsController {
    private final UserService userService;
    private final ApplicationService applicationService;
    private final ResumeService resumeService;
    private final InterviewService interviewService;
    private final NotificationService notificationService;
    private final JobService jobService;
    private final EmailIntelligenceService emailService;
    private final GeminiClient geminiClient;
    private final AppProperties appProperties;

    public SettingsController(
        UserService userService,
        ApplicationService applicationService,
        ResumeService resumeService,
        InterviewService interviewService,
        NotificationService notificationService,
        JobService jobService,
        EmailIntelligenceService emailService,
        GeminiClient geminiClient,
        AppProperties appProperties
    ) {
        this.userService = userService;
        this.applicationService = applicationService;
        this.resumeService = resumeService;
        this.interviewService = interviewService;
        this.notificationService = notificationService;
        this.jobService = jobService;
        this.emailService = emailService;
        this.geminiClient = geminiClient;
        this.appProperties = appProperties;
    }

    @GetMapping("/integrations")
    public Map<String, Object> integrationsSummary() {
        Long userId = SecurityUtils.getCurrentUserId();
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("geminiConfigured", geminiClient.isConfigured());
        map.put("geminiModel", geminiClient.getModelName());
        map.put("gmail", emailService.getIntegrationStatus(userId));
        map.put("googleCalendarEnabled", appProperties.calendar().googleEnabled());
        return map;
    }

    @GetMapping("/export-data")
    public ResponseEntity<Map<String, Object>> exportAllUserData() {
        Long userId = SecurityUtils.getCurrentUserId();
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("exportedAt", Instant.now());
        payload.put("user", userService.getUserProfile(userId));
        payload.put("applications", applicationService.listApplications(userId, null, null, null, null, null, null, "updatedAt", "desc", 0, 500).items());
        payload.put("resumes", resumeService.listResumes(userId));
        payload.put("interviews", interviewService.list(userId));
        payload.put("reminders", notificationService.listReminders(userId));
        payload.put("jobs", jobService.searchJobs(userId, null, null, null, null, null, null, false));
        payload.put("jobMatches", jobService.listMatches(userId));

        return ResponseEntity.ok()
            .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"jobolio-data-export.json\"")
            .contentType(MediaType.APPLICATION_JSON)
            .body(payload);
    }
}
