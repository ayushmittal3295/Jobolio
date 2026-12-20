package com.jobolio.email;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;

public interface EmailIntegrationRepository extends JpaRepository<EmailIntegration, Long> {
    Optional<EmailIntegration> findByUserIdAndProvider(Long userId, String provider);
}
