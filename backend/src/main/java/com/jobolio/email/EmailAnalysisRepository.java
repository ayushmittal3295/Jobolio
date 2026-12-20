package com.jobolio.email;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface EmailAnalysisRepository extends JpaRepository<EmailAnalysis, Long> {
    List<EmailAnalysis> findByUserId(Long userId);
    Optional<EmailAnalysis> findByProcessedEmailId(Long processedEmailId);
    void deleteByUserId(Long userId);
}
