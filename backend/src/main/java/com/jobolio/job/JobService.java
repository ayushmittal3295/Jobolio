package com.jobolio.job;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jobolio.ai.AiAnalysisService;
import com.jobolio.ai.SkillExtractor;
import com.jobolio.application.ApplicationDtos;
import com.jobolio.application.ApplicationService;
import com.jobolio.common.BadRequestException;
import com.jobolio.common.ResourceNotFoundException;
import com.jobolio.resume.Resume;
import com.jobolio.resume.ResumeRepository;
import jakarta.validation.constraints.NotBlank;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVRecord;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.InputStreamReader;
import java.io.Reader;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.time.LocalDate;
import java.util.*;

@Service
public class JobService {
    private final JobRepository jobRepository;
    private final SavedJobRepository savedJobRepository;
    private final JobMatchRepository jobMatchRepository;
    private final ResumeRepository resumeRepository;
    private final ApplicationService applicationService;
    private final AiAnalysisService aiAnalysisService;
    private final SkillExtractor skillExtractor;
    private final JobTrustGuardService jobTrustGuardService;
    private final ObjectMapper objectMapper;

    public record JobDto(
        Long id,
        String source,
        String companyName,
        String title,
        String location,
        String workMode,
        String employmentType,
        String experienceLevel,
        String salaryRange,
        String jobUrl,
        String description,
        List<String> skills,
        LocalDate postedAt,
        boolean saved,
        String savedStatus,
        Long appliedApplicationId,
        boolean demo,
        Instant createdAt,
        int trustScore,
        String riskLevel
    ) {}

    public record CreateJobRequest(
        @NotBlank String companyName,
        @NotBlank String title,
        String source,
        String location,
        String workMode,
        String employmentType,
        String experienceLevel,
        String salaryRange,
        String jobUrl,
        String description,
        LocalDate postedAt
    ) {}

    public record BrowserCaptureRequest(
        @NotBlank String jobUrl,
        @NotBlank String title,
        @NotBlank String companyName,
        String source,
        String location,
        String workMode,
        String employmentType,
        String salaryRange,
        String description,
        boolean autoCreateApplication,
        String applicationStatus,
        String idempotencyKey,
        boolean forceSave
    ) {}

    public record SecurityCheckRequest(
        @NotBlank String title,
        String companyName,
        String description
    ) {}

    public record AnalyzeMatchRequest(
        Long resumeId,
        String resumeText,
        Long applicationId,
        Long jobId,
        @NotBlank String jobTitle,
        String companyName,
        @NotBlank String jobDescription
    ) {}

    public record JobMatchDto(
        Long id,
        Long resumeId,
        Long applicationId,
        Long jobId,
        String jobTitle,
        String companyName,
        String jobDescription,
        int matchScore,
        List<String> matchedSkills,
        List<String> missingSkills,
        List<String> relevantExperience,
        List<String> recommendations,
        List<String> resumeSuggestions,
        List<String> interviewTopics,
        String explanation,
        String providerUsed,
        Instant createdAt
    ) {}

    public JobService(
        JobRepository jobRepository,
        SavedJobRepository savedJobRepository,
        JobMatchRepository jobMatchRepository,
        ResumeRepository resumeRepository,
        ApplicationService applicationService,
        AiAnalysisService aiAnalysisService,
        SkillExtractor skillExtractor,
        JobTrustGuardService jobTrustGuardService,
        ObjectMapper objectMapper
    ) {
        this.jobRepository = jobRepository;
        this.savedJobRepository = savedJobRepository;
        this.jobMatchRepository = jobMatchRepository;
        this.resumeRepository = resumeRepository;
        this.applicationService = applicationService;
        this.aiAnalysisService = aiAnalysisService;
        this.skillExtractor = skillExtractor;
        this.jobTrustGuardService = jobTrustGuardService;
        this.objectMapper = objectMapper;
    }

    public JobTrustGuardService.SecurityScanResult analyzeTrust(SecurityCheckRequest req) {
        return jobTrustGuardService.analyze(req.title(), req.companyName(), req.description());
    }

    @Transactional(readOnly = true)
    public List<JobDto> searchJobs(
        Long userId,
        String q,
        String location,
        String experienceLevel,
        String salary,
        String workMode,
        String employmentType,
        boolean savedOnly
    ) {
        List<Job> all = jobRepository.findByUserIdOrderByCreatedAtDesc(userId);
        Map<Long, SavedJob> savedMap = new HashMap<>();
        savedJobRepository.findByUserIdOrderByUpdatedAtDesc(userId).forEach(s -> savedMap.put(s.getJobId(), s));

        return all.stream()
            .filter(j -> matchesQuery(j, q))
            .filter(j -> location == null || location.isBlank() || (j.getLocation() != null && j.getLocation().toLowerCase(Locale.ROOT).contains(location.trim().toLowerCase(Locale.ROOT))))
            .filter(j -> experienceLevel == null || experienceLevel.isBlank() || "ALL".equalsIgnoreCase(experienceLevel) || (j.getExperienceLevel() != null && j.getExperienceLevel().equalsIgnoreCase(experienceLevel.trim())))
            .filter(j -> salary == null || salary.isBlank() || (j.getSalaryRange() != null && j.getSalaryRange().toLowerCase(Locale.ROOT).contains(salary.trim().toLowerCase(Locale.ROOT))))
            .filter(j -> workMode == null || workMode.isBlank() || "ALL".equalsIgnoreCase(workMode) || j.getWorkMode().equalsIgnoreCase(workMode.trim()))
            .filter(j -> employmentType == null || employmentType.isBlank() || "ALL".equalsIgnoreCase(employmentType) || j.getEmploymentType().equalsIgnoreCase(employmentType.trim()))
            .filter(j -> !savedOnly || savedMap.containsKey(j.getId()))
            .map(j -> toDto(j, savedMap.get(j.getId())))
            .toList();
    }

    @Transactional
    public JobDto createJob(Long userId, CreateJobRequest req) {
        validateOptionalUrl(req.jobUrl());
        Job job = new Job();
        job.setUserId(userId);
        job.setSource(req.source() != null && !req.source().isBlank() ? req.source().trim() : "MANUAL");
        job.setCompanyName(req.companyName().trim());
        job.setTitle(req.title().trim());
        job.setLocation(req.location());
        job.setWorkMode(req.workMode() != null && !req.workMode().isBlank() ? req.workMode().toUpperCase(Locale.ROOT) : "HYBRID");
        job.setEmploymentType(req.employmentType() != null && !req.employmentType().isBlank() ? req.employmentType().toUpperCase(Locale.ROOT) : "FULL_TIME");
        job.setExperienceLevel(req.experienceLevel());
        job.setSalaryRange(req.salaryRange());
        job.setJobUrl(req.jobUrl());
        job.setDescription(req.description());
        job.setPostedAt(req.postedAt() != null ? req.postedAt() : LocalDate.now());
        List<String> skills = skillExtractor.extractSkills(req.title() + "\n" + (req.description() != null ? req.description() : ""));
        job.setSkillsJson(writeJson(skills));
        job = jobRepository.save(job);
        return toDto(job, null);
    }

    @Transactional
    public Map<String, Object> captureFromBrowserExtension(Long userId, BrowserCaptureRequest req) {
        return captureFromBrowserExtension(userId, req, null);
    }

    @Transactional
    public Map<String, Object> captureFromBrowserExtension(
        Long userId,
        BrowserCaptureRequest req,
        String headerIdempotencyKey
    ) {
        validateOptionalUrl(req.jobUrl());
        String captureKey = resolveCaptureKey(headerIdempotencyKey, req.idempotencyKey(), req.jobUrl());

        Optional<Job> existingJob = jobRepository.findByUserIdAndExternalId(userId, captureKey);
        if (existingJob.isPresent()) {
            return buildCaptureResponse(userId, existingJob.get(), captureKey, true, req);
        }

        JobTrustGuardService.SecurityScanResult scan = jobTrustGuardService.analyze(
            req.title(), req.companyName(), req.description()
        );
        if ("HIGH".equals(scan.riskLevel()) && !req.forceSave()) {
            throw new BadRequestException(
                "Job Trust Guard blocked capture (Score " + scan.trustScore()
                    + "/100 — High Risk). Check 'Save anyway' in the extension to override."
            );
        }

        Job job = new Job();
        job.setUserId(userId);
        job.setExternalId(captureKey);
        job.setSource(req.source() != null && !req.source().isBlank() ? req.source().trim() : "BROWSER_CAPTURE");
        job.setCompanyName(req.companyName().trim());
        job.setTitle(req.title().trim());
        job.setLocation(req.location());
        job.setWorkMode(req.workMode() != null && !req.workMode().isBlank() ? req.workMode().toUpperCase(Locale.ROOT) : "HYBRID");
        job.setEmploymentType(req.employmentType() != null && !req.employmentType().isBlank() ? req.employmentType().toUpperCase(Locale.ROOT) : "FULL_TIME");
        job.setSalaryRange(req.salaryRange());
        job.setJobUrl(req.jobUrl());
        job.setDescription(req.description());
        job.setPostedAt(LocalDate.now());
        List<String> skills = skillExtractor.extractSkills(req.title() + "\n" + (req.description() != null ? req.description() : ""));
        job.setSkillsJson(writeJson(skills));
        job = jobRepository.save(job);

        return buildCaptureResponse(userId, job, captureKey, false, req);
    }

    @Transactional(readOnly = true)
    public Optional<Map<String, Object>> findExistingCapture(
        Long userId,
        BrowserCaptureRequest req,
        String headerIdempotencyKey
    ) {
        String captureKey = resolveCaptureKey(headerIdempotencyKey, req.idempotencyKey(), req.jobUrl());
        return jobRepository.findByUserIdAndExternalId(userId, captureKey)
            .map(job -> buildCaptureReadResponse(userId, job, captureKey));
    }

    private Map<String, Object> buildCaptureResponse(
        Long userId,
        Job job,
        String captureKey,
        boolean deduplicated,
        BrowserCaptureRequest req
    ) {
        SavedJob saved = savedJobRepository.findByUserIdAndJobId(userId, job.getId()).orElseGet(() -> {
            SavedJob s = new SavedJob();
            s.setUserId(userId);
            s.setJobId(job.getId());
            s.setStatus("SAVED");
            return savedJobRepository.save(s);
        });

        ApplicationDtos.ApplicationDto appDto = resolveExistingApplication(userId, saved, job);
        if (appDto == null && req.autoCreateApplication()) {
            String targetStatus = req.applicationStatus() != null && !req.applicationStatus().isBlank()
                ? req.applicationStatus()
                : "SAVED";
            appDto = applyToJob(userId, job.getId(), targetStatus);
            saved = savedJobRepository.findByUserIdAndJobId(userId, job.getId()).orElse(saved);
        }

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("job", toDto(job, saved));
        result.put("application", appDto);
        result.put("idempotencyKey", captureKey);
        result.put("deduplicated", deduplicated);
        result.put("securityScan", jobTrustGuardService.analyze(job.getTitle(), job.getCompanyName(), job.getDescription()));
        result.put("capturedVia", "browser-capture-api");
        return result;
    }

    private Map<String, Object> buildCaptureReadResponse(Long userId, Job job, String captureKey) {
        SavedJob saved = savedJobRepository.findByUserIdAndJobId(userId, job.getId()).orElse(null);
        ApplicationDtos.ApplicationDto appDto = resolveExistingApplication(userId, saved, job);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("job", toDto(job, saved));
        result.put("application", appDto);
        result.put("idempotencyKey", captureKey);
        result.put("deduplicated", true);
        result.put("securityScan", jobTrustGuardService.analyze(job.getTitle(), job.getCompanyName(), job.getDescription()));
        result.put("capturedVia", "browser-capture-api");
        return result;
    }

    private ApplicationDtos.ApplicationDto resolveExistingApplication(Long userId, SavedJob saved, Job job) {
        if (saved != null && saved.getAppliedApplicationId() != null) {
            try {
                return applicationService.getDetail(userId, saved.getAppliedApplicationId()).application();
            } catch (ResourceNotFoundException ignored) {
                // Linked application may have been deleted; check URL/title match next.
            }
        }
        ApplicationDtos.DuplicateCheckResult dup = applicationService.checkDuplicate(
            userId, job.getCompanyName(), job.getTitle(), job.getJobUrl()
        );
        return dup.matches().isEmpty() ? null : dup.matches().get(0);
    }

    private String resolveCaptureKey(String headerKey, String bodyKey, String jobUrl) {
        String candidate = headerKey != null && !headerKey.isBlank()
            ? headerKey.trim()
            : (bodyKey != null && !bodyKey.isBlank() ? bodyKey.trim() : null);
        if (candidate != null) {
            return candidate.length() <= 200 ? candidate : "key:" + sha256Hex(candidate);
        }
        String normalized = normalizeUrlForKey(jobUrl);
        return "url:" + sha256Hex(normalized);
    }

    private String normalizeUrlForKey(String rawUrl) {
        if (rawUrl == null || rawUrl.isBlank()) return "";
        String trimmed = rawUrl.trim();
        try {
            URI uri = URI.create(trimmed);
            String host = uri.getHost() != null ? uri.getHost().toLowerCase(Locale.ROOT) : "";
            String path = uri.getPath() != null ? uri.getPath().replaceAll("/+$", "") : "";
            String query = uri.getQuery() != null ? uri.getQuery() : "";
            return (uri.getScheme() != null ? uri.getScheme().toLowerCase(Locale.ROOT) : "https")
                + "://" + host + path + (query.isEmpty() ? "" : "?" + query);
        } catch (IllegalArgumentException e) {
            return trimmed.toLowerCase(Locale.ROOT).replaceAll("/+$", "");
        }
    }

    private String sha256Hex(String input) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] digest = md.digest(input.getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder(digest.length * 2);
            for (byte b : digest) {
                hex.append(String.format("%02x", b));
            }
            return hex.toString();
        } catch (Exception e) {
            return Integer.toHexString(input.hashCode());
        }
    }

    @Transactional
    public List<JobDto> importCsv(Long userId, MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new BadRequestException("CSV file is required");
        }
        List<JobDto> imported = new ArrayList<>();
        try (Reader reader = new InputStreamReader(file.getInputStream(), StandardCharsets.UTF_8);
             CSVParser parser = CSVFormat.DEFAULT.builder().setHeader().setSkipHeaderRecord(true).setIgnoreHeaderCase(true).setTrim(true).build().parse(reader)) {
            for (CSVRecord record : parser) {
                String company = getCsvField(record, "company", "company_name", "companyName");
                String title = getCsvField(record, "title", "job_title", "jobTitle", "role");
                if (company == null || company.isBlank() || title == null || title.isBlank()) continue;
                JobDto dto = createJob(userId, new CreateJobRequest(
                    company,
                    title,
                    defaultIfBlank(getCsvField(record, "source", "job_source"), "CSV_IMPORT"),
                    getCsvField(record, "location"),
                    defaultIfBlank(getCsvField(record, "work_mode", "workMode"), "HYBRID"),
                    defaultIfBlank(getCsvField(record, "employment_type", "employmentType"), "FULL_TIME"),
                    getCsvField(record, "experience_level", "experience"),
                    getCsvField(record, "salary", "salary_range"),
                    getCsvField(record, "url", "job_url", "link"),
                    getCsvField(record, "description"),
                    LocalDate.now()
                ));
                imported.add(dto);
            }
        } catch (Exception e) {
            throw new BadRequestException("Failed to parse CSV file: " + e.getMessage());
        }
        return imported;
    }

    @Transactional
    public JobDto toggleSave(Long userId, Long jobId) {
        Job job = jobRepository.findByIdAndUserId(jobId, userId)
            .orElseThrow(() -> new ResourceNotFoundException("Job not found"));
        Optional<SavedJob> existing = savedJobRepository.findByUserIdAndJobId(userId, jobId);
        if (existing.isPresent()) {
            savedJobRepository.delete(existing.get());
            return toDto(job, null);
        }
        SavedJob saved = new SavedJob();
        saved.setUserId(userId);
        saved.setJobId(jobId);
        saved.setStatus("SAVED");
        saved = savedJobRepository.save(saved);
        return toDto(job, saved);
    }

    @Transactional
    public ApplicationDtos.ApplicationDto applyToJob(Long userId, Long jobId, String status) {
        Job job = jobRepository.findByIdAndUserId(jobId, userId)
            .orElseThrow(() -> new ResourceNotFoundException("Job not found"));
        ApplicationDtos.ApplicationDto app = applicationService.createApplication(userId, new ApplicationDtos.UpsertApplicationRequest(
            job.getCompanyName(),
            job.getTitle(),
            job.getDescription(),
            null,
            job.getJobUrl(),
            job.getSource(),
            job.getLocation(),
            job.getWorkMode(),
            job.getEmploymentType(),
            job.getSalaryRange(),
            "SAVED".equalsIgnoreCase(status) ? null : LocalDate.now(),
            status != null ? status : "APPLIED",
            null,
            null,
            null,
            "MEDIUM",
            null,
            List.of(),
            null,
            true
        ));
        SavedJob saved = savedJobRepository.findByUserIdAndJobId(userId, jobId).orElseGet(() -> {
            SavedJob s = new SavedJob();
            s.setUserId(userId);
            s.setJobId(jobId);
            return s;
        });
        saved.setStatus("APPLIED");
        saved.setAppliedApplicationId(app.id());
        savedJobRepository.save(saved);
        return app;
    }

    @Transactional
    public JobMatchDto analyzeMatch(Long userId, AnalyzeMatchRequest req) {
        String resumeText = req.resumeText();
        Long resolvedResumeId = req.resumeId();
        if (resolvedResumeId != null) {
            Resume resume = resumeRepository.findByIdAndUserId(resolvedResumeId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Resume not found"));
            if (resumeText == null || resumeText.isBlank()) {
                resumeText = resume.getExtractedText();
            }
        }
        if (resumeText == null || resumeText.isBlank()) {
            throw new BadRequestException("Provide a resume selection or resume text to analyze");
        }

        AiAnalysisService.JobMatchResult res = aiAnalysisService.analyzeJobMatch(
            resumeText, req.jobTitle(), req.companyName(), req.jobDescription()
        );

        JobMatch entity = new JobMatch();
        entity.setUserId(userId);
        entity.setResumeId(resolvedResumeId);
        entity.setApplicationId(req.applicationId());
        entity.setJobId(req.jobId());
        entity.setJobTitle(req.jobTitle().trim());
        entity.setCompanyName(req.companyName());
        entity.setJobDescription(req.jobDescription());
        entity.setMatchScore(res.matchScore());
        entity.setMatchedSkillsJson(writeJson(res.matchedSkills()));
        entity.setMissingSkillsJson(writeJson(res.missingSkills()));
        entity.setRelevantExperienceJson(writeJson(res.relevantExperience()));
        entity.setRecommendationsJson(writeJson(res.recommendations()));
        entity.setResumeSuggestionsJson(writeJson(res.resumeSuggestions()));
        entity.setInterviewTopicsJson(writeJson(res.interviewTopics()));
        entity.setExplanation(res.explanation());
        entity.setProviderUsed(res.providerUsed());
        entity = jobMatchRepository.save(entity);

        return toMatchDto(entity);
    }

    @Transactional(readOnly = true)
    public List<JobMatchDto> listMatches(Long userId) {
        return jobMatchRepository.findByUserIdOrderByCreatedAtDesc(userId).stream()
            .map(this::toMatchDto)
            .toList();
    }

    private boolean matchesQuery(Job j, String q) {
        if (q == null || q.isBlank()) return true;
        String needle = q.trim().toLowerCase(Locale.ROOT);
        return j.getTitle().toLowerCase(Locale.ROOT).contains(needle)
            || j.getCompanyName().toLowerCase(Locale.ROOT).contains(needle)
            || (j.getDescription() != null && j.getDescription().toLowerCase(Locale.ROOT).contains(needle))
            || (j.getSkillsJson() != null && j.getSkillsJson().toLowerCase(Locale.ROOT).contains(needle));
    }

    private void validateOptionalUrl(String url) {
        if (url == null || url.isBlank()) return;
        try {
            URI uri = URI.create(url.trim());
            String scheme = uri.getScheme();
            if (scheme == null || (!"http".equalsIgnoreCase(scheme) && !"https".equalsIgnoreCase(scheme))) {
                throw new BadRequestException("Job URL must start with http:// or https://");
            }
        } catch (IllegalArgumentException e) {
            throw new BadRequestException("Invalid job URL format");
        }
    }

    private String getCsvField(CSVRecord record, String... names) {
        for (String name : names) {
            if (record.isMapped(name)) {
                return record.get(name);
            }
        }
        return null;
    }

    private String defaultIfBlank(String val, String fallback) {
        return val == null || val.isBlank() ? fallback : val.trim();
    }

    private JobDto toDto(Job j, SavedJob saved) {
        JobTrustGuardService.SecurityScanResult scan = jobTrustGuardService.analyze(
            j.getTitle(), j.getCompanyName(), j.getDescription()
        );
        return new JobDto(
            j.getId(), j.getSource(), j.getCompanyName(), j.getTitle(), j.getLocation(),
            j.getWorkMode(), j.getEmploymentType(), j.getExperienceLevel(), j.getSalaryRange(),
            j.getJobUrl(), j.getDescription(), readJsonList(j.getSkillsJson()), j.getPostedAt(),
            saved != null, saved != null ? saved.getStatus() : null,
            saved != null ? saved.getAppliedApplicationId() : null, j.isDemo(), j.getCreatedAt(),
            scan.trustScore(), scan.riskLevel()
        );
    }

    private JobMatchDto toMatchDto(JobMatch m) {
        return new JobMatchDto(
            m.getId(), m.getResumeId(), m.getApplicationId(), m.getJobId(),
            m.getJobTitle(), m.getCompanyName(), m.getJobDescription(), m.getMatchScore(),
            readJsonList(m.getMatchedSkillsJson()), readJsonList(m.getMissingSkillsJson()),
            readJsonList(m.getRelevantExperienceJson()), readJsonList(m.getRecommendationsJson()),
            readJsonList(m.getResumeSuggestionsJson()), readJsonList(m.getInterviewTopicsJson()),
            m.getExplanation(), m.getProviderUsed(), m.getCreatedAt()
        );
    }

    private List<String> readJsonList(String json) {
        if (json == null || json.isBlank()) return List.of();
        try {
            return objectMapper.readValue(json, new TypeReference<>() {});
        } catch (Exception e) {
            return List.of();
        }
    }

    private String writeJson(Object obj) {
        try {
            return objectMapper.writeValueAsString(obj);
        } catch (Exception e) {
            return "[]";
        }
    }
}
