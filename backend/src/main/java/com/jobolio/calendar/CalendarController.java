package com.jobolio.calendar;

import com.jobolio.application.Application;
import com.jobolio.application.ApplicationRepository;
import com.jobolio.common.AppProperties;
import com.jobolio.interview.Interview;
import com.jobolio.interview.InterviewRepository;
import com.jobolio.notification.Reminder;
import com.jobolio.notification.ReminderRepository;
import com.jobolio.security.SecurityUtils;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

@RestController
@RequestMapping("/api/v1/calendar")
public class CalendarController {
    private final InterviewRepository interviewRepository;
    private final ReminderRepository reminderRepository;
    private final ApplicationRepository applicationRepository;
    private final AppProperties appProperties;

    public record CalendarEventDto(
        String id,
        String category,
        String title,
        String subtitle,
        LocalDate date,
        String time,
        Long applicationId,
        String status,
        String linkUrl,
        boolean completed
    ) {}

    public record CalendarOverviewDto(
        boolean googleCalendarEnabled,
        List<CalendarEventDto> events
    ) {}

    public CalendarController(
        InterviewRepository interviewRepository,
        ReminderRepository reminderRepository,
        ApplicationRepository applicationRepository,
        AppProperties appProperties
    ) {
        this.interviewRepository = interviewRepository;
        this.reminderRepository = reminderRepository;
        this.applicationRepository = applicationRepository;
        this.appProperties = appProperties;
    }

    @GetMapping("/events")
    public CalendarOverviewDto getEvents(
        @RequestParam(required = false) LocalDate from,
        @RequestParam(required = false) LocalDate to
    ) {
        Long userId = SecurityUtils.getCurrentUserId();
        List<CalendarEventDto> events = new ArrayList<>();

        for (Interview iv : interviewRepository.findByUserIdOrderByInterviewDateAscInterviewTimeAsc(userId)) {
            if (inRange(iv.getInterviewDate(), from, to)) {
                events.add(new CalendarEventDto(
                    "interview-" + iv.getId(),
                    "INTERVIEW",
                    iv.getCompanyName() + " — " + (iv.getRoundName() != null ? iv.getRoundName() : iv.getInterviewType()),
                    iv.getJobTitle(),
                    iv.getInterviewDate(),
                    iv.getInterviewTime() != null ? iv.getInterviewTime().toString() : null,
                    iv.getApplicationId(),
                    iv.getOutcome(),
                    iv.getMeetingLink(),
                    "COMPLETED".equals(iv.getOutcome())
                ));
            }
        }

        for (Reminder rem : reminderRepository.findByUserIdOrderByDueAtAsc(userId)) {
            LocalDate date = rem.getDueAt().atZone(ZoneOffset.UTC).toLocalDate();
            if (inRange(date, from, to)) {
                events.add(new CalendarEventDto(
                    "reminder-" + rem.getId(),
                    rem.getReminderType(),
                    rem.getTitle(),
                    rem.getDescription(),
                    date,
                    rem.getDueAt().atZone(ZoneOffset.UTC).toLocalTime().toString().substring(0, 5),
                    rem.getApplicationId(),
                    rem.isCompleted() ? "COMPLETED" : "PENDING",
                    rem.getApplicationId() != null ? "/applications/" + rem.getApplicationId() : "/calendar",
                    rem.isCompleted()
                ));
            }
        }

        for (Application app : applicationRepository.findByUserIdAndNextFollowupDateIsNotNullOrderByNextFollowupDateAsc(userId)) {
            if (inRange(app.getNextFollowupDate(), from, to)) {
                events.add(new CalendarEventDto(
                    "followup-" + app.getId(),
                    "FOLLOW_UP",
                    "Follow-up: " + app.getCompanyName(),
                    app.getJobTitle(),
                    app.getNextFollowupDate(),
                    "09:00",
                    app.getId(),
                    app.getStatus(),
                    "/applications/" + app.getId(),
                    false
                ));
            }
        }

        events.sort(Comparator.comparing(CalendarEventDto::date).thenComparing(e -> e.time() != null ? e.time() : "99:99"));
        return new CalendarOverviewDto(appProperties.calendar().googleEnabled(), events);
    }

    private boolean inRange(LocalDate date, LocalDate from, LocalDate to) {
        if (date == null) return false;
        if (from != null && date.isBefore(from)) return false;
        if (to != null && date.isAfter(to)) return false;
        return true;
    }
}
