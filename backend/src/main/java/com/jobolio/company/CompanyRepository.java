package com.jobolio.company;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface CompanyRepository extends JpaRepository<Company, Long> {
    List<Company> findByUserIdOrderByNameAsc(Long userId);
    Optional<Company> findByUserIdAndNormalizedName(Long userId, String normalizedName);
    Optional<Company> findByIdAndUserId(Long id, Long userId);
}
