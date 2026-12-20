package com.jobolio.job;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface JobMatchRepository extends JpaRepository<JobMatch, Long> {
    List<JobMatch> findByUserIdOrderByCreatedAtDesc(Long userId);
    Optional<JobMatch> findByIdAndUserId(Long id, Long userId);
}
