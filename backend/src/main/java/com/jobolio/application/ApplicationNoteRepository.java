package com.jobolio.application;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface ApplicationNoteRepository extends JpaRepository<ApplicationNote, Long> {
    List<ApplicationNote> findByApplicationIdAndUserIdOrderByCreatedAtDesc(Long applicationId, Long userId);
    Optional<ApplicationNote> findByIdAndApplicationIdAndUserId(Long id, Long applicationId, Long userId);
}
