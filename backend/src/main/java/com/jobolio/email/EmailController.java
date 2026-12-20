package com.jobolio.email;

import com.jobolio.common.AppProperties;
import com.jobolio.security.SecurityUtils;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.io.IOException;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/email")
public class EmailController {
    private final EmailIntelligenceService emailService;
    private final AppProperties appProperties;

    public EmailController(EmailIntelligenceService emailService, AppProperties appProperties) {
        this.emailService = emailService;
        this.appProperties = appProperties;
    }

    @GetMapping("/dashboard")
    public EmailIntelligenceService.EmailIntelligenceDashboardDto dashboard() {
        return emailService.getDashboard(SecurityUtils.getCurrentUserId());
    }

    @GetMapping("/gmail/status")
    public EmailIntelligenceService.IntegrationStatusDto status() {
        return emailService.getIntegrationStatus(SecurityUtils.getCurrentUserId());
    }

    @GetMapping("/gmail/auth-url")
    public Map<String, String> authUrl() {
        String url = emailService.startGmailOAuth(SecurityUtils.getCurrentUserId());
        return Map.of("authorizationUrl", url);
    }

    @GetMapping("/gmail/callback")
    public void callback(
        @RequestParam(required = false) String code,
        @RequestParam(required = false) String state,
        @RequestParam(required = false) String error,
        HttpServletResponse response
    ) throws IOException {
        String frontendBase = appProperties.frontendUrl().split(",")[0].trim();
        if (error != null || code == null || state == null) {
            response.sendRedirect(frontendBase + "/email-intelligence?gmail=error");
            return;
        }
        emailService.handleGmailCallback(code, state);
        response.sendRedirect(frontendBase + "/email-intelligence?gmail=connected");
    }

    @PostMapping("/gmail/sync")
    public EmailIntelligenceService.EmailIntelligenceDashboardDto sync() {
        return emailService.syncGmail(SecurityUtils.getCurrentUserId());
    }

    @PostMapping("/gmail/disconnect")
    public ResponseEntity<Map<String, String>> disconnect() {
        emailService.disconnectGmail(SecurityUtils.getCurrentUserId());
        return ResponseEntity.ok(Map.of("message", "Gmail disconnected"));
    }

    @PostMapping("/demo-scan")
    public EmailIntelligenceService.EmailIntelligenceDashboardDto demoScan() {
        return emailService.runDemoEmailScan(SecurityUtils.getCurrentUserId());
    }

    @PostMapping("/analyze-manual")
    public EmailIntelligenceService.EmailReviewItemDto analyzeManual(
        @Valid @RequestBody EmailIntelligenceService.IngestEmailRequest req
    ) {
        return emailService.analyzeCustomEmail(SecurityUtils.getCurrentUserId(), req);
    }

    @PostMapping("/suggestions/{id}/approve")
    public EmailIntelligenceService.EmailReviewItemDto approve(
        @PathVariable Long id,
        @RequestBody(required = false) EmailIntelligenceService.ApproveSuggestionRequest req
    ) {
        return emailService.approveSuggestion(SecurityUtils.getCurrentUserId(), id, req);
    }

    @PostMapping("/suggestions/{id}/reject")
    public EmailIntelligenceService.EmailReviewItemDto reject(@PathVariable Long id) {
        return emailService.rejectSuggestion(SecurityUtils.getCurrentUserId(), id);
    }

    @DeleteMapping("/data")
    public ResponseEntity<Map<String, String>> deleteDerivedData() {
        emailService.deleteAllEmailData(SecurityUtils.getCurrentUserId());
        return ResponseEntity.ok(Map.of("message", "All stored email-derived data deleted"));
    }

    @DeleteMapping("/demo-data")
    public ResponseEntity<Map<String, String>> clearDemoData() {
        emailService.clearDemoEmails(SecurityUtils.getCurrentUserId());
        return ResponseEntity.ok(Map.of("message", "Demo sample emails cleared"));
    }
}
