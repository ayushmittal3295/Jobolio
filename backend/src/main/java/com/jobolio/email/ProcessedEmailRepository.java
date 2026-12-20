package com.jobolio.email;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface ProcessedEmailRepository extends JpaRepository<ProcessedEmail, Long> {
    List<ProcessedEmail> findByUserIdOrderByReceivedAtDesc(Long userId);
    List<ProcessedEmail> findByUserIdAndDemoTrue(Long userId);
    Optional<ProcessedEmail> findByUserIdAndExternalMessageId(Long userId, String externalMessageId);
    void deleteByUserId(Long userId);
}
