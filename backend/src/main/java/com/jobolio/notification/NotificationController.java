package com.jobolio.notification;

import com.jobolio.security.SecurityUtils;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/notifications")
public class NotificationController {
    private final NotificationService notificationService;

    public NotificationController(NotificationService notificationService) {
        this.notificationService = notificationService;
    }

    @GetMapping
    public NotificationService.NotificationSummaryDto list() {
        return notificationService.listNotifications(SecurityUtils.getCurrentUserId());
    }

    @PostMapping("/{id}/read")
    public NotificationService.NotificationDto markRead(@PathVariable Long id) {
        return notificationService.markRead(SecurityUtils.getCurrentUserId(), id);
    }

    @PostMapping("/read-all")
    public ResponseEntity<Map<String, String>> markAllRead() {
        notificationService.markAllRead(SecurityUtils.getCurrentUserId());
        return ResponseEntity.ok(Map.of("message", "All notifications marked as read"));
    }

    @GetMapping("/reminders")
    public List<NotificationService.ReminderDto> listReminders() {
        return notificationService.listReminders(SecurityUtils.getCurrentUserId());
    }

    @PostMapping("/reminders")
    public ResponseEntity<NotificationService.ReminderDto> createReminder(
        @Valid @RequestBody NotificationService.CreateReminderRequest req
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
            .body(notificationService.createReminder(SecurityUtils.getCurrentUserId(), req));
    }

    @PatchMapping("/reminders/{id}/toggle")
    public NotificationService.ReminderDto toggleReminder(@PathVariable Long id) {
        return notificationService.toggleReminder(SecurityUtils.getCurrentUserId(), id);
    }

    @DeleteMapping("/reminders/{id}")
    public ResponseEntity<Map<String, String>> deleteReminder(@PathVariable Long id) {
        notificationService.deleteReminder(SecurityUtils.getCurrentUserId(), id);
        return ResponseEntity.ok(Map.of("message", "Reminder deleted"));
    }
}
