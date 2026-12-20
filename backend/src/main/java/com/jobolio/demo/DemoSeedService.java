package com.jobolio.demo;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.jobolio.application.*;
import com.jobolio.assistant.CareerAssistantConversation;
import com.jobolio.assistant.CareerAssistantConversationRepository;
import com.jobolio.assistant.CareerAssistantMessage;
import com.jobolio.assistant.CareerAssistantMessageRepository;
import com.jobolio.auth.DemoAccountProvider;
import com.jobolio.company.Company;
import com.jobolio.company.CompanyService;
import com.jobolio.email.EmailIntelligenceService;
import com.jobolio.interview.Interview;
import com.jobolio.interview.InterviewRepository;
import com.jobolio.job.*;
import com.jobolio.notification.Notification;
import com.jobolio.notification.NotificationRepository;
import com.jobolio.notification.Reminder;
import com.jobolio.notification.ReminderRepository;
import com.jobolio.resume.Resume;
import com.jobolio.resume.ResumeRepository;
import com.jobolio.user.*;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Set;

@Service
public class DemoSeedService implements DemoAccountProvider {
    public static final String DEMO_EMAIL = "demo@jobolio.app";

    private final UserRepository userRepository;
    private final UserProfileRepository profileRepository;
    private final UserPreferenceRepository preferenceRepository;
    private final PasswordEncoder passwordEncoder;
    private final CompanyService companyService;
    private final ResumeRepository resumeRepository;
    private final ApplicationRepository applicationRepository;
    private final ApplicationEventRepository eventRepository;
    private final ApplicationNoteRepository noteRepository;
    private final TagRepository tagRepository;
    private final InterviewRepository interviewRepository;
    private final ReminderRepository reminderRepository;
    private final NotificationRepository notificationRepository;
    private final JobRepository jobRepository;
    private final SavedJobRepository savedJobRepository;
    private final JobMatchRepository jobMatchRepository;
    private final EmailIntelligenceService emailIntelligenceService;
    private final CareerAssistantConversationRepository convRepository;
    private final CareerAssistantMessageRepository msgRepository;
    private final ObjectMapper objectMapper;

    public DemoSeedService(
        UserRepository userRepository,
        UserProfileRepository profileRepository,
        UserPreferenceRepository preferenceRepository,
        PasswordEncoder passwordEncoder,
        CompanyService companyService,
        ResumeRepository resumeRepository,
        ApplicationRepository applicationRepository,
        ApplicationEventRepository eventRepository,
        ApplicationNoteRepository noteRepository,
        TagRepository tagRepository,
        InterviewRepository interviewRepository,
        ReminderRepository reminderRepository,
        NotificationRepository notificationRepository,
        JobRepository jobRepository,
        SavedJobRepository savedJobRepository,
        JobMatchRepository jobMatchRepository,
        EmailIntelligenceService emailIntelligenceService,
        CareerAssistantConversationRepository convRepository,
        CareerAssistantMessageRepository msgRepository,
        ObjectMapper objectMapper
    ) {
        this.userRepository = userRepository;
        this.profileRepository = profileRepository;
        this.preferenceRepository = preferenceRepository;
        this.passwordEncoder = passwordEncoder;
        this.companyService = companyService;
        this.resumeRepository = resumeRepository;
        this.applicationRepository = applicationRepository;
        this.eventRepository = eventRepository;
        this.noteRepository = noteRepository;
        this.tagRepository = tagRepository;
        this.interviewRepository = interviewRepository;
        this.reminderRepository = reminderRepository;
        this.notificationRepository = notificationRepository;
        this.jobRepository = jobRepository;
        this.savedJobRepository = savedJobRepository;
        this.jobMatchRepository = jobMatchRepository;
        this.emailIntelligenceService = emailIntelligenceService;
        this.convRepository = convRepository;
        this.msgRepository = msgRepository;
        this.objectMapper = objectMapper;
    }

    @Override
    @Transactional
    public User ensureDemoUserSeeded() {
        User existing = userRepository.findByEmailIgnoreCase(DEMO_EMAIL).orElse(null);
        if (existing != null) {
            if (applicationRepository.findByUserIdOrderByUpdatedAtDesc(existing.getId()).isEmpty()) {
                seedDemoWorkspace(existing.getId());
            }
            return existing;
        }

        User demo = new User();
        demo.setEmail(DEMO_EMAIL);
        demo.setFullName("Aarav Sharma (Demo)");
        demo.setPasswordHash(passwordEncoder.encode("DemoJobolio!2026"));
        demo.setRole("USER");
        demo.setDemoUser(true);
        demo.setEmailVerified(true);
        demo = userRepository.save(demo);

        UserProfile profile = new UserProfile();
        profile.setUserId(demo.getId());
        profile.setHeadline("Senior Full-Stack & Distributed Systems Engineer");
        profile.setLocation("Bengaluru / Remote");
        profile.setCurrentTitle("Senior Software Engineer");
        profile.setTargetRoles("Staff Software Engineer, Senior Backend Engineer, Full-Stack Lead");
        profile.setExperienceYears(6);
        profile.setLinkedinUrl("https://linkedin.com/in/aarav-demo");
        profile.setGithubUrl("https://github.com/aarav-demo");
        profile.setSummary("6+ years building high-throughput Java, Spring Boot, React, TypeScript, and MySQL SaaS platforms.");
        profileRepository.save(profile);

        UserPreference pref = new UserPreference();
        pref.setUserId(demo.getId());
        pref.setTheme("dark");
        pref.setAutoApplyEmailStatus(false);
        preferenceRepository.save(pref);

        seedDemoWorkspace(demo.getId());
        return demo;
    }

    private void seedDemoWorkspace(Long userId) {
        Resume backendResume = createDemoResume(
            userId, "Backend Systems v4 (Spring + MySQL)", "Backend Engineering",
            "Aarav_Sharma_Backend_v4.pdf",
            "Aarav Sharma - Senior Backend Engineer. 6+ years with Java, Spring Boot, Hibernate, MySQL, Kafka, Redis, Docker, Kubernetes, AWS, REST API, Microservices, System Design, OAuth 2.0, JWT. Reduced p99 API latency by 44% and scaled payment ingestion to 18k req/s.",
            List.of("Java", "Spring Boot", "Hibernate", "MySQL", "Kafka", "Redis", "Docker", "Kubernetes", "AWS", "REST API", "Microservices", "System Design", "OAuth 2.0", "JWT"),
            true
        );
        Resume fullstackResume = createDemoResume(
            userId, "Full-Stack Product v2 (React + TS)", "Full-Stack",
            "Aarav_Sharma_Fullstack_v2.pdf",
            "Aarav Sharma - Full-Stack Engineer. Expertise in React, TypeScript, Next.js, Tailwind CSS, Node.js, Java, Spring Boot, PostgreSQL, MySQL, GraphQL, CI/CD. Led 4x onboarding conversion lift.",
            List.of("React", "TypeScript", "Next.js", "Tailwind CSS", "Node.js", "Java", "Spring Boot", "MySQL", "PostgreSQL", "GraphQL", "CI/CD"),
            false
        );

        Tag dreamTag = createTag(userId, "Dream Role", "indigo");
        Tag referralTag = createTag(userId, "Referral", "emerald");
        Tag remoteTag = createTag(userId, "Remote", "sky");
        Tag urgentTag = createTag(userId, "High Comp", "amber");

        LocalDate today = LocalDate.now();

        Application stripe = createApp(userId, backendResume.getId(), "Stripe", "Backend Software Engineer",
            "Build resilient distributed payment ledgers in Java, Kafka, MySQL, and AWS with strict SLA guarantees.",
            "https://stripe.com", "https://stripe.com/jobs/backend-se", "Referral", "Bengaluru / Remote", "HYBRID",
            "$165k - $205k", today.minusDays(14), "INTERVIEW_SCHEDULED", "Elena Vance", "talent@stripe-recruiting.example.com",
            "HIGH", today.plusDays(2), Set.of(dreamTag, referralTag));

        Application linear = createApp(userId, fullstackResume.getId(), "Linear", "Full-Stack Engineer",
            "Craft ultra-fast React, TypeScript, and distributed sync engines for modern software teams.",
            "https://linear.app", "https://linear.app/careers/fullstack", "Company Career Page", "Remote (Global)", "REMOTE",
            "$170k - $210k", today.minusDays(10), "ASSESSMENT", "Marcus Chen", "marcus@linear-careers.example.com",
            "URGENT", today.plusDays(3), Set.of(dreamTag, remoteTag));

        Application vercel = createApp(userId, fullstackResume.getId(), "Vercel", "Staff Frontend Engineer",
            "Lead developer experience dashboards in React, TypeScript, Next.js, and edge observability.",
            "https://vercel.com", "https://vercel.com/careers/staff-fe", "LinkedIn", "San Francisco / Remote", "REMOTE",
            "$190k - $230k", today.minusDays(6), "APPLIED", "Sara Lin", "careers@vercel-jobs.example.com",
            "HIGH", today.plusDays(5), Set.of(remoteTag, urgentTag));

        Application datadog = createApp(userId, backendResume.getId(), "Datadog", "Senior Distributed Systems Engineer",
            "High-volume telemetry ingestion pipelines using Java, Go, Kafka, Kubernetes, and MySQL.",
            "https://datadoghq.com", "https://careers.datadoghq.com/systems", "LinkedIn", "Remote", "REMOTE",
            "$175k - $215k", today.minusDays(22), "OFFER_RECEIVED", "Priya Nair", "priya@datadog-demo.example.com",
            "URGENT", today.plusDays(1), Set.of(urgentTag, remoteTag));

        Application atlassian = createApp(userId, backendResume.getId(), "Atlassian", "Principal Java Engineer",
            "Scale multi-tenant Jira cloud services with Spring Boot, Microservices, AWS, and PostgreSQL.",
            "https://atlassian.com", "https://atlassian.com/company/careers", "Naukri", "Bengaluru", "HYBRID",
            "₹48L - ₹62L", today.minusDays(18), "INTERVIEW_COMPLETED", "Rohan Kulkarni", "rohan@atlassian-demo.example.com",
            "HIGH", today.plusDays(4), Set.of(dreamTag));

        Application notion = createApp(userId, fullstackResume.getId(), "Notion", "Product Engineer",
            "Build collaborative workspace blocks with React, TypeScript, Node.js, and Redis.",
            "https://notion.so", "https://notion.so/careers", "LinkedIn", "Hybrid", "HYBRID",
            "$165k - $195k", today.minusDays(28), "UNDER_REVIEW", "Hannah Park", "hannah@notion-demo.example.com",
            "MEDIUM", null, Set.of(dreamTag));

        createApp(userId, backendResume.getId(), "CloudScale", "Platform Engineer",
            "Kubernetes platform automation, Terraform, CI/CD, and observability.",
            "https://cloudscale.example.com", "https://cloudscale.example.com/jobs/1", "Indeed", "Hyderabad", "ONSITE",
            "₹36L - ₹45L", today.minusDays(35), "REJECTED", "Talent Ops", "no-reply@cloudscale.example.com",
            "LOW", null, Set.of());

        Application razorpay = createApp(userId, backendResume.getId(), "Razorpay", "Staff Backend Engineer",
            "Core UPI & settlement microservices in Java, Spring Boot, MySQL, and Redis.",
            "https://razorpay.com", "https://razorpay.com/jobs", "Naukri", "Bengaluru", "HYBRID",
            "₹50L - ₹68L", today.minusDays(45), "INTERVIEW_COMPLETED", "Karan Mehta", "karan@razorpay-demo.example.com",
            "HIGH", null, Set.of(referralTag));

        Application figma = createApp(userId, fullstackResume.getId(), "Figma", "Software Engineer, Design Systems",
            "TypeScript, React, WebGL, and accessibility tooling for design editors.",
            "https://figma.com", "https://figma.com/careers", "Company Career Page", "Remote", "REMOTE",
            "$180k - $220k", today.minusDays(2), "SAVED", null, null,
            "MEDIUM", today.plusDays(6), Set.of(remoteTag));

        createApp(userId, backendResume.getId(), "Postman", "Senior API Platform Engineer",
            "Distributed API runtime, Node.js, Java, Microservices, and AWS.",
            "https://postman.com", "https://postman.com/company/careers", "Indeed", "Bengaluru", "HYBRID",
            "₹42L - ₹55L", today.minusDays(65), "REJECTED", "Meera Joshi", "meera@postman-demo.example.com",
            "MEDIUM", null, Set.of());

        // Add timeline events & notes
        addEvent(stripe.getId(), userId, "INTERVIEW_SCHEDULED", "Technical Architecture Interview Scheduled", "45-min system design & distributed ledgers session with Elena Vance.", Instant.now().minus(1, ChronoUnit.DAYS));
        addEvent(datadog.getId(), userId, "OFFER_RECEIVED", "Verbal & Written Offer Received", "Base + equity offer received; reviewing compensation details.", Instant.now().minus(2, ChronoUnit.DAYS));
        addEvent(linear.getId(), userId, "ASSESSMENT_INVITATION", "CodeSignal Engineering Assessment", "90-minute async assessment due in 4 days.", Instant.now().minus(3, ChronoUnit.DAYS));
        addNote(stripe.getId(), userId, "Review idempotency keys, double-entry ledger invariants, and Kafka consumer backpressure before Round 2.");
        addNote(datadog.getId(), userId, "Offer deadline next Friday. Compare total compensation with Atlassian final round.");

        // Interviews
        createInterview(userId, stripe.getId(), "Stripe", "Backend Software Engineer", "TECHNICAL", "Round 2: System Design",
            today.plusDays(2), LocalTime.of(10, 30), "https://meet.google.com/demo-stripe-room", "Elena Vance",
            "Focus on payment idempotency, distributed locking, and MySQL sharding.", "SCHEDULED");
        createInterview(userId, atlassian.getId(), "Atlassian", "Principal Java Engineer", "MANAGERIAL", "Hiring Manager Deep Dive",
            today.plusDays(5), LocalTime.of(15, 0), "https://zoom.us/j/demo-atlassian", "Rohan Kulkarni",
            "Prepare architectural ownership stories and cross-org leadership examples.", "SCHEDULED");
        createInterview(userId, datadog.getId(), "Datadog", "Senior Distributed Systems Engineer", "BEHAVIORAL", "Final Executive Panel",
            today.minusDays(5), LocalTime.of(11, 0), "https://meet.google.com/demo-datadog", "Priya Nair",
            "Strong signal on observability & high-throughput systems.", "COMPLETED",
            "Asked about handling production incidents, cross-team trade-offs, and high-cardinality metrics.",
            "Observability SLIs, Capacity Estimation", 5,
            "Prepared STAR stories landed well; sharpen back-of-the-envelope storage math for metrics.");
        createInterview(userId, razorpay.getId(), "Razorpay", "Staff Backend Engineer", "CODING", "Low-Level Design & Concurrency",
            today.minusDays(12), LocalTime.of(14, 0), "https://meet.google.com/demo-razorpay", "Karan Mehta",
            "Implemented thread-safe rate limiter and transactional outbox.", "COMPLETED",
            "Design a distributed token-bucket rate limiter, MySQL deadlocks, and idempotent settlement retries.",
            "SQL Indexing, Java Concurrency, Capacity Estimation", 4,
            "Solved rate limiter cleanly, but hesitated on MySQL gap locking and index selectivity.");

        // Reminders
        createReminder(userId, linear.getId(), "Complete Linear coding assessment", "90-min CodeSignal test", "ASSESSMENT", Instant.now().plus(3, ChronoUnit.DAYS));
        createReminder(userId, stripe.getId(), "Follow up with Stripe recruiter after design round", "Send thank-you note", "FOLLOW_UP", Instant.now().plus(4, ChronoUnit.DAYS));
        createReminder(userId, figma.getId(), "Tailor resume & submit Figma application", "Use Full-Stack Product v2", "DEADLINE", Instant.now().plus(5, ChronoUnit.DAYS));

        // Notifications
        createNotif(userId, "EMAIL_DETECTED", "Email Intelligence detected 4 sample messages", "Review pending status updates from Stripe, Linear, and Vercel.", "/email-intelligence", false);
        createNotif(userId, "INTERVIEW_UPCOMING", "Upcoming interview: Stripe", "Round 2: System Design scheduled in 2 days.", "/interviews", false);
        createNotif(userId, "ASSESSMENT_DEADLINE", "Assessment due soon: Linear", "CodeSignal assessment deadline approaching.", "/calendar", false);

        // Email Intelligence sample emails
        emailIntelligenceService.runDemoEmailScan(userId);

        // Discoverable Jobs
        Job j1 = createDemoJob(userId, "LinkedIn", "Anthropic", "Backend Infrastructure Engineer", "San Francisco / Remote", "REMOTE", "FULL_TIME", "Senior", "$200k - $260k",
            "https://anthropic.com/careers", "Build reliable, high-throughput inference and distributed API gateways using Python, Rust, Go, Java, Kubernetes, and PostgreSQL.",
            List.of("Java", "Python", "Go", "Kubernetes", "PostgreSQL", "Distributed Systems"));
        Job j2 = createDemoJob(userId, "Company Career Page", "Supabase", "Full-Stack Dashboard Engineer", "Remote", "REMOTE", "FULL_TIME", "Mid-Senior", "$155k - $195k",
            "https://supabase.com/careers", "Build developer-first SQL & observability experiences in React, TypeScript, Next.js, Tailwind CSS, and PostgreSQL.",
            List.of("React", "TypeScript", "Next.js", "Tailwind CSS", "PostgreSQL"));
        createDemoJob(userId, "Naukri", "Flipkart", "Staff Software Engineer (Supply Chain)", "Bengaluru", "HYBRID", "FULL_TIME", "Staff", "₹55L - ₹75L",
            "https://flipkartcareers.com", "Architect event-driven fulfillment platforms with Java, Spring Boot, Kafka, MySQL, and Redis.",
            List.of("Java", "Spring Boot", "Kafka", "MySQL", "Redis", "Microservices"));
        createDemoJob(userId, "Indeed", "Grafana Labs", "Senior Observability Engineer", "Remote", "REMOTE", "FULL_TIME", "Senior", "$170k - $210k",
            "https://grafanalabs.com/careers", "Scale time-series ingestion and alerting pipelines using Go, TypeScript, React, Kubernetes, and AWS.",
            List.of("Go", "TypeScript", "React", "Kubernetes", "AWS"));

        SavedJob sj = new SavedJob();
        sj.setUserId(userId);
        sj.setJobId(j1.getId());
        sj.setStatus("SAVED");
        savedJobRepository.save(sj);

        SavedJob sj2 = new SavedJob();
        sj2.setUserId(userId);
        sj2.setJobId(j2.getId());
        sj2.setStatus("SAVED");
        savedJobRepository.save(sj2);

        // Job Match analysis sample
        JobMatch jm = new JobMatch();
        jm.setUserId(userId);
        jm.setResumeId(backendResume.getId());
        jm.setApplicationId(stripe.getId());
        jm.setJobTitle("Backend Software Engineer");
        jm.setCompanyName("Stripe");
        jm.setJobDescription(stripe.getJobDescription());
        jm.setMatchScore(88);
        jm.setMatchedSkillsJson(toJson(List.of("Java", "Spring Boot", "MySQL", "Kafka", "AWS", "Microservices", "REST API")));
        jm.setMissingSkillsJson(toJson(List.of("Ruby", "Observability SLIs")));
        jm.setRelevantExperienceJson(toJson(List.of("6+ years Java/Spring Boot backend scale (18k req/s)", "44% p99 latency optimization directly relevant to payment SLAs")));
        jm.setRecommendationsJson(toJson(List.of("Highlight ledger consistency and idempotency guarantees in interview intro")));
        jm.setResumeSuggestionsJson(toJson(List.of("Mention explicit SLO/SLI uptime percentages in your top experience block")));
        jm.setInterviewTopicsJson(toJson(List.of("Distributed transactions & idempotency keys", "MySQL indexing & sharding trade-offs", "Kafka consumer lag recovery")));
        jm.setExplanation("Explainable alignment score (88/100): 7 of 9 key backend & distributed systems skills matched. Does not predict hiring outcomes.");
        jm.setProviderUsed("demo-seed");
        jobMatchRepository.save(jm);

        // Career Assistant starter conversation
        CareerAssistantConversation conv = new CareerAssistantConversation();
        conv.setUserId(userId);
        conv.setTitle("Weekly Pipeline Strategy & Stripe Prep");
        conv = convRepository.save(conv);

        CareerAssistantMessage m1 = new CareerAssistantMessage();
        m1.setConversationId(conv.getId());
        m1.setUserId(userId);
        m1.setRole("user");
        m1.setContent("How should I prioritize my active applications and prepare for Stripe this week?");
        msgRepository.save(m1);

        CareerAssistantMessage m2 = new CareerAssistantMessage();
        m2.setConversationId(conv.getId());
        m2.setUserId(userId);
        m2.setRole("assistant");
        m2.setContent("### This Week's Priority Plan (Demo Workspace)\n\n"
            + "1. **Stripe (Interview in 2 days — High Priority):** Focus on double-entry ledger invariants, idempotency keys, and MySQL connection pooling.\n"
            + "2. **Linear (Assessment due in 3 days — Urgent):** Block 90 uninterrupted minutes for your CodeSignal assessment.\n"
            + "3. **Datadog (Offer Received):** Review total compensation breakdown and confirm your decision timeline.\n\n"
            + "You can also review the 4 sample messages in **Email Intelligence** to see how automatic status matching works.");
        msgRepository.save(m2);
    }

    private Resume createDemoResume(Long userId, String version, String category, String filename, String text, List<String> skills, boolean primary) {
        Resume r = new Resume();
        r.setUserId(userId);
        r.setVersionName(version);
        r.setCategory(category);
        r.setOriginalFilename(filename);
        r.setStoredFilename("demo_" + filename);
        r.setContentType("application/pdf");
        r.setFileSizeBytes(184_320);
        r.setExtractedText(text);
        r.setExtractedSkillsJson(toJson(skills));
        r.setAiSummary("Demo resume version with " + skills.size() + " extracted skills.");
        r.setPrimaryResume(primary);
        r.setDemo(true);
        return resumeRepository.save(r);
    }

    private Tag createTag(Long userId, String name, String color) {
        Tag t = new Tag();
        t.setUserId(userId);
        t.setName(name);
        t.setColor(color);
        return tagRepository.save(t);
    }

    private Application createApp(
        Long userId, Long resumeId, String companyName, String title, String jd,
        String website, String url, String source, String location, String workMode,
        String salary, LocalDate dateApplied, String status, String recName, String recEmail,
        String priority, LocalDate followup, Set<Tag> tags
    ) {
        Company c = companyService.findOrCreate(userId, companyName, website, location);
        Application a = new Application();
        a.setUserId(userId);
        a.setCompanyId(c.getId());
        a.setResumeId(resumeId);
        a.setCompanyName(companyName);
        a.setJobTitle(title);
        a.setJobDescription(jd);
        a.setCompanyWebsite(website);
        a.setJobPostingUrl(url);
        a.setJobSource(source);
        a.setLocation(location);
        a.setWorkMode(workMode);
        a.setEmploymentType("FULL_TIME");
        a.setSalaryRange(salary);
        a.setDateApplied(dateApplied);
        a.setStatus(status);
        a.setRecruiterName(recName);
        a.setRecruiterEmail(recEmail);
        a.setPriority(priority);
        a.setNextFollowupDate(followup);
        a.setDemo(true);
        a.setTags(tags);
        a = applicationRepository.save(a);

        addEvent(a.getId(), userId, "APPLICATION_CREATED", "Application created", "Tracked " + title + " at " + companyName,
            (dateApplied != null ? dateApplied : LocalDate.now()).atTime(10, 0).toInstant(ZoneOffset.UTC));
        return a;
    }

    private void addEvent(Long appId, Long userId, String type, String title, String desc, Instant ts) {
        ApplicationEvent ev = new ApplicationEvent();
        ev.setApplicationId(appId);
        ev.setUserId(userId);
        ev.setEventType(type);
        ev.setTitle(title);
        ev.setDescription(desc);
        ev.setEventTimestamp(ts);
        ev.setAutoGenerated(true);
        eventRepository.save(ev);
    }

    private void addNote(Long appId, Long userId, String content) {
        ApplicationNote n = new ApplicationNote();
        n.setApplicationId(appId);
        n.setUserId(userId);
        n.setContent(content);
        noteRepository.save(n);
    }

    private void createInterview(Long userId, Long appId, String company, String title, String type, String round, LocalDate date, LocalTime time, String link, String rec, String prep, String outcome) {
        createInterview(userId, appId, company, title, type, round, date, time, link, rec, prep, outcome, null, null, null, null);
    }

    private void createInterview(Long userId, Long appId, String company, String title, String type, String round, LocalDate date, LocalTime time, String link, String rec, String prep, String outcome, String questionsAsked, String weakTopics, Integer selfRating, String reflectionSummary) {
        Interview iv = new Interview();
        iv.setUserId(userId);
        iv.setApplicationId(appId);
        iv.setCompanyName(company);
        iv.setJobTitle(title);
        iv.setInterviewType(type);
        iv.setRoundName(round);
        iv.setInterviewDate(date);
        iv.setInterviewTime(time);
        iv.setDurationMinutes(45);
        iv.setMeetingLink(link);
        iv.setRecruiterName(rec);
        iv.setPrepNotes(prep);
        iv.setOutcome(outcome);
        iv.setQuestionsAsked(questionsAsked);
        iv.setWeakTopics(weakTopics);
        iv.setSelfRating(selfRating);
        iv.setReflectionSummary(reflectionSummary);
        iv.setDemo(true);
        interviewRepository.save(iv);
    }

    private void createReminder(Long userId, Long appId, String title, String desc, String type, Instant dueAt) {
        Reminder r = new Reminder();
        r.setUserId(userId);
        r.setApplicationId(appId);
        r.setTitle(title);
        r.setDescription(desc);
        r.setReminderType(type);
        r.setDueAt(dueAt);
        r.setDemo(true);
        reminderRepository.save(r);
    }

    private void createNotif(Long userId, String type, String title, String msg, String link, boolean read) {
        Notification n = new Notification();
        n.setUserId(userId);
        n.setType(type);
        n.setTitle(title);
        n.setMessage(msg);
        n.setLinkUrl(link);
        n.setRead(read);
        n.setDemo(true);
        notificationRepository.save(n);
    }

    private Job createDemoJob(Long userId, String source, String company, String title, String location, String workMode, String empType, String exp, String salary, String url, String desc, List<String> skills) {
        Job j = new Job();
        j.setUserId(userId);
        j.setSource(source);
        j.setCompanyName(company);
        j.setTitle(title);
        j.setLocation(location);
        j.setWorkMode(workMode);
        j.setEmploymentType(empType);
        j.setExperienceLevel(exp);
        j.setSalaryRange(salary);
        j.setJobUrl(url);
        j.setDescription(desc);
        j.setSkillsJson(toJson(skills));
        j.setPostedAt(LocalDate.now().minusDays(2));
        j.setDemo(true);
        return jobRepository.save(j);
    }

    private String toJson(Object obj) {
        try {
            return objectMapper.writeValueAsString(obj);
        } catch (Exception e) {
            return "[]";
        }
    }
}
