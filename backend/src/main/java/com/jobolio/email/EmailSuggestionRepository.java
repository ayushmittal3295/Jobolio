package com.jobolio.email;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface EmailSuggestionRepository extends JpaRepository<EmailSuggestion, Long> {
    List<EmailSuggestion> findByUserIdOrderByCreatedAtDesc(Long userId);
    List<EmailSuggestion> findByUserIdAndApprovalStatusOrderByCreatedAtDesc(Long userId, String approvalStatus);
    Optional<EmailSuggestion> findByIdAndUserId(Long id, Long userId);
    void deleteByUserId(Long userId);
}
