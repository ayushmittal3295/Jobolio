package com.jobolio.analytics;

import com.jobolio.ai.AiAnalysisService;
import com.jobolio.application.Application;
import com.jobolio.application.ApplicationEvent;
import com.jobolio.application.ApplicationEventRepository;
import com.jobolio.application.ApplicationRepository;
import com.jobolio.email.ProcessedEmail;
import com.jobolio.email.ProcessedEmailRepository;
import com.jobolio.interview.Interview;
import com.jobolio.interview.InterviewRepository;
import com.jobolio.notification.Reminder;
import com.jobolio.notification.ReminderRepository;
import com.jobolio.resume.Resume;
import com.jobolio.resume.ResumeRepository;
import com.jobolio.user.UserProfile;
import com.jobolio.user.UserProfileRepository;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVPrinter;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.StringWriter;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.stream.Collectors;

@Service
public class AnalyticsService {
    private static final Set<String> ACTIVE_STATUSES = Set.of(
        "APPLIED", "UNDER_REVIEW", "ASSESSMENT", "INTERVIEW_SCHEDULED", "INTERVIEW_COMPLETED"
    );
    private static final Set<String> RESPONSE_STATUSES = Set.of(
        "UNDER_REVIEW", "ASSESSMENT", "INTERVIEW_SCHEDULED", "INTERVIEW_COMPLETED", "OFFER_RECEIVED", "REJECTED"
    );
    private static final Set<String> INTERVIEW_STATUSES = Set.of(
        "INTERVIEW_SCHEDULED", "INTERVIEW_COMPLETED", "OFFER_RECEIVED"
    );

    private final ApplicationRepository applicationRepository;
    private final ApplicationEventRepository eventRepository;
    private final InterviewRepository interviewRepository;
    private final ReminderRepository reminderRepository;
    private final ProcessedEmailRepository processedEmailRepository;
    private final ResumeRepository resumeRepository;
    private final UserProfileRepository profileRepository;
    private final AiAnalysisService aiAnalysisService;

    public record KpiCardsDto(
        long totalApplications,
        long activeApplications,
        long interviewsScheduled,
        long assessmentsPending,
        long offersReceived,
        double responseRate,
        double interviewConversionRate
    ) {}

    public record LabelCountDto(String label, long count) {}
    public record TimeSeriesPointDto(String period, long applications, long interviews, long offers) {}
    public record FunnelStageDto(String stage, long count, double percentage) {}
    public record ResumePerformanceDto(
        Long resumeId,
        String versionName,
        long applicationsCount,
        long interviewsCount,
        long offersCount,
        double responseRate
    ) {}

    public record ActivityItemDto(
        String id,
        String kind,
        String title,
        String description,
        Instant timestamp,
        String linkUrl
    ) {}

    public record UpcomingEventDto(
        String id,
        String kind,
        String title,
        String subtitle,
        LocalDate date,
        String time,
        String linkUrl
    ) {}

    public record AiInsightsDto(
        String mostResponsiveCategory,
        String responseRateInsight,
        String interviewConversionInsight,
        List<String> recommendedRoles,
        List<String> skillGaps,
        List<String> resumeSuggestions
    ) {}

    public record DashboardOverviewDto(
        KpiCardsDto kpis,
        List<TimeSeriesPointDto> applicationsOverTime,
        List<LabelCountDto> statusBreakdown,
        List<LabelCountDto> applicationsBySource,
        List<ActivityItemDto> recentActivity,
        List<UpcomingEventDto> upcomingEvents,
        AiInsightsDto aiInsights
    ) {}

    public record FullAnalyticsDto(
        long totalApplications,
        double interviewRate,
        double responseRate,
        double assessmentRate,
        double offerRate,
        double rejectionRate,
        Double avgDaysToResponse,
        Double avgDaysToInterview,
        List<TimeSeriesPointDto> applicationsByMonth,
        List<LabelCountDto> applicationsByCompany,
        List<LabelCountDto> applicationsByRole,
        List<LabelCountDto> applicationsBySource,
        List<LabelCountDto> applicationsByLocation,
        List<LabelCountDto> statusDistribution,
        List<FunnelStageDto> conversionFunnel,
        List<ResumePerformanceDto> resumePerformance,
        Map<String, String> metricExplanations
    ) {}

    public AnalyticsService(
        ApplicationRepository applicationRepository,
        ApplicationEventRepository eventRepository,
        InterviewRepository interviewRepository,
        ReminderRepository reminderRepository,
        ProcessedEmailRepository processedEmailRepository,
        ResumeRepository resumeRepository,
        UserProfileRepository profileRepository,
        AiAnalysisService aiAnalysisService
    ) {
        this.applicationRepository = applicationRepository;
        this.eventRepository = eventRepository;
        this.interviewRepository = interviewRepository;
        this.reminderRepository = reminderRepository;
        this.processedEmailRepository = processedEmailRepository;
        this.resumeRepository = resumeRepository;
        this.profileRepository = profileRepository;
        this.aiAnalysisService = aiAnalysisService;
    }

    @Transactional(readOnly = true)
    public DashboardOverviewDto getDashboardOverview(Long userId) {
        List<Application> apps = applicationRepository.findByUserIdOrderByUpdatedAtDesc(userId);
        List<Interview> interviews = interviewRepository.findByUserIdOrderByInterviewDateAscInterviewTimeAsc(userId);
        List<Reminder> reminders = reminderRepository.findByUserIdAndCompletedFalseOrderByDueAtAsc(userId);
        List<ApplicationEvent> events = eventRepository.findTop15ByUserIdOrderByEventTimestampDesc(userId);
        List<ProcessedEmail> emails = processedEmailRepository.findByUserIdOrderByReceivedAtDesc(userId);

        long total = apps.size();
        long active = apps.stream().filter(a -> ACTIVE_STATUSES.contains(a.getStatus())).count();
        long upcomingInterviews = interviews.stream()
            .filter(i -> "SCHEDULED".equals(i.getOutcome()) && !i.getInterviewDate().isBefore(LocalDate.now()))
            .count();
        long interviewsScheduled = Math.max(upcomingInterviews,
            apps.stream().filter(a -> "INTERVIEW_SCHEDULED".equals(a.getStatus())).count());
        long assessmentsPending = apps.stream().filter(a -> "ASSESSMENT".equals(a.getStatus())).count();
        long offers = apps.stream().filter(a -> "OFFER_RECEIVED".equals(a.getStatus())).count();
        long responded = apps.stream().filter(a -> RESPONSE_STATUSES.contains(a.getStatus())).count();
        long reachedInterview = apps.stream().filter(a -> INTERVIEW_STATUSES.contains(a.getStatus())).count();
        long submittedTotal = apps.stream().filter(a -> !"SAVED".equals(a.getStatus())).count();

        double responseRate = submittedTotal > 0 ? round1((responded * 100.0) / submittedTotal) : 0.0;
        double interviewRate = submittedTotal > 0 ? round1((reachedInterview * 100.0) / submittedTotal) : 0.0;

        KpiCardsDto kpis = new KpiCardsDto(
            total, active, interviewsScheduled, assessmentsPending, offers, responseRate, interviewRate
        );

        List<TimeSeriesPointDto> overTime = buildMonthlyTrends(apps, 6);
        List<LabelCountDto> statusBreakdown = groupAndSort(apps, Application::getStatus);
        List<LabelCountDto> bySource = groupAndSort(apps, Application::getJobSource);

        List<ActivityItemDto> recent = new ArrayList<>();
        for (ApplicationEvent ev : events) {
            recent.add(new ActivityItemDto(
                "event-" + ev.getId(),
                ev.getEventType(),
                ev.getTitle(),
                ev.getDescription(),
                ev.getEventTimestamp(),
                "/applications/" + ev.getApplicationId()
            ));
        }
        for (int i = 0; i < Math.min(5, emails.size()); i++) {
            ProcessedEmail em = emails.get(i);
            recent.add(new ActivityItemDto(
                "email-" + em.getId(),
                "EMAIL_DETECTED",
                "Email: " + em.getSubject(),
                "From " + (em.getSenderName() != null ? em.getSenderName() : em.getSenderEmail()),
                em.getReceivedAt(),
                "/email-intelligence"
            ));
        }
        recent.sort(Comparator.comparing(ActivityItemDto::timestamp).reversed());
        if (recent.size() > 12) recent = recent.subList(0, 12);

        List<UpcomingEventDto> upcoming = new ArrayList<>();
        LocalDate today = LocalDate.now();
        for (Interview iv : interviews) {
            if (!iv.getInterviewDate().isBefore(today) && "SCHEDULED".equals(iv.getOutcome())) {
                upcoming.add(new UpcomingEventDto(
                    "iv-" + iv.getId(),
                    "INTERVIEW",
                    iv.getCompanyName() + " — " + (iv.getRoundName() != null ? iv.getRoundName() : iv.getInterviewType()),
                    iv.getJobTitle(),
                    iv.getInterviewDate(),
                    iv.getInterviewTime() != null ? iv.getInterviewTime().toString() : "TBD",
                    "/interviews"
                ));
            }
        }
        for (Reminder rem : reminders) {
            LocalDate d = rem.getDueAt().atZone(ZoneOffset.UTC).toLocalDate();
            if (!d.isBefore(today)) {
                upcoming.add(new UpcomingEventDto(
                    "rem-" + rem.getId(),
                    rem.getReminderType(),
                    rem.getTitle(),
                    rem.getDescription(),
                    d,
                    rem.getDueAt().atZone(ZoneOffset.UTC).toLocalTime().toString().substring(0, 5),
                    rem.getApplicationId() != null ? "/applications/" + rem.getApplicationId() : "/calendar"
                ));
            }
        }
        upcoming.sort(Comparator.comparing(UpcomingEventDto::date));
        if (upcoming.size() > 8) upcoming = upcoming.subList(0, 8);

        AiInsightsDto insights = buildInsights(userId, apps, responseRate, interviewRate);
        return new DashboardOverviewDto(kpis, overTime, statusBreakdown, bySource, recent, upcoming, insights);
    }

    @Transactional(readOnly = true)
    public FullAnalyticsDto getFullAnalytics(Long userId, LocalDate from, LocalDate to) {
        List<Application> all = applicationRepository.findByUserIdOrderByUpdatedAtDesc(userId);
        List<Application> apps = all.stream()
            .filter(a -> {
                LocalDate d = a.getDateApplied() != null
                    ? a.getDateApplied()
                    : a.getCreatedAt().atZone(ZoneOffset.UTC).toLocalDate();
                if (from != null && d.isBefore(from)) return false;
                if (to != null && d.isAfter(to)) return false;
                return true;
            })
            .toList();

        long total = apps.size();
        long submitted = apps.stream().filter(a -> !"SAVED".equals(a.getStatus())).count();
        long responded = apps.stream().filter(a -> RESPONSE_STATUSES.contains(a.getStatus())).count();
        long assessments = apps.stream().filter(a -> Set.of("ASSESSMENT", "INTERVIEW_SCHEDULED", "INTERVIEW_COMPLETED", "OFFER_RECEIVED").contains(a.getStatus())).count();
        long interviews = apps.stream().filter(a -> INTERVIEW_STATUSES.contains(a.getStatus())).count();
        long offers = apps.stream().filter(a -> "OFFER_RECEIVED".equals(a.getStatus())).count();
        long rejected = apps.stream().filter(a -> "REJECTED".equals(a.getStatus())).count();

        double responseRate = submitted > 0 ? round1(responded * 100.0 / submitted) : 0.0;
        double assessmentRate = submitted > 0 ? round1(assessments * 100.0 / submitted) : 0.0;
        double interviewRate = submitted > 0 ? round1(interviews * 100.0 / submitted) : 0.0;
        double offerRate = submitted > 0 ? round1(offers * 100.0 / submitted) : 0.0;
        double rejectionRate = submitted > 0 ? round1(rejected * 100.0 / submitted) : 0.0;

        // Calculate average days from application to first response / interview from timeline events
        Map<Long, List<ApplicationEvent>> eventsByApp = new HashMap<>();
        for (Application a : apps) {
            eventsByApp.put(a.getId(), eventRepository.findByApplicationIdAndUserIdOrderByEventTimestampDesc(a.getId(), userId));
        }

        List<Double> responseDays = new ArrayList<>();
        List<Double> interviewDays = new ArrayList<>();
        for (Application app : apps) {
            if (app.getDateApplied() == null) continue;
            List<ApplicationEvent> appEvents = eventsByApp.getOrDefault(app.getId(), List.of());
            for (ApplicationEvent ev : appEvents) {
                LocalDate evDate = ev.getEventTimestamp().atZone(ZoneOffset.UTC).toLocalDate();
                long diff = ChronoUnit.DAYS.between(app.getDateApplied(), evDate);
                if (diff < 0 || diff > 180) continue;
                if (Set.of("ASSESSMENT_INVITATION", "INTERVIEW_SCHEDULED", "REJECTION", "OFFER_RECEIVED").contains(ev.getEventType())) {
                    responseDays.add((double) diff);
                }
                if ("INTERVIEW_SCHEDULED".equals(ev.getEventType())) {
                    interviewDays.add((double) diff);
                }
            }
        }
        Double avgDaysToResponse = responseDays.isEmpty() ? null : round1(responseDays.stream().mapToDouble(Double::doubleValue).average().orElse(0));
        Double avgDaysToInterview = interviewDays.isEmpty() ? null : round1(interviewDays.stream().mapToDouble(Double::doubleValue).average().orElse(0));

        List<FunnelStageDto> funnel = List.of(
            new FunnelStageDto("Total Tracked", total, 100.0),
            new FunnelStageDto("Submitted", submitted, total > 0 ? round1(submitted * 100.0 / total) : 0.0),
            new FunnelStageDto("Recruiter Response", responded, submitted > 0 ? round1(responded * 100.0 / submitted) : 0.0),
            new FunnelStageDto("Assessment / Screen", assessments, submitted > 0 ? round1(assessments * 100.0 / submitted) : 0.0),
            new FunnelStageDto("Interview Stage", interviews, submitted > 0 ? round1(interviews * 100.0 / submitted) : 0.0),
            new FunnelStageDto("Offer Received", offers, submitted > 0 ? round1(offers * 100.0 / submitted) : 0.0)
        );

        List<Resume> resumes = resumeRepository.findByUserIdOrderByPrimaryResumeDescUpdatedAtDesc(userId);
        List<ResumePerformanceDto> resumePerf = resumes.stream().map(r -> {
            List<Application> matchedApps = apps.stream().filter(a -> r.getId().equals(a.getResumeId())).toList();
            long appCount = matchedApps.size();
            long ivCount = matchedApps.stream().filter(a -> INTERVIEW_STATUSES.contains(a.getStatus())).count();
            long offerCount = matchedApps.stream().filter(a -> "OFFER_RECEIVED".equals(a.getStatus())).count();
            long respCount = matchedApps.stream().filter(a -> RESPONSE_STATUSES.contains(a.getStatus())).count();
            double respRate = appCount > 0 ? round1(respCount * 100.0 / appCount) : 0.0;
            return new ResumePerformanceDto(r.getId(), r.getVersionName(), appCount, ivCount, offerCount, respRate);
        }).toList();

        Map<String, String> explanations = new LinkedHashMap<>();
        explanations.put("responseRate", "Percentage of submitted applications (excluding Saved drafts) that progressed to Under Review, Assessment, Interview, Offer, or Rejection.");
        explanations.put("interviewRate", "Percentage of submitted applications that reached Interview Scheduled, Interview Completed, or Offer Received.");
        explanations.put("assessmentRate", "Percentage of submitted applications that included an Assessment or advanced further.");
        explanations.put("offerRate", "Percentage of submitted applications resulting in an Offer Received.");
        explanations.put("avgDaysToResponse", "Average calendar days between Date Applied and the first recruiter/status response event.");

        return new FullAnalyticsDto(
            total,
            interviewRate,
            responseRate,
            assessmentRate,
            offerRate,
            rejectionRate,
            avgDaysToResponse,
            avgDaysToInterview,
            buildMonthlyTrends(apps, 12),
            groupAndSort(apps, Application::getCompanyName).stream().limit(10).toList(),
            groupAndSort(apps, Application::getJobTitle).stream().limit(10).toList(),
            groupAndSort(apps, Application::getJobSource),
            groupAndSort(apps, a -> a.getLocation() != null && !a.getLocation().isBlank() ? a.getLocation() : "Unspecified").stream().limit(10).toList(),
            groupAndSort(apps, Application::getStatus),
            funnel,
            resumePerf,
            explanations
        );
    }

    @Transactional(readOnly = true)
    public String exportApplicationsCsv(Long userId) {
        List<Application> apps = applicationRepository.findByUserIdOrderByUpdatedAtDesc(userId);
        StringWriter sw = new StringWriter();
        try (CSVPrinter printer = new CSVPrinter(sw, CSVFormat.DEFAULT.builder()
            .setHeader("ID", "Company", "Job Title", "Status", "Source", "Location", "Work Mode", "Salary Range", "Date Applied", "Priority", "Recruiter", "Recruiter Email")
            .build())) {
            for (Application a : apps) {
                printer.printRecord(
                    a.getId(), a.getCompanyName(), a.getJobTitle(), a.getStatus(),
                    a.getJobSource(), a.getLocation(), a.getWorkMode(), a.getSalaryRange(),
                    a.getDateApplied(), a.getPriority(), a.getRecruiterName(), a.getRecruiterEmail()
                );
            }
        } catch (Exception e) {
            throw new IllegalStateException("CSV export failed", e);
        }
        return sw.toString();
    }

    private List<TimeSeriesPointDto> buildMonthlyTrends(List<Application> apps, int monthsBack) {
        YearMonth now = YearMonth.now();
        Map<YearMonth, List<Application>> byMonth = new LinkedHashMap<>();
        for (int i = monthsBack - 1; i >= 0; i--) {
            byMonth.put(now.minusMonths(i), new ArrayList<>());
        }
        for (Application a : apps) {
            LocalDate d = a.getDateApplied() != null ? a.getDateApplied() : a.getCreatedAt().atZone(ZoneOffset.UTC).toLocalDate();
            YearMonth ym = YearMonth.from(d);
            if (byMonth.containsKey(ym)) {
                byMonth.get(ym).add(a);
            }
        }
        return byMonth.entrySet().stream()
            .map(e -> new TimeSeriesPointDto(
                e.getKey().toString(),
                e.getValue().size(),
                e.getValue().stream().filter(a -> INTERVIEW_STATUSES.contains(a.getStatus())).count(),
                e.getValue().stream().filter(a -> "OFFER_RECEIVED".equals(a.getStatus())).count()
            ))
            .toList();
    }

    private List<LabelCountDto> groupAndSort(List<Application> apps, java.util.function.Function<Application, String> classifier) {
        return apps.stream()
            .collect(Collectors.groupingBy(a -> {
                String v = classifier.apply(a);
                return (v == null || v.isBlank()) ? "Other" : v;
            }, Collectors.counting()))
            .entrySet().stream()
            .sorted(Map.Entry.<String, Long>comparingByValue().reversed())
            .map(e -> new LabelCountDto(e.getKey(), e.getValue()))
            .toList();
    }

    private AiInsightsDto buildInsights(Long userId, List<Application> apps, double responseRate, double interviewRate) {
        if (apps.isEmpty()) {
            return new AiInsightsDto(
                "No applications yet",
                "Add your first applications or switch to Demo Mode to explore live pipeline analytics.",
                "Interview conversion insights will appear once you track applications through screening.",
                List.of("Software Engineer", "Full-Stack Developer", "Backend Engineer"),
                List.of("Upload your resume in Resume Lab to detect skill alignment gaps."),
                List.of("Connect a primary PDF resume to unlock job-specific tailoring.")
            );
        }

        // Best performing source
        Map<String, List<Application>> bySource = apps.stream().collect(Collectors.groupingBy(Application::getJobSource));
        String bestSource = bySource.entrySet().stream()
            .max(Comparator.comparingDouble(e -> {
                long resp = e.getValue().stream().filter(a -> RESPONSE_STATUSES.contains(a.getStatus())).count();
                return e.getValue().isEmpty() ? 0 : (double) resp / e.getValue().size();
            }))
            .map(Map.Entry::getKey)
            .orElse("LinkedIn");

        String respInsight = String.format(
            "Your overall response rate is %.1f%% across %d tracked roles, with %s producing your strongest engagement.",
            responseRate, apps.size(), bestSource
        );
        String convInsight = String.format(
            "%.1f%% of submitted applications reached the interview stage%s",
            interviewRate,
            interviewRate >= 20 ? " — outperforming typical outbound benchmarks." : ". Focusing on referrals and tailored resumes can lift this rate."
        );

        String targetRolesStr = profileRepository.findById(userId).map(UserProfile::getTargetRoles).orElse(null);
        List<String> recommendedRoles = targetRolesStr != null && !targetRolesStr.isBlank()
            ? Arrays.stream(targetRolesStr.split(",")).map(String::trim).filter(s -> !s.isEmpty()).limit(4).toList()
            : apps.stream().map(Application::getJobTitle).distinct().limit(3).toList();

        List<Resume> resumes = resumeRepository.findByUserIdOrderByPrimaryResumeDescUpdatedAtDesc(userId);
        List<String> resumeTips = resumes.isEmpty()
            ? List.of("Upload a PDF resume in Resume Lab to run skill extraction and JD matching.")
            : List.of(
                "Link your primary resume (" + resumes.get(0).getVersionName() + ") to applications to measure version-level response rates.",
                "Tailor top project bullets with latency, scale, or revenue metrics for high-priority roles."
            );

        List<String> skillGaps = List.of(
            "Run Job Match Intelligence on active applications to surface missing JD keywords.",
            "Ensure cloud architecture & observability terms match target role descriptions."
        );

        return new AiInsightsDto(bestSource, respInsight, convInsight, recommendedRoles, skillGaps, resumeTips);
    }

    private double round1(double val) {
        return Math.round(val * 10.0) / 10.0;
    }
}
