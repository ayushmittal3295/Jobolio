package com.jobolio.notification;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface ReminderRepository extends JpaRepository<Reminder, Long> {
    List<Reminder> findByUserIdOrderByDueAtAsc(Long userId);
    List<Reminder> findByUserIdAndCompletedFalseOrderByDueAtAsc(Long userId);
    Optional<Reminder> findByIdAndUserId(Long id, Long userId);
}
