package com.jobolio.interview;

import org.springframework.data.jpa.repository.JpaRepository;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface InterviewRepository extends JpaRepository<Interview, Long> {
    List<Interview> findByUserIdOrderByInterviewDateAscInterviewTimeAsc(Long userId);
    List<Interview> findByUserIdAndInterviewDateGreaterThanEqualOrderByInterviewDateAscInterviewTimeAsc(Long userId, LocalDate from);
    Optional<Interview> findByIdAndUserId(Long id, Long userId);
}
