package com.jobolio.application;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface ApplicationEventRepository extends JpaRepository<ApplicationEvent, Long> {
    List<ApplicationEvent> findByApplicationIdAndUserIdOrderByEventTimestampDesc(Long applicationId, Long userId);
    List<ApplicationEvent> findTop15ByUserIdOrderByEventTimestampDesc(Long userId);
}
