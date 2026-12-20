package com.jobolio.notification;

import com.jobolio.common.ResourceNotFoundException;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

@Service
public class NotificationService {
    private final NotificationRepository notificationRepository;
    private final ReminderRepository reminderRepository;

    public record NotificationDto(
        Long id,
        String type,
        String title,
        String message,
        String linkUrl,
        boolean read,
        Instant readAt,
        boolean demo,
        Instant createdAt
    ) {}

    public record NotificationSummaryDto(
        long unreadCount,
        List<NotificationDto> items
    ) {}

    public record ReminderDto(
        Long id,
        Long applicationId,
        String title,
        String description,
        String reminderType,
        Instant dueAt,
        boolean completed,
        Instant completedAt,
        boolean demo
    ) {}

    public record CreateReminderRequest(
        Long applicationId,
        @NotBlank String title,
        String description,
        @NotBlank String reminderType,
        @NotNull Instant dueAt
    ) {}

    public NotificationService(NotificationRepository notificationRepository, ReminderRepository reminderRepository) {
        this.notificationRepository = notificationRepository;
        this.reminderRepository = reminderRepository;
    }

    @Transactional
    public void notify(Long userId, String type, String title, String message, String linkUrl, boolean demo) {
        Notification n = new Notification();
        n.setUserId(userId);
        n.setType(type);
        n.setTitle(title);
        n.setMessage(message);
        n.setLinkUrl(linkUrl);
        n.setDemo(demo);
        notificationRepository.save(n);
    }

    @Transactional(readOnly = true)
    public NotificationSummaryDto listNotifications(Long userId) {
        long unread = notificationRepository.countByUserIdAndReadFalse(userId);
        List<NotificationDto> items = notificationRepository.findByUserIdOrderByCreatedAtDesc(userId)
            .stream()
            .limit(50)
            .map(this::toDto)
            .toList();
        return new NotificationSummaryDto(unread, items);
    }

    @Transactional
    public NotificationDto markRead(Long userId, Long id) {
        Notification n = notificationRepository.findByIdAndUserId(id, userId)
            .orElseThrow(() -> new ResourceNotFoundException("Notification not found"));
        n.setRead(true);
        n.setReadAt(Instant.now());
        return toDto(notificationRepository.save(n));
    }

    @Transactional
    public void markAllRead(Long userId) {
        List<Notification> list = notificationRepository.findByUserIdOrderByCreatedAtDesc(userId);
        Instant now = Instant.now();
        for (Notification n : list) {
            if (!n.isRead()) {
                n.setRead(true);
                n.setReadAt(now);
            }
        }
        notificationRepository.saveAll(list);
    }

    @Transactional(readOnly = true)
    public List<ReminderDto> listReminders(Long userId) {
        return reminderRepository.findByUserIdOrderByDueAtAsc(userId)
            .stream()
            .map(this::toReminderDto)
            .toList();
    }

    @Transactional
    public ReminderDto createReminder(Long userId, CreateReminderRequest req) {
        Reminder r = new Reminder();
        r.setUserId(userId);
        r.setApplicationId(req.applicationId());
        r.setTitle(req.title().trim());
        r.setDescription(req.description());
        r.setReminderType(req.reminderType());
        r.setDueAt(req.dueAt());
        return toReminderDto(reminderRepository.save(r));
    }

    @Transactional
    public ReminderDto toggleReminder(Long userId, Long id) {
        Reminder r = reminderRepository.findByIdAndUserId(id, userId)
            .orElseThrow(() -> new ResourceNotFoundException("Reminder not found"));
        r.setCompleted(!r.isCompleted());
        r.setCompletedAt(r.isCompleted() ? Instant.now() : null);
        return toReminderDto(reminderRepository.save(r));
    }

    @Transactional
    public void deleteReminder(Long userId, Long id) {
        Reminder r = reminderRepository.findByIdAndUserId(id, userId)
            .orElseThrow(() -> new ResourceNotFoundException("Reminder not found"));
        reminderRepository.delete(r);
    }

    private NotificationDto toDto(Notification n) {
        return new NotificationDto(
            n.getId(), n.getType(), n.getTitle(), n.getMessage(), n.getLinkUrl(),
            n.isRead(), n.getReadAt(), n.isDemo(), n.getCreatedAt()
        );
    }

    private ReminderDto toReminderDto(Reminder r) {
        return new ReminderDto(
            r.getId(), r.getApplicationId(), r.getTitle(), r.getDescription(),
            r.getReminderType(), r.getDueAt(), r.isCompleted(), r.getCompletedAt(), r.isDemo()
        );
    }
}
