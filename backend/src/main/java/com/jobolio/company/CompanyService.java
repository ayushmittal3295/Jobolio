package com.jobolio.company;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Locale;

@Service
public class CompanyService {
    private final CompanyRepository companyRepository;

    public CompanyService(CompanyRepository companyRepository) {
        this.companyRepository = companyRepository;
    }

    public static String normalize(String name) {
        if (name == null) return "";
        return name.trim().toLowerCase(Locale.ROOT)
            .replaceAll("\\b(inc|llc|ltd|corp|corporation|pvt|private|limited|co)\\b\\.?", "")
            .replaceAll("[^a-z0-9]", "");
    }

    @Transactional
    public Company findOrCreate(Long userId, String name, String website, String location) {
        String cleanName = name.trim();
        String norm = normalize(cleanName);
        if (norm.isEmpty()) {
            norm = cleanName.toLowerCase(Locale.ROOT);
        }
        String finalNorm = norm;
        return companyRepository.findByUserIdAndNormalizedName(userId, finalNorm)
            .map(existing -> {
                if ((existing.getWebsite() == null || existing.getWebsite().isBlank()) && website != null && !website.isBlank()) {
                    existing.setWebsite(website.trim());
                }
                if ((existing.getLocation() == null || existing.getLocation().isBlank()) && location != null && !location.isBlank()) {
                    existing.setLocation(location.trim());
                }
                return companyRepository.save(existing);
            })
            .orElseGet(() -> {
                Company c = new Company();
                c.setUserId(userId);
                c.setName(cleanName);
                c.setNormalizedName(finalNorm);
                c.setWebsite(website);
                c.setLocation(location);
                return companyRepository.save(c);
            });
    }

    @Transactional(readOnly = true)
    public List<Company> listForUser(Long userId) {
        return companyRepository.findByUserIdOrderByNameAsc(userId);
    }
}
