package com.jobolio.email;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jobolio.ai.AiAnalysisService;
import com.jobolio.application.Application;
import com.jobolio.application.ApplicationDtos;
import com.jobolio.application.ApplicationRepository;
import com.jobolio.application.ApplicationService;
import com.jobolio.common.BadRequestException;
import com.jobolio.common.ConflictException;
import com.jobolio.common.ResourceNotFoundException;
import com.jobolio.gmail.GmailConnector;
import com.jobolio.interview.InterviewService;
import com.jobolio.notification.NotificationService;
import com.jobolio.security.TokenEncryptionService;
import com.jobolio.user.UserPreference;
import com.jobolio.user.UserPreferenceRepository;
import jakarta.validation.constraints.NotBlank;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneOffset;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class EmailIntelligenceService {
    private final EmailIntegrationRepository integrationRepository;
    private final ProcessedEmailRepository processedEmailRepository;
    private final EmailAnalysisRepository analysisRepository;
    private final EmailSuggestionRepository suggestionRepository;
    private final ApplicationRepository applicationRepository;
    private final ApplicationService applicationService;
    private final InterviewService interviewService;
    private final NotificationService notificationService;
    private final UserPreferenceRepository preferenceRepository;
    private final GmailConnector gmailConnector;
    private final TokenEncryptionService encryptionService;
    private final AiAnalysisService aiAnalysisService;
    private final ObjectMapper objectMapper;
    private final TransactionTemplate transactionTemplate;
    private final Set<Long> activeSyncUsers = ConcurrentHashMap.newKeySet();

    public record IntegrationStatusDto(
        boolean gmailOAuthConfigured,
        String provider,
        String syncStatus,
        String connectedEmail,
        String scopes,
        Instant lastSyncedAt,
        String lastError,
        boolean autoApplyEnabled,
        String setupInstructions
    ) {}

    public record EmailIntelligenceDashboardDto(
        IntegrationStatusDto integration,
        long emailsProcessed,
        long jobRelatedDetected,
        long pendingConfirmations,
        long interviewsDetected,
        long assessmentsDetected,
        long rejectionsDetected,
        long offersDetected,
        List<EmailReviewItemDto> items
    ) {}

    public record EmailReviewItemDto(
        Long suggestionId,
        Long emailId,
        String senderEmail,
        String senderName,
        String subject,
        String snippet,
        Instant receivedAt,
        boolean demo,
        String classification,
        double confidenceScore,
        String extractedCompany,
        String extractedJobTitle,
        String extractedRecruiterName,
        String extractedRecruiterEmail,
        String extractedStatus,
        LocalDate extractedInterviewDate,
        String extractedInterviewTime,
        LocalDate extractedAssessmentDeadline,
        String extractedOfferDetails,
        List<String> extractedLinks,
        String importantNotes,
        Long suggestedApplicationId,
        String suggestedApplicationTitle,
        String suggestedAction,
        String suggestedStatus,
        double matchConfidence,
        String matchReason,
        String approvalStatus
    ) {}

    public record IngestEmailRequest(
        @NotBlank String senderEmail,
        String senderName,
        @NotBlank String subject,
        @NotBlank String body
    ) {}

    public record ApproveSuggestionRequest(
        Long overrideApplicationId,
        String overrideStatus
    ) {}

    public EmailIntelligenceService(
        EmailIntegrationRepository integrationRepository,
        ProcessedEmailRepository processedEmailRepository,
        EmailAnalysisRepository analysisRepository,
        EmailSuggestionRepository suggestionRepository,
        ApplicationRepository applicationRepository,
        ApplicationService applicationService,
        InterviewService interviewService,
        NotificationService notificationService,
        UserPreferenceRepository preferenceRepository,
        GmailConnector gmailConnector,
        TokenEncryptionService encryptionService,
        AiAnalysisService aiAnalysisService,
        ObjectMapper objectMapper,
        PlatformTransactionManager transactionManager
    ) {
        this.integrationRepository = integrationRepository;
        this.processedEmailRepository = processedEmailRepository;
        this.analysisRepository = analysisRepository;
        this.suggestionRepository = suggestionRepository;
        this.applicationRepository = applicationRepository;
        this.applicationService = applicationService;
        this.interviewService = interviewService;
        this.notificationService = notificationService;
        this.preferenceRepository = preferenceRepository;
        this.gmailConnector = gmailConnector;
        this.encryptionService = encryptionService;
        this.aiAnalysisService = aiAnalysisService;
        this.objectMapper = objectMapper;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
    }

    @Transactional(readOnly = true)
    public IntegrationStatusDto getIntegrationStatus(Long userId) {
        boolean configured = gmailConnector.isConfigured();
        EmailIntegration integration = integrationRepository.findByUserIdAndProvider(userId, "GMAIL").orElse(null);
        boolean autoApply = preferenceRepository.findById(userId).map(UserPreference::isAutoApplyEmailStatus).orElse(false);

        String syncStatus = integration != null ? integration.getSyncStatus() : (configured ? "DISCONNECTED" : "NOT_CONFIGURED");
        String instructions = configured
            ? "Gmail OAuth 2.0 is configured. Connect your Gmail inbox with read-only permissions (gmail.readonly) to scan job updates."
            : "Set GOOGLE_CLIENT_ID and GOOGLE_CLIENT_SECRET environment variables from Google Cloud Console (with Gmail API enabled and read-only scope) to enable live Gmail OAuth sync. Meanwhile, you can test the AI pipeline with Demo Sample Emails or Custom Email Analysis.";

        return new IntegrationStatusDto(
            configured,
            "GMAIL",
            syncStatus,
            integration != null ? integration.getEmailAddress() : null,
            integration != null && integration.getScopes() != null ? integration.getScopes() : "gmail.readonly userinfo.email",
            integration != null ? integration.getLastSyncedAt() : null,
            integration != null ? integration.getLastError() : null,
            autoApply,
            instructions
        );
    }

    public String startGmailOAuth(Long userId) {
        return gmailConnector.buildAuthorizationUrl(userId);
    }

    @Transactional
    public Long handleGmailCallback(String code, String state) {
        Long userId = gmailConnector.verifyStateAndExtractUserId(state);
        GmailConnector.OAuthTokens tokens = gmailConnector.exchangeCode(code);
        String email = gmailConnector.fetchUserEmail(tokens.accessToken());

        EmailIntegration integration = integrationRepository.findByUserIdAndProvider(userId, "GMAIL")
            .orElseGet(() -> {
                EmailIntegration ei = new EmailIntegration();
                ei.setUserId(userId);
                ei.setProvider("GMAIL");
                return ei;
            });

        integration.setEmailAddress(email);
        integration.setEncryptedAccessToken(encryptionService.encrypt(tokens.accessToken()));
        if (tokens.refreshToken() != null && !tokens.refreshToken().isBlank()) {
            integration.setEncryptedRefreshToken(encryptionService.encrypt(tokens.refreshToken()));
        }
        integration.setTokenExpiresAt(tokens.expiresAt());
        integration.setScopes(tokens.scopes());
        integration.setSyncStatus("CONNECTED");
        integration.setLastError(null);
        integration.setConnectedAt(Instant.now());
        integrationRepository.save(integration);
        return userId;
    }

    public EmailIntelligenceDashboardDto syncGmail(Long userId) {
        if (!activeSyncUsers.add(userId)) {
            throw new ConflictException("Gmail sync is already in progress. Please wait a few seconds.");
        }
        try {
            EmailIntegration integration = integrationRepository.findByUserIdAndProvider(userId, "GMAIL")
                .orElseThrow(() -> new BadRequestException("Gmail account is not connected. Connect Gmail first or run Demo Sample Scan."));
            if (!"CONNECTED".equals(integration.getSyncStatus()) || integration.getEncryptedAccessToken() == null) {
                throw new BadRequestException("Gmail integration is disconnected.");
            }

            String accessToken = encryptionService.decrypt(integration.getEncryptedAccessToken());
            if (integration.getTokenExpiresAt() != null && integration.getTokenExpiresAt().isBefore(Instant.now().plusSeconds(60))) {
                String refreshToken = encryptionService.decrypt(integration.getEncryptedRefreshToken());
                if (refreshToken == null) {
                    integration.setSyncStatus("ERROR");
                    integration.setLastError("Refresh token missing; reconnect Gmail.");
                    integrationRepository.save(integration);
                    throw new BadRequestException("Gmail session expired; please reconnect.");
                }
                GmailConnector.OAuthTokens refreshed = gmailConnector.refreshAccessToken(refreshToken);
                accessToken = refreshed.accessToken();
                integration.setEncryptedAccessToken(encryptionService.encrypt(accessToken));
                integration.setTokenExpiresAt(refreshed.expiresAt());
                integrationRepository.save(integration);
            }

            GmailConnector.SyncFetchResult fetchResult = gmailConnector.fetchRecentOrIncrementalMessages(
                accessToken, integration.getLastHistoryId()
            );
            // Remove any prior demo sample emails on real Gmail sync so real inbox data is never mixed with demo samples
            clearDemoEmails(userId);
            for (GmailConnector.RawGmailMessage msg : fetchResult.messages()) {
                processIncomingEmail(
                    userId, integration.getId(), msg.messageId(), msg.threadId(),
                    msg.senderEmail(), msg.senderName(), msg.subject(), msg.snippet(), msg.bodyText(),
                    msg.receivedAt(), false
                );
            }

            transactionTemplate.executeWithoutResult(status -> {
                EmailIntegration latest = integrationRepository.findById(integration.getId()).orElse(integration);
                latest.setLastHistoryId(fetchResult.latestHistoryId());
                latest.setLastSyncedAt(Instant.now());
                latest.setLastError(null);
                integrationRepository.save(latest);
            });

            return getDashboard(userId);
        } finally {
            activeSyncUsers.remove(userId);
        }
    }

    @Transactional
    public EmailIntelligenceDashboardDto runDemoEmailScan(Long userId) {
        List<GmailConnector.RawGmailMessage> samples = List.of(
            new GmailConnector.RawGmailMessage(
                "demo-msg-1-" + userId, "demo-t-1",
                "talent@stripe-recruiting.example.com", "Elena Vance (Stripe Recruiting)",
                "Interview Invitation: Backend Software Engineer at Stripe",
                "We would love to schedule your 45-minute technical architecture interview for 2026-12-04 at 10:30 AM.",
                "Hi, thank you for your interest in the Backend Software Engineer role at Stripe. We would love to invite you to a technical interview on 2026-12-04 at 10:30 AM via https://meet.google.com/demo-stripe-room.",
                Instant.now().minusSeconds(7200)
            ),
            new GmailConnector.RawGmailMessage(
                "demo-msg-2-" + userId, "demo-t-2",
                "assessments@linear-careers.example.com", "Linear Hiring Team",
                "Assessment Invitation: Full-Stack Engineer at Linear",
                "Please complete your 90-minute engineering assessment by 2026-12-06.",
                "Hello! As the next step for Full-Stack Engineer at Linear, please complete our online coding assessment by 2026-12-06 using https://app.codesignal.com/demo-linear.",
                Instant.now().minusSeconds(14400)
            ),
            new GmailConnector.RawGmailMessage(
                "demo-msg-3-" + userId, "demo-t-3",
                "careers@vercel-jobs.example.com", "Vercel Recruiting",
                "Thank you for applying for Staff Frontend Engineer at Vercel",
                "We received your application for Staff Frontend Engineer.",
                "Thank you for applying to Vercel for the Staff Frontend Engineer position. Our team is reviewing your application.",
                Instant.now().minusSeconds(36000)
            ),
            new GmailConnector.RawGmailMessage(
                "demo-msg-4-" + userId, "demo-t-4",
                "no-reply@cloudscale.example.com", "CloudScale Talent",
                "Update on your Platform Engineer application at CloudScale",
                "Unfortunately, we have decided not to move forward with your application at this time.",
                "Thank you for taking the time to apply for Platform Engineer at CloudScale. Unfortunately, we are moving forward with other candidates.",
                Instant.now().minusSeconds(86400)
            )
        );

        for (GmailConnector.RawGmailMessage sample : samples) {
            processIncomingEmail(
                userId, null, sample.messageId(), sample.threadId(),
                sample.senderEmail(), sample.senderName(), sample.subject(), sample.snippet(), sample.bodyText(),
                sample.receivedAt(), true
            );
        }
        return getDashboard(userId);
    }

    @Transactional
    public EmailReviewItemDto analyzeCustomEmail(Long userId, IngestEmailRequest req) {
        String msgId = "manual-" + UUID.randomUUID();
        EmailSuggestion suggestion = processIncomingEmail(
            userId, null, msgId, null,
            req.senderEmail().trim(), req.senderName(), req.subject().trim(),
            req.body().length() > 220 ? req.body().substring(0, 220) : req.body(),
            req.body(), Instant.now(), false
        );
        return getDashboard(userId).items().stream()
            .filter(i -> i.suggestionId().equals(suggestion.getId()))
            .findFirst()
            .orElseThrow();
    }

    public EmailSuggestion processIncomingEmail(
        Long userId,
        Long integrationId,
        String externalMessageId,
        String threadId,
        String senderEmail,
        String senderName,
        String subject,
        String snippet,
        String bodyText,
        Instant receivedAt,
        boolean demo
    ) {
        Optional<ProcessedEmail> existing = processedEmailRepository.findByUserIdAndExternalMessageId(userId, externalMessageId);
        if (existing.isPresent()) {
            return suggestionRepository.findByUserIdOrderByCreatedAtDesc(userId).stream()
                .filter(s -> s.getProcessedEmailId().equals(existing.get().getId()))
                .findFirst()
                .orElseGet(() -> createSuggestionForExisting(existing.get()));
        }

        // Run AI / heuristic classification outside any MySQL transaction so slow HTTP calls never hold DB locks
        AiAnalysisService.EmailExtractionResult extracted = aiAnalysisService.analyzeEmail(senderEmail, senderName, subject, bodyText);

        return transactionTemplate.execute(txStatus -> {
            Optional<ProcessedEmail> recheck = processedEmailRepository.findByUserIdAndExternalMessageId(userId, externalMessageId);
            if (recheck.isPresent()) {
                return suggestionRepository.findByUserIdOrderByCreatedAtDesc(userId).stream()
                    .filter(s -> s.getProcessedEmailId().equals(recheck.get().getId()))
                    .findFirst()
                    .orElseGet(() -> createSuggestionForExisting(recheck.get()));
            }

            ProcessedEmail pe = new ProcessedEmail();
            pe.setUserId(userId);
            pe.setIntegrationId(integrationId);
            pe.setExternalMessageId(truncate(externalMessageId, 255));
            pe.setThreadId(truncate(threadId, 255));
            pe.setSenderEmail(truncate(senderEmail != null && !senderEmail.isBlank() ? senderEmail : "unknown@sender", 255));
            pe.setSenderName(truncate(senderName, 200));
            pe.setSubject(truncate(subject != null && !subject.isBlank() ? subject : "(No subject)", 500));
            pe.setSnippet(snippet);
            pe.setReceivedAt(receivedAt != null ? receivedAt : Instant.now());
            pe.setJobRelated(extracted.jobRelated());
            pe.setDemo(demo);
            pe.setProcessingStatus("PROCESSED");
            pe = processedEmailRepository.save(pe);

            EmailAnalysis analysis = new EmailAnalysis();
            analysis.setProcessedEmailId(pe.getId());
            analysis.setUserId(userId);
            analysis.setClassification(truncate(extracted.classification(), 60));
            analysis.setConfidenceScore(BigDecimal.valueOf(extracted.confidenceScore()));
            analysis.setExtractedCompany(truncate(extracted.companyName(), 200));
            analysis.setExtractedJobTitle(truncate(extracted.jobTitle(), 200));
            analysis.setExtractedCandidateName(truncate(extracted.candidateName(), 150));
            analysis.setExtractedRecruiterName(truncate(extracted.recruiterName(), 150));
            analysis.setExtractedRecruiterEmail(truncate(extracted.recruiterEmail(), 255));
            analysis.setExtractedEventType(truncate(extracted.eventType(), 60));
            analysis.setExtractedStatus(truncate(extracted.applicationStatus(), 40));
            analysis.setExtractedInterviewDate(extracted.interviewDate());
            analysis.setExtractedInterviewTime(truncate(extracted.interviewTime(), 40));
            analysis.setExtractedAssessmentDeadline(extracted.assessmentDeadline());
            analysis.setExtractedOfferDetails(extracted.offerDetails());
            analysis.setExtractedLinksJson(writeJson(extracted.relevantLinks()));
            analysis.setImportantNotes(extracted.importantNotes());
            analysis.setRawAiJson(extracted.rawJson());
            analysis = analysisRepository.save(analysis);

            MatchCandidate match = matchApplication(userId, extracted);

            EmailSuggestion suggestion = new EmailSuggestion();
            suggestion.setProcessedEmailId(pe.getId());
            suggestion.setEmailAnalysisId(analysis.getId());
            suggestion.setUserId(userId);
            suggestion.setSuggestedApplicationId(match.application != null ? match.application.getId() : null);
            suggestion.setSuggestedAction(match.application != null ? "UPDATE_APPLICATION" : "CREATE_APPLICATION");
            suggestion.setSuggestedStatus(extracted.applicationStatus() != null ? extracted.applicationStatus() : "APPLIED");
            suggestion.setMatchConfidence(BigDecimal.valueOf(match.confidence));
            suggestion.setMatchReason(match.reason);
            suggestion.setApprovalStatus("PENDING");
            suggestion = suggestionRepository.save(suggestion);

            boolean autoApply = preferenceRepository.findById(userId).map(UserPreference::isAutoApplyEmailStatus).orElse(false);
            if (autoApply && match.application != null && match.confidence >= 85.0 && extracted.applicationStatus() != null) {
                applySuggestionInternal(userId, suggestion, pe, analysis, match.application.getId(), extracted.applicationStatus(), "AUTO_APPLIED");
            } else {
                notificationService.notify(
                    userId,
                    "EMAIL_DETECTED",
                    "Email detected: " + extracted.classification().replace('_', ' '),
                    pe.getSubject(),
                    "/email-intelligence",
                    demo
                );
            }

            return suggestion;
        });
    }

    private String truncate(String s, int max) {
        if (s == null) return null;
        return s.length() <= max ? s : s.substring(0, max);
    }

    @Transactional
    public EmailReviewItemDto approveSuggestion(Long userId, Long suggestionId, ApproveSuggestionRequest req) {
        EmailSuggestion suggestion = suggestionRepository.findByIdAndUserId(suggestionId, userId)
            .orElseThrow(() -> new ResourceNotFoundException("Suggestion not found"));
        if (!"PENDING".equals(suggestion.getApprovalStatus())) {
            throw new BadRequestException("Suggestion has already been reviewed");
        }
        ProcessedEmail pe = processedEmailRepository.findById(suggestion.getProcessedEmailId())
            .orElseThrow(() -> new ResourceNotFoundException("Email record not found"));
        EmailAnalysis analysis = analysisRepository.findById(suggestion.getEmailAnalysisId())
            .orElseThrow(() -> new ResourceNotFoundException("Email analysis not found"));

        Long targetAppId = req != null && req.overrideApplicationId() != null
            ? req.overrideApplicationId()
            : suggestion.getSuggestedApplicationId();
        String targetStatus = req != null && req.overrideStatus() != null && !req.overrideStatus().isBlank()
            ? req.overrideStatus()
            : suggestion.getSuggestedStatus();

        applySuggestionInternal(userId, suggestion, pe, analysis, targetAppId, targetStatus, "APPROVED");
        return getDashboard(userId).items().stream()
            .filter(i -> i.suggestionId().equals(suggestionId))
            .findFirst()
            .orElseThrow();
    }

    @Transactional
    public EmailReviewItemDto rejectSuggestion(Long userId, Long suggestionId) {
        EmailSuggestion suggestion = suggestionRepository.findByIdAndUserId(suggestionId, userId)
            .orElseThrow(() -> new ResourceNotFoundException("Suggestion not found"));
        suggestion.setApprovalStatus("REJECTED");
        suggestion.setReviewedAt(Instant.now());
        suggestionRepository.save(suggestion);
        return getDashboard(userId).items().stream()
            .filter(i -> i.suggestionId().equals(suggestionId))
            .findFirst()
            .orElseThrow();
    }

    @Transactional
    public void disconnectGmail(Long userId) {
        integrationRepository.findByUserIdAndProvider(userId, "GMAIL").ifPresent(ei -> {
            ei.setEncryptedAccessToken(null);
            ei.setEncryptedRefreshToken(null);
            ei.setTokenExpiresAt(null);
            ei.setSyncStatus("DISCONNECTED");
            ei.setLastError(null);
            integrationRepository.save(ei);
        });
    }

    @Transactional
    public void deleteAllEmailData(Long userId) {
        suggestionRepository.deleteByUserId(userId);
        analysisRepository.deleteByUserId(userId);
        processedEmailRepository.deleteByUserId(userId);
    }

    public void clearDemoEmails(Long userId) {
        transactionTemplate.executeWithoutResult(status -> {
            List<ProcessedEmail> demos = processedEmailRepository.findByUserIdAndDemoTrue(userId);
            if (!demos.isEmpty()) {
                processedEmailRepository.deleteAll(demos);
            }
        });
    }

    @Transactional(readOnly = true)
    public EmailIntelligenceDashboardDto getDashboard(Long userId) {
        List<ProcessedEmail> emails = processedEmailRepository.findByUserIdOrderByReceivedAtDesc(userId);
        List<EmailAnalysis> analyses = analysisRepository.findByUserId(userId);
        List<EmailSuggestion> suggestions = suggestionRepository.findByUserIdOrderByCreatedAtDesc(userId);
        Map<Long, Application> appMap = new HashMap<>();
        applicationRepository.findByUserIdOrderByUpdatedAtDesc(userId).forEach(a -> appMap.put(a.getId(), a));

        Map<Long, ProcessedEmail> emailMap = new HashMap<>();
        emails.forEach(e -> emailMap.put(e.getId(), e));
        Map<Long, EmailAnalysis> analysisMap = new HashMap<>();
        analyses.forEach(a -> analysisMap.put(a.getId(), a));

        long interviews = analyses.stream().filter(a -> a.getClassification().startsWith("INTERVIEW")).count();
        long assessments = analyses.stream().filter(a -> "ASSESSMENT_INVITATION".equals(a.getClassification())).count();
        long rejections = analyses.stream().filter(a -> "REJECTION".equals(a.getClassification())).count();
        long offers = analyses.stream().filter(a -> "OFFER_LETTER".equals(a.getClassification())).count();
        long pending = suggestions.stream().filter(s -> "PENDING".equals(s.getApprovalStatus())).count();
        long jobRelated = emails.stream().filter(ProcessedEmail::isJobRelated).count();

        List<EmailReviewItemDto> items = suggestions.stream().map(s -> {
            ProcessedEmail pe = emailMap.get(s.getProcessedEmailId());
            EmailAnalysis an = analysisMap.get(s.getEmailAnalysisId());
            Application matchedApp = s.getSuggestedApplicationId() != null ? appMap.get(s.getSuggestedApplicationId()) : null;
            return new EmailReviewItemDto(
                s.getId(),
                pe != null ? pe.getId() : null,
                pe != null ? pe.getSenderEmail() : "",
                pe != null ? pe.getSenderName() : "",
                pe != null ? pe.getSubject() : "",
                pe != null ? pe.getSnippet() : "",
                pe != null ? pe.getReceivedAt() : s.getCreatedAt(),
                pe != null && pe.isDemo(),
                an != null ? an.getClassification() : "OTHER",
                an != null ? an.getConfidenceScore().doubleValue() : 0.0,
                an != null ? an.getExtractedCompany() : null,
                an != null ? an.getExtractedJobTitle() : null,
                an != null ? an.getExtractedRecruiterName() : null,
                an != null ? an.getExtractedRecruiterEmail() : null,
                an != null ? an.getExtractedStatus() : null,
                an != null ? an.getExtractedInterviewDate() : null,
                an != null ? an.getExtractedInterviewTime() : null,
                an != null ? an.getExtractedAssessmentDeadline() : null,
                an != null ? an.getExtractedOfferDetails() : null,
                an != null ? readLinks(an.getExtractedLinksJson()) : List.of(),
                an != null ? an.getImportantNotes() : null,
                s.getSuggestedApplicationId(),
                matchedApp != null ? matchedApp.getCompanyName() + " — " + matchedApp.getJobTitle() : null,
                s.getSuggestedAction(),
                s.getSuggestedStatus(),
                s.getMatchConfidence().doubleValue(),
                s.getMatchReason(),
                s.getApprovalStatus()
            );
        }).sorted(
            Comparator.comparing(EmailReviewItemDto::demo)
                .thenComparing(EmailReviewItemDto::receivedAt, Comparator.reverseOrder())
        ).toList();

        return new EmailIntelligenceDashboardDto(
            getIntegrationStatus(userId),
            emails.size(),
            jobRelated,
            pending,
            interviews,
            assessments,
            rejections,
            offers,
            items
        );
    }

    private void applySuggestionInternal(
        Long userId,
        EmailSuggestion suggestion,
        ProcessedEmail pe,
        EmailAnalysis analysis,
        Long targetAppId,
        String targetStatus,
        String finalApprovalStatus
    ) {
        Long resolvedAppId = targetAppId;
        String statusToApply = targetStatus != null ? targetStatus : "APPLIED";

        if (resolvedAppId != null) {
            applicationService.updateStatus(userId, resolvedAppId, new ApplicationDtos.UpdateStatusRequest(
                statusToApply,
                "Updated from Email Intelligence: " + pe.getSubject()
            ));
        } else {
            String company = analysis.getExtractedCompany() != null && !analysis.getExtractedCompany().isBlank()
                ? analysis.getExtractedCompany() : "Unknown Company";
            String title = analysis.getExtractedJobTitle() != null && !analysis.getExtractedJobTitle().isBlank()
                ? analysis.getExtractedJobTitle() : pe.getSubject();
            ApplicationDtos.ApplicationDto created = applicationService.createApplication(userId, new ApplicationDtos.UpsertApplicationRequest(
                company, title, analysis.getImportantNotes(), null, null, "Email Intelligence",
                null, "HYBRID", "FULL_TIME", null, LocalDate.now(), statusToApply,
                null, analysis.getExtractedRecruiterName(), analysis.getExtractedRecruiterEmail(),
                "MEDIUM", null, List.of("Email Detected"), null, true
            ));
            resolvedAppId = created.id();
            suggestion.setSuggestedApplicationId(resolvedAppId);
        }

        if (analysis.getExtractedEventType() != null) {
            applicationService.recordEvent(
                resolvedAppId, userId, analysis.getExtractedEventType(),
                "Email confirmed: " + analysis.getClassification().replace('_', ' '),
                "From " + pe.getSenderEmail() + " — " + pe.getSubject(),
                true
            );
        }

        if (analysis.getExtractedInterviewDate() != null) {
            List<String> links = readLinks(analysis.getExtractedLinksJson());
            LocalTime parsedTime = parseLocalTime(analysis.getExtractedInterviewTime());
            interviewService.create(userId, new InterviewService.UpsertInterviewRequest(
                resolvedAppId,
                analysis.getExtractedCompany() != null ? analysis.getExtractedCompany() : "Interview",
                analysis.getExtractedJobTitle() != null ? analysis.getExtractedJobTitle() : "Role Interview",
                "TECHNICAL",
                "Detected via Email Intelligence",
                analysis.getExtractedInterviewDate(),
                parsedTime,
                45,
                links.isEmpty() ? null : links.get(0),
                analysis.getExtractedRecruiterName(),
                analysis.getExtractedRecruiterEmail(),
                analysis.getImportantNotes(),
                null,
                "SCHEDULED",
                60
            ));
        }

        if (analysis.getExtractedAssessmentDeadline() != null) {
            notificationService.createReminder(userId, new NotificationService.CreateReminderRequest(
                resolvedAppId,
                "Assessment deadline: " + (analysis.getExtractedCompany() != null ? analysis.getExtractedCompany() : pe.getSubject()),
                analysis.getImportantNotes(),
                "ASSESSMENT",
                analysis.getExtractedAssessmentDeadline().atTime(17, 0).toInstant(ZoneOffset.UTC)
            ));
        }

        suggestion.setApprovalStatus(finalApprovalStatus);
        suggestion.setReviewedAt(Instant.now());
        suggestionRepository.save(suggestion);
    }

    private record MatchCandidate(Application application, double confidence, String reason) {}

    private MatchCandidate matchApplication(Long userId, AiAnalysisService.EmailExtractionResult extracted) {
        List<Application> apps = applicationRepository.findByUserIdOrderByUpdatedAtDesc(userId);
        Application best = null;
        double bestScore = 0;
        List<String> bestReasons = List.of();

        String extCompany = extracted.companyName() != null ? extracted.companyName().toLowerCase(Locale.ROOT) : "";
        String extTitle = extracted.jobTitle() != null ? extracted.jobTitle().toLowerCase(Locale.ROOT) : "";
        String extRecruiter = extracted.recruiterEmail() != null ? extracted.recruiterEmail().toLowerCase(Locale.ROOT) : "";

        for (Application app : apps) {
            double score = 0;
            List<String> reasons = new ArrayList<>();
            String appCompany = app.getCompanyName().toLowerCase(Locale.ROOT);
            String appTitle = app.getJobTitle().toLowerCase(Locale.ROOT);

            if (!extRecruiter.isBlank() && app.getRecruiterEmail() != null
                && app.getRecruiterEmail().equalsIgnoreCase(extRecruiter)) {
                score += 45;
                reasons.add("recruiter email matched");
            }
            if (!extCompany.isBlank() && (appCompany.contains(extCompany) || extCompany.contains(appCompany))) {
                score += 40;
                reasons.add("company name matched");
            }
            if (!extTitle.isBlank() && (appTitle.contains(extTitle) || extTitle.contains(appTitle))) {
                score += 25;
                reasons.add("job title aligned");
            }
            if (score > bestScore) {
                bestScore = score;
                best = app;
                bestReasons = reasons;
            }
        }

        if (best != null && bestScore >= 40) {
            return new MatchCandidate(best, Math.min(98.0, bestScore), "Matched existing application (" + String.join(", ", bestReasons) + ")");
        }
        return new MatchCandidate(null, Math.max(30.0, extracted.confidenceScore() * 0.65), "No high-confidence existing application match; suggest creating a new application or linking manually");
    }

    private EmailSuggestion createSuggestionForExisting(ProcessedEmail pe) {
        return suggestionRepository.findByUserIdOrderByCreatedAtDesc(pe.getUserId()).stream().findFirst().orElseThrow();
    }

    private LocalTime parseLocalTime(String raw) {
        if (raw == null || raw.isBlank()) return LocalTime.of(10, 0);
        try {
            String clean = raw.toUpperCase(Locale.ROOT).replaceAll("[^0-9:AMP]", "").trim();
            java.util.regex.Matcher m = java.util.regex.Pattern.compile("(\\d{1,2}):(\\d{2})(AM|PM)?").matcher(clean);
            if (m.find()) {
                int h = Integer.parseInt(m.group(1));
                int min = Integer.parseInt(m.group(2));
                String ampm = m.group(3);
                if ("PM".equals(ampm) && h < 12) h += 12;
                if ("AM".equals(ampm) && h == 12) h = 0;
                return LocalTime.of(Math.min(23, h), Math.min(59, min));
            }
        } catch (Exception ignored) {}
        return LocalTime.of(10, 0);
    }

    private List<String> readLinks(String json) {
        if (json == null || json.isBlank()) return List.of();
        try {
            return objectMapper.readValue(json, new TypeReference<>() {});
        } catch (Exception e) {
            return List.of();
        }
    }

    private String writeJson(Object obj) {
        try {
            return objectMapper.writeValueAsString(obj);
        } catch (Exception e) {
            return "[]";
        }
    }
}
