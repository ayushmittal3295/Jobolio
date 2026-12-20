package com.jobolio.application;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.util.List;
import java.util.Optional;

public interface ApplicationRepository extends JpaRepository<Application, Long>, JpaSpecificationExecutor<Application> {
    List<Application> findByUserIdOrderByUpdatedAtDesc(Long userId);
    Optional<Application> findByIdAndUserId(Long id, Long userId);
    List<Application> findByUserIdAndCompanyNameIgnoreCaseAndJobTitleIgnoreCase(Long userId, String companyName, String jobTitle);
    List<Application> findByUserIdAndJobPostingUrlIgnoreCase(Long userId, String jobPostingUrl);
    List<Application> findByUserIdAndNextFollowupDateIsNotNullOrderByNextFollowupDateAsc(Long userId);
}
