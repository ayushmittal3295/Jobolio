package com.jobolio.interview;

import com.jobolio.ai.AiAnalysisService;
import com.jobolio.application.ApplicationService;
import com.jobolio.common.ResourceNotFoundException;
import com.jobolio.notification.NotificationService;
import com.jobolio.security.SecurityUtils;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.*;

@Service
public class InterviewService {
    private final InterviewRepository interviewRepository;
    private final ApplicationService applicationService;
    private final NotificationService notificationService;
    private final AiAnalysisService aiAnalysisService;

    public record InterviewDto(
        Long id,
        Long applicationId,
        String companyName,
        String jobTitle,
        String interviewType,
        String roundName,
        LocalDate interviewDate,
        LocalTime interviewTime,
        int durationMinutes,
        String meetingLink,
        String recruiterName,
        String recruiterEmail,
        String prepNotes,
        String interviewNotes,
        String questionsAsked,
        List<String> weakTopics,
        Integer selfRating,
        String reflectionSummary,
        String outcome,
        int reminderMinutesBefore,
        boolean demo,
        Instant createdAt
    ) {}

    public record UpsertInterviewRequest(
        Long applicationId,
        @NotBlank String companyName,
        @NotBlank String jobTitle,
        @NotBlank String interviewType,
        String roundName,
        @NotNull LocalDate interviewDate,
        LocalTime interviewTime,
        Integer durationMinutes,
        String meetingLink,
        String recruiterName,
        String recruiterEmail,
        String prepNotes,
        String interviewNotes,
        String questionsAsked,
        List<String> weakTopics,
        @Min(1) @Max(5) Integer selfRating,
        String reflectionSummary,
        String outcome,
        Integer reminderMinutesBefore
    ) {
        public UpsertInterviewRequest(
            Long applicationId, String companyName, String jobTitle, String interviewType,
            String roundName, LocalDate interviewDate, LocalTime interviewTime, Integer durationMinutes,
            String meetingLink, String recruiterName, String recruiterEmail, String prepNotes,
            String interviewNotes, String outcome, Integer reminderMinutesBefore
        ) {
            this(applicationId, companyName, jobTitle, interviewType, roundName, interviewDate,
                interviewTime, durationMinutes, meetingLink, recruiterName, recruiterEmail, prepNotes,
                interviewNotes, null, null, null, null, outcome, reminderMinutesBefore);
        }
    }

    public record UpdateReflectionRequest(
        String questionsAsked,
        List<String> weakTopics,
        @Min(1) @Max(5) Integer selfRating,
        String reflectionSummary,
        String interviewNotes,
        String outcome
    ) {}

    public record WeakTopicCountDto(String topic, long count) {}

    public record PastQuestionEntryDto(
        Long interviewId,
        String companyName,
        String jobTitle,
        String interviewType,
        LocalDate interviewDate,
        String questionsAsked,
        List<String> weakTopics,
        Integer selfRating,
        String reflectionSummary
    ) {}

    public record MemoryBankSummaryDto(
        long totalReflections,
        Double avgConfidenceRating,
        List<WeakTopicCountDto> recurringWeakTopics,
        List<PastQuestionEntryDto> recentReflections,
        String focusAlert
    ) {}

    public record ExtractDebriefRequest(
        String companyName,
        String jobTitle,
        String interviewType,
        @NotBlank String transcript
    ) {}

    public record ExtractDebriefResponse(
        String questionsAsked,
        List<String> weakTopics,
        int selfRating,
        String reflectionSummary,
        String providerUsed
    ) {}

    public InterviewService(
        InterviewRepository interviewRepository,
        ApplicationService applicationService,
        NotificationService notificationService,
        AiAnalysisService aiAnalysisService
    ) {
        this.interviewRepository = interviewRepository;
        this.applicationService = applicationService;
        this.notificationService = notificationService;
        this.aiAnalysisService = aiAnalysisService;
    }

    public ExtractDebriefResponse extractDebrief(ExtractDebriefRequest req) {
        AiAnalysisService.InterviewDebriefResult res = aiAnalysisService.extractInterviewDebrief(
            req.companyName(), req.jobTitle(), req.interviewType(), req.transcript()
        );
        return new ExtractDebriefResponse(
            res.questionsAsked(), res.weakTopics(), res.selfRating(), res.reflectionSummary(), res.providerUsed()
        );
    }

    @Transactional(readOnly = true)
    public List<InterviewDto> list(Long userId) {
        return interviewRepository.findByUserIdOrderByInterviewDateAscInterviewTimeAsc(userId)
            .stream().map(this::toDto).toList();
    }

    @Transactional(readOnly = true)
    public MemoryBankSummaryDto getMemoryBank(Long userId) {
        List<Interview> all = interviewRepository.findByUserIdOrderByInterviewDateAscInterviewTimeAsc(userId);
        List<Interview> withReflections = all.stream()
            .filter(iv -> hasText(iv.getQuestionsAsked()) || hasText(iv.getWeakTopics())
                || hasText(iv.getReflectionSummary()) || iv.getSelfRating() != null)
            .sorted(Comparator.comparing(Interview::getInterviewDate).reversed())
            .toList();

        Map<String, String> displayNameMap = new LinkedHashMap<>();
        Map<String, Long> topicCounts = new LinkedHashMap<>();
        for (Interview iv : withReflections) {
            for (String t : parseTopics(iv.getWeakTopics())) {
                String key = t.toLowerCase(Locale.ROOT);
                displayNameMap.merge(key, t, (existing, candidate) ->
                    hasUppercase(existing) || !hasUppercase(candidate) ? existing : candidate
                );
                topicCounts.merge(key, 1L, Long::sum);
            }
        }

        List<WeakTopicCountDto> recurring = topicCounts.entrySet().stream()
            .sorted(Map.Entry.<String, Long>comparingByValue().reversed())
            .map(e -> new WeakTopicCountDto(displayNameMap.get(e.getKey()), e.getValue()))
            .toList();

        OptionalDouble avg = withReflections.stream()
            .map(Interview::getSelfRating)
            .filter(Objects::nonNull)
            .mapToInt(Integer::intValue)
            .average();
        Double avgRating = avg.isPresent() ? Math.round(avg.getAsDouble() * 10.0) / 10.0 : null;

        List<PastQuestionEntryDto> entries = withReflections.stream()
            .map(iv -> new PastQuestionEntryDto(
                iv.getId(),
                iv.getCompanyName(),
                iv.getJobTitle(),
                iv.getInterviewType(),
                iv.getInterviewDate(),
                iv.getQuestionsAsked(),
                parseTopics(iv.getWeakTopics()),
                iv.getSelfRating(),
                iv.getReflectionSummary()
            ))
            .toList();

        String focusAlert;
        if (recurring.isEmpty()) {
            focusAlert = withReflections.isEmpty()
                ? "Log questions asked and tricky topics right after any interview to build your personal revision cheat sheet."
                : "Great reflections logged! Add weak topics if anything felt tricky so Jobolio can highlight revision priorities.";
        } else {
            List<String> top = recurring.stream()
                .limit(3)
                .map(t -> t.count() > 1 ? t.topic() + " (" + t.count() + "x)" : t.topic())
                .toList();
            focusAlert = "Focus before your next interview: revise " + String.join(", ", top) + ".";
        }

        return new MemoryBankSummaryDto(withReflections.size(), avgRating, recurring, entries, focusAlert);
    }

    @Transactional
    public InterviewDto create(Long userId, UpsertInterviewRequest req) {
        Interview iv = new Interview();
        iv.setUserId(userId);
        apply(iv, req);
        iv = interviewRepository.save(iv);

        if (iv.getApplicationId() != null) {
            applicationService.recordEvent(
                iv.getApplicationId(), userId, "INTERVIEW_SCHEDULED",
                "Interview scheduled (" + iv.getInterviewType() + ")",
                (iv.getRoundName() != null ? iv.getRoundName() + " on " : "Scheduled on ") + iv.getInterviewDate(),
                true
            );
        }
        notificationService.notify(
            userId, "INTERVIEW_UPCOMING",
            "Interview scheduled: " + iv.getCompanyName(),
            iv.getJobTitle() + " on " + iv.getInterviewDate() + (iv.getInterviewTime() != null ? " at " + iv.getInterviewTime() : ""),
            "/interviews",
            iv.isDemo()
        );
        return toDto(iv);
    }

    @Transactional
    public InterviewDto update(Long userId, Long id, UpsertInterviewRequest req) {
        Interview iv = interviewRepository.findByIdAndUserId(id, userId)
            .orElseThrow(() -> new ResourceNotFoundException("Interview not found"));
        String prevOutcome = iv.getOutcome();
        apply(iv, req);
        iv = interviewRepository.save(iv);
        recordCompletionIfChanged(userId, iv, prevOutcome);
        return toDto(iv);
    }

    @Transactional
    public InterviewDto updateReflection(Long userId, Long id, UpdateReflectionRequest req) {
        Interview iv = interviewRepository.findByIdAndUserId(id, userId)
            .orElseThrow(() -> new ResourceNotFoundException("Interview not found"));
        String prevOutcome = iv.getOutcome();
        iv.setQuestionsAsked(req.questionsAsked());
        iv.setWeakTopics(joinTopics(req.weakTopics()));
        iv.setSelfRating(req.selfRating());
        iv.setReflectionSummary(req.reflectionSummary());
        if (req.interviewNotes() != null) {
            iv.setInterviewNotes(req.interviewNotes());
        }
        if (req.outcome() != null && !req.outcome().isBlank()) {
            iv.setOutcome(req.outcome().trim().toUpperCase(Locale.ROOT));
        }
        iv = interviewRepository.save(iv);
        recordCompletionIfChanged(userId, iv, prevOutcome);
        return toDto(iv);
    }

    @Transactional
    public void delete(Long userId, Long id) {
        Interview iv = interviewRepository.findByIdAndUserId(id, userId)
            .orElseThrow(() -> new ResourceNotFoundException("Interview not found"));
        interviewRepository.delete(iv);
    }

    private void recordCompletionIfChanged(Long userId, Interview iv, String prevOutcome) {
        if (!"COMPLETED".equals(prevOutcome) && "COMPLETED".equals(iv.getOutcome()) && iv.getApplicationId() != null) {
            applicationService.recordEvent(
                iv.getApplicationId(), userId, "INTERVIEW_COMPLETED",
                "Interview completed (" + iv.getInterviewType() + ")",
                iv.getRoundName() != null ? iv.getRoundName() + " completed" : "Interview round completed",
                true
            );
        }
    }

    private void apply(Interview iv, UpsertInterviewRequest req) {
        iv.setApplicationId(req.applicationId());
        iv.setCompanyName(req.companyName().trim());
        iv.setJobTitle(req.jobTitle().trim());
        iv.setInterviewType(req.interviewType().trim().toUpperCase(Locale.ROOT));
        iv.setRoundName(req.roundName());
        iv.setInterviewDate(req.interviewDate());
        iv.setInterviewTime(req.interviewTime());
        iv.setDurationMinutes(req.durationMinutes() != null ? req.durationMinutes() : 60);
        iv.setMeetingLink(req.meetingLink());
        iv.setRecruiterName(req.recruiterName());
        iv.setRecruiterEmail(req.recruiterEmail());
        iv.setPrepNotes(req.prepNotes());
        iv.setInterviewNotes(req.interviewNotes());
        iv.setQuestionsAsked(req.questionsAsked());
        if (req.weakTopics() != null) {
            iv.setWeakTopics(joinTopics(req.weakTopics()));
        }
        iv.setSelfRating(req.selfRating());
        iv.setReflectionSummary(req.reflectionSummary());
        iv.setOutcome(req.outcome() != null && !req.outcome().isBlank() ? req.outcome().toUpperCase(Locale.ROOT) : "SCHEDULED");
        iv.setReminderMinutesBefore(req.reminderMinutesBefore() != null ? req.reminderMinutesBefore() : 60);
    }

    private InterviewDto toDto(Interview iv) {
        return new InterviewDto(
            iv.getId(), iv.getApplicationId(), iv.getCompanyName(), iv.getJobTitle(),
            iv.getInterviewType(), iv.getRoundName(), iv.getInterviewDate(), iv.getInterviewTime(),
            iv.getDurationMinutes(), iv.getMeetingLink(), iv.getRecruiterName(), iv.getRecruiterEmail(),
            iv.getPrepNotes(), iv.getInterviewNotes(), iv.getQuestionsAsked(), parseTopics(iv.getWeakTopics()),
            iv.getSelfRating(), iv.getReflectionSummary(), iv.getOutcome(), iv.getReminderMinutesBefore(),
            iv.isDemo(), iv.getCreatedAt()
        );
    }

    private List<String> parseTopics(String raw) {
        if (raw == null || raw.isBlank()) return List.of();
        return Arrays.stream(raw.split(","))
            .map(String::trim)
            .filter(s -> !s.isEmpty())
            .toList();
    }

    private String joinTopics(List<String> topics) {
        if (topics == null || topics.isEmpty()) return null;
        String joined = topics.stream()
            .filter(Objects::nonNull)
            .map(String::trim)
            .filter(s -> !s.isEmpty())
            .distinct()
            .reduce((a, b) -> a + ", " + b)
            .orElse("");
        if (joined.isEmpty()) return null;
        return joined.length() <= 500 ? joined : joined.substring(0, 500);
    }

    private boolean hasText(String s) {
        return s != null && !s.isBlank();
    }

    private boolean hasUppercase(String s) {
        return s != null && s.chars().anyMatch(Character::isUpperCase);
    }

    @RestController
    @RequestMapping("/api/v1/interviews")
    public static class InterviewController {
        private final InterviewService interviewService;

        public InterviewController(InterviewService interviewService) {
            this.interviewService = interviewService;
        }

        @GetMapping
        public List<InterviewDto> list() {
            return interviewService.list(SecurityUtils.getCurrentUserId());
        }

        @GetMapping("/memory-bank")
        public MemoryBankSummaryDto memoryBank() {
            return interviewService.getMemoryBank(SecurityUtils.getCurrentUserId());
        }

        @PostMapping
        public ResponseEntity<InterviewDto> create(@Valid @RequestBody UpsertInterviewRequest req) {
            return ResponseEntity.status(HttpStatus.CREATED)
                .body(interviewService.create(SecurityUtils.getCurrentUserId(), req));
        }

        @PutMapping("/{id}")
        public InterviewDto update(@PathVariable Long id, @Valid @RequestBody UpsertInterviewRequest req) {
            return interviewService.update(SecurityUtils.getCurrentUserId(), id, req);
        }

        @PatchMapping("/{id}/reflection")
        public InterviewDto updateReflection(
            @PathVariable Long id,
            @Valid @RequestBody UpdateReflectionRequest req
        ) {
            return interviewService.updateReflection(SecurityUtils.getCurrentUserId(), id, req);
        }

        @PostMapping("/extract-debrief")
        public ExtractDebriefResponse extractDebrief(@Valid @RequestBody ExtractDebriefRequest req) {
            return interviewService.extractDebrief(req);
        }

        @DeleteMapping("/{id}")
        public ResponseEntity<Map<String, String>> delete(@PathVariable Long id) {
            interviewService.delete(SecurityUtils.getCurrentUserId(), id);
            return ResponseEntity.ok(Map.of("message", "Interview deleted"));
        }
    }
}
