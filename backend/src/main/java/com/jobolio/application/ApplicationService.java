package com.jobolio.application;

import com.jobolio.common.ConflictException;
import com.jobolio.common.PageResponse;
import com.jobolio.common.ResourceNotFoundException;
import com.jobolio.company.Company;
import com.jobolio.company.CompanyService;
import com.jobolio.notification.NotificationService;
import com.jobolio.notification.Reminder;
import com.jobolio.notification.ReminderRepository;
import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.*;

@Service
public class ApplicationService {
    public static final Set<String> VALID_STATUSES = Set.of(
        "SAVED", "APPLIED", "UNDER_REVIEW", "ASSESSMENT",
        "INTERVIEW_SCHEDULED", "INTERVIEW_COMPLETED",
        "OFFER_RECEIVED", "REJECTED", "WITHDRAWN"
    );

    private final ApplicationRepository applicationRepository;
    private final ApplicationEventRepository eventRepository;
    private final ApplicationNoteRepository noteRepository;
    private final TagRepository tagRepository;
    private final CompanyService companyService;
    private final NotificationService notificationService;
    private final ReminderRepository reminderRepository;

    public ApplicationService(
        ApplicationRepository applicationRepository,
        ApplicationEventRepository eventRepository,
        ApplicationNoteRepository noteRepository,
        TagRepository tagRepository,
        CompanyService companyService,
        NotificationService notificationService,
        ReminderRepository reminderRepository
    ) {
        this.applicationRepository = applicationRepository;
        this.eventRepository = eventRepository;
        this.noteRepository = noteRepository;
        this.tagRepository = tagRepository;
        this.companyService = companyService;
        this.notificationService = notificationService;
        this.reminderRepository = reminderRepository;
    }

    @Transactional(readOnly = true)
    public PageResponse<ApplicationDtos.ApplicationDto> listApplications(
        Long userId,
        String q,
        String status,
        String jobSource,
        String workMode,
        String priority,
        String tagName,
        String sortBy,
        String sortDir,
        int page,
        int size
    ) {
        Sort.Direction direction = "asc".equalsIgnoreCase(sortDir) ? Sort.Direction.ASC : Sort.Direction.DESC;
        String sortField = switch (sortBy != null ? sortBy : "updatedAt") {
            case "dateApplied" -> "dateApplied";
            case "companyName" -> "companyName";
            case "jobTitle" -> "jobTitle";
            case "priority" -> "priority";
            case "status" -> "status";
            default -> "updatedAt";
        };
        Pageable pageable = PageRequest.of(Math.max(0, page), Math.min(100, Math.max(1, size)), Sort.by(direction, sortField));

        Specification<Application> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.equal(root.get("userId"), userId));

            if (q != null && !q.isBlank()) {
                String pattern = "%" + q.trim().toLowerCase(Locale.ROOT) + "%";
                predicates.add(cb.or(
                    cb.like(cb.lower(root.get("companyName")), pattern),
                    cb.like(cb.lower(root.get("jobTitle")), pattern),
                    cb.like(cb.lower(cb.coalesce(root.get("location"), "")), pattern),
                    cb.like(cb.lower(cb.coalesce(root.get("recruiterName"), "")), pattern)
                ));
            }
            if (status != null && !status.isBlank() && !"ALL".equalsIgnoreCase(status)) {
                predicates.add(cb.equal(root.get("status"), status.trim().toUpperCase(Locale.ROOT)));
            }
            if (jobSource != null && !jobSource.isBlank() && !"ALL".equalsIgnoreCase(jobSource)) {
                predicates.add(cb.equal(cb.lower(root.get("jobSource")), jobSource.trim().toLowerCase(Locale.ROOT)));
            }
            if (workMode != null && !workMode.isBlank() && !"ALL".equalsIgnoreCase(workMode)) {
                predicates.add(cb.equal(root.get("workMode"), workMode.trim().toUpperCase(Locale.ROOT)));
            }
            if (priority != null && !priority.isBlank() && !"ALL".equalsIgnoreCase(priority)) {
                predicates.add(cb.equal(root.get("priority"), priority.trim().toUpperCase(Locale.ROOT)));
            }
            if (tagName != null && !tagName.isBlank()) {
                Join<Application, Tag> tagJoin = root.join("tags");
                predicates.add(cb.equal(cb.lower(tagJoin.get("name")), tagName.trim().toLowerCase(Locale.ROOT)));
                query.distinct(true);
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };

        Page<Application> result = applicationRepository.findAll(spec, pageable);
        List<ApplicationDtos.ApplicationDto> dtos = result.getContent().stream().map(this::toDto).toList();
        return new PageResponse<>(dtos, result.getNumber(), result.getSize(), result.getTotalElements(), result.getTotalPages(), result.isLast());
    }

    @Transactional(readOnly = true)
    public ApplicationDtos.DuplicateCheckResult checkDuplicate(Long userId, String companyName, String jobTitle, String jobPostingUrl) {
        Map<Long, Application> matched = new LinkedHashMap<>();
        if (companyName != null && !companyName.isBlank() && jobTitle != null && !jobTitle.isBlank()) {
            applicationRepository.findByUserIdAndCompanyNameIgnoreCaseAndJobTitleIgnoreCase(
                userId, companyName.trim(), jobTitle.trim()
            ).forEach(a -> matched.put(a.getId(), a));
        }
        if (jobPostingUrl != null && !jobPostingUrl.isBlank()) {
            applicationRepository.findByUserIdAndJobPostingUrlIgnoreCase(userId, jobPostingUrl.trim())
                .forEach(a -> matched.put(a.getId(), a));
        }
        List<ApplicationDtos.ApplicationDto> list = matched.values().stream().map(this::toDto).toList();
        return new ApplicationDtos.DuplicateCheckResult(!list.isEmpty(), list);
    }

    @Transactional
    public ApplicationDtos.ApplicationDto createApplication(Long userId, ApplicationDtos.UpsertApplicationRequest req) {
        if (!req.forceCreate()) {
            ApplicationDtos.DuplicateCheckResult dup = checkDuplicate(userId, req.companyName(), req.jobTitle(), req.jobPostingUrl());
            if (dup.duplicateFound()) {
                throw new ConflictException("Possible duplicate application detected for " + req.companyName() + " - " + req.jobTitle());
            }
        }

        Company company = companyService.findOrCreate(userId, req.companyName(), req.companyWebsite(), req.location());

        Application app = new Application();
        app.setUserId(userId);
        app.setCompanyId(company.getId());
        applyFields(userId, app, req);
        app = applicationRepository.save(app);

        recordEvent(app.getId(), userId, "APPLICATION_CREATED",
            "Application created",
            "Added " + app.getJobTitle() + " at " + app.getCompanyName() + " (" + app.getJobSource() + ")",
            true);

        if ("APPLIED".equals(app.getStatus())) {
            recordEvent(app.getId(), userId, "APPLICATION_SUBMITTED",
                "Application submitted",
                "Applied via " + app.getJobSource() + (app.getDateApplied() != null ? " on " + app.getDateApplied() : ""),
                true);
        }

        if (req.initialNote() != null && !req.initialNote().isBlank()) {
            ApplicationNote note = new ApplicationNote();
            note.setApplicationId(app.getId());
            note.setUserId(userId);
            note.setContent(req.initialNote().trim());
            noteRepository.save(note);
        }

        syncFollowupReminder(app);
        return toDto(app);
    }

    @Transactional(readOnly = true)
    public ApplicationDtos.ApplicationDetailDto getDetail(Long userId, Long id) {
        Application app = getOwned(userId, id);
        List<ApplicationDtos.EventDto> events = eventRepository
            .findByApplicationIdAndUserIdOrderByEventTimestampDesc(id, userId)
            .stream()
            .map(this::toEventDto)
            .toList();
        List<ApplicationDtos.NoteDto> notes = noteRepository
            .findByApplicationIdAndUserIdOrderByCreatedAtDesc(id, userId)
            .stream()
            .map(this::toNoteDto)
            .toList();
        return new ApplicationDtos.ApplicationDetailDto(toDto(app), events, notes);
    }

    @Transactional
    public ApplicationDtos.ApplicationDto updateApplication(Long userId, Long id, ApplicationDtos.UpsertApplicationRequest req) {
        Application app = getOwned(userId, id);
        String previousStatus = app.getStatus();
        Company company = companyService.findOrCreate(userId, req.companyName(), req.companyWebsite(), req.location());
        app.setCompanyId(company.getId());
        applyFields(userId, app, req);
        app = applicationRepository.save(app);

        if (!previousStatus.equals(app.getStatus())) {
            handleStatusTransition(app, previousStatus, app.getStatus(), null);
        }
        syncFollowupReminder(app);
        return toDto(app);
    }

    @Transactional
    public ApplicationDtos.ApplicationDto updateStatus(Long userId, Long id, ApplicationDtos.UpdateStatusRequest req) {
        Application app = getOwned(userId, id);
        String nextStatus = normalizeStatus(req.status());
        String prevStatus = app.getStatus();
        if (!prevStatus.equals(nextStatus)) {
            app.setStatus(nextStatus);
            if ("APPLIED".equals(nextStatus) && app.getDateApplied() == null) {
                app.setDateApplied(LocalDate.now());
            }
            app = applicationRepository.save(app);
            handleStatusTransition(app, prevStatus, nextStatus, req.note());
        }
        return toDto(app);
    }

    @Transactional
    public void deleteApplication(Long userId, Long id) {
        Application app = getOwned(userId, id);
        applicationRepository.delete(app);
    }

    @Transactional
    public ApplicationDtos.EventDto addEvent(Long userId, Long appId, ApplicationDtos.CreateEventRequest req) {
        getOwned(userId, appId);
        ApplicationEvent ev = new ApplicationEvent();
        ev.setApplicationId(appId);
        ev.setUserId(userId);
        ev.setEventType(req.eventType().trim().toUpperCase(Locale.ROOT));
        ev.setTitle(req.title().trim());
        ev.setDescription(req.description());
        ev.setEventTimestamp(req.eventTimestamp() != null ? req.eventTimestamp() : Instant.now());
        ev.setAutoGenerated(false);
        return toEventDto(eventRepository.save(ev));
    }

    @Transactional
    public ApplicationDtos.NoteDto addNote(Long userId, Long appId, ApplicationDtos.CreateNoteRequest req) {
        getOwned(userId, appId);
        ApplicationNote note = new ApplicationNote();
        note.setApplicationId(appId);
        note.setUserId(userId);
        note.setContent(req.content().trim());
        return toNoteDto(noteRepository.save(note));
    }

    @Transactional
    public void deleteNote(Long userId, Long appId, Long noteId) {
        ApplicationNote note = noteRepository.findByIdAndApplicationIdAndUserId(noteId, appId, userId)
            .orElseThrow(() -> new ResourceNotFoundException("Note not found"));
        noteRepository.delete(note);
    }

    @Transactional(readOnly = true)
    public List<ApplicationDtos.TagDto> listTags(Long userId) {
        return tagRepository.findByUserIdOrderByNameAsc(userId).stream()
            .map(t -> new ApplicationDtos.TagDto(t.getId(), t.getName(), t.getColor()))
            .toList();
    }

    public Application getOwned(Long userId, Long id) {
        return applicationRepository.findByIdAndUserId(id, userId)
            .orElseThrow(() -> new ResourceNotFoundException("Application not found"));
    }

    public void recordEvent(Long appId, Long userId, String type, String title, String description, boolean autoGenerated) {
        ApplicationEvent ev = new ApplicationEvent();
        ev.setApplicationId(appId);
        ev.setUserId(userId);
        ev.setEventType(type);
        ev.setTitle(title);
        ev.setDescription(description);
        ev.setAutoGenerated(autoGenerated);
        ev.setEventTimestamp(Instant.now());
        eventRepository.save(ev);
    }

    private void handleStatusTransition(Application app, String prev, String next, String customNote) {
        String eventType = switch (next) {
            case "APPLIED" -> "APPLICATION_SUBMITTED";
            case "ASSESSMENT" -> "ASSESSMENT_INVITATION";
            case "INTERVIEW_SCHEDULED" -> "INTERVIEW_SCHEDULED";
            case "INTERVIEW_COMPLETED" -> "INTERVIEW_COMPLETED";
            case "OFFER_RECEIVED" -> "OFFER_RECEIVED";
            case "REJECTED" -> "REJECTION";
            default -> "STATUS_CHANGED";
        };
        String desc = "Status moved from " + prev.replace('_', ' ') + " to " + next.replace('_', ' ')
            + (customNote != null && !customNote.isBlank() ? " — " + customNote.trim() : "");
        recordEvent(app.getId(), app.getUserId(), eventType, "Status updated to " + next.replace('_', ' '), desc, true);

        notificationService.notify(
            app.getUserId(),
            "STATUS_UPDATED",
            app.getCompanyName() + " updated",
            app.getJobTitle() + " moved to " + next.replace('_', ' '),
            "/applications/" + app.getId(),
            app.isDemo()
        );
    }

    private void applyFields(Long userId, Application app, ApplicationDtos.UpsertApplicationRequest req) {
        app.setCompanyName(req.companyName().trim());
        app.setJobTitle(req.jobTitle().trim());
        app.setJobDescription(req.jobDescription());
        app.setCompanyWebsite(req.companyWebsite());
        app.setJobPostingUrl(req.jobPostingUrl());
        app.setJobSource(req.jobSource() != null && !req.jobSource().isBlank() ? req.jobSource().trim() : "LinkedIn");
        app.setLocation(req.location());
        app.setWorkMode(req.workMode() != null && !req.workMode().isBlank() ? req.workMode().toUpperCase(Locale.ROOT) : "HYBRID");
        app.setEmploymentType(req.employmentType() != null && !req.employmentType().isBlank() ? req.employmentType().toUpperCase(Locale.ROOT) : "FULL_TIME");
        app.setSalaryRange(req.salaryRange());
        String status = normalizeStatus(req.status());
        app.setStatus(status);
        app.setDateApplied(req.dateApplied() != null ? req.dateApplied() : ("SAVED".equals(status) ? null : LocalDate.now()));
        app.setResumeId(req.resumeId());
        app.setRecruiterName(req.recruiterName());
        app.setRecruiterEmail(req.recruiterEmail());
        app.setPriority(req.priority() != null && !req.priority().isBlank() ? req.priority().toUpperCase(Locale.ROOT) : "MEDIUM");
        app.setNextFollowupDate(req.nextFollowupDate());

        if (req.tags() != null) {
            Set<Tag> tagSet = new HashSet<>();
            for (String raw : req.tags()) {
                if (raw == null || raw.isBlank()) continue;
                String name = raw.trim();
                Tag tag = tagRepository.findByUserIdAndNameIgnoreCase(userId, name)
                    .orElseGet(() -> {
                        Tag t = new Tag();
                        t.setUserId(userId);
                        t.setName(name);
                        t.setColor("indigo");
                        return tagRepository.save(t);
                    });
                tagSet.add(tag);
            }
            app.setTags(tagSet);
        }
    }

    private void syncFollowupReminder(Application app) {
        if (app.getNextFollowupDate() != null) {
            Reminder rem = new Reminder();
            rem.setUserId(app.getUserId());
            rem.setApplicationId(app.getId());
            rem.setTitle("Follow up: " + app.getCompanyName() + " (" + app.getJobTitle() + ")");
            rem.setDescription("Scheduled application follow-up reminder.");
            rem.setReminderType("FOLLOW_UP");
            rem.setDueAt(app.getNextFollowupDate().atTime(9, 0).toInstant(ZoneOffset.UTC));
            rem.setDemo(app.isDemo());
            reminderRepository.save(rem);
        }
    }

    private String normalizeStatus(String raw) {
        if (raw == null || raw.isBlank()) return "APPLIED";
        String upper = raw.trim().toUpperCase(Locale.ROOT).replace(' ', '_');
        return VALID_STATUSES.contains(upper) ? upper : "APPLIED";
    }

    public ApplicationDtos.ApplicationDto toDto(Application a) {
        List<ApplicationDtos.TagDto> tagDtos = a.getTags().stream()
            .sorted(Comparator.comparing(Tag::getName))
            .map(t -> new ApplicationDtos.TagDto(t.getId(), t.getName(), t.getColor()))
            .toList();
        return new ApplicationDtos.ApplicationDto(
            a.getId(), a.getCompanyId(), a.getResumeId(), a.getCompanyName(), a.getJobTitle(),
            a.getJobDescription(), a.getCompanyWebsite(), a.getJobPostingUrl(), a.getJobSource(),
            a.getLocation(), a.getWorkMode(), a.getEmploymentType(), a.getSalaryRange(),
            a.getDateApplied(), a.getStatus(), a.getRecruiterName(), a.getRecruiterEmail(),
            a.getPriority(), a.getNextFollowupDate(), a.isDemo(), tagDtos, a.getCreatedAt(), a.getUpdatedAt()
        );
    }

    private ApplicationDtos.EventDto toEventDto(ApplicationEvent e) {
        return new ApplicationDtos.EventDto(e.getId(), e.getEventType(), e.getTitle(), e.getDescription(), e.getEventTimestamp(), e.isAutoGenerated());
    }

    private ApplicationDtos.NoteDto toNoteDto(ApplicationNote n) {
        return new ApplicationDtos.NoteDto(n.getId(), n.getContent(), n.getCreatedAt(), n.getUpdatedAt());
    }
}
