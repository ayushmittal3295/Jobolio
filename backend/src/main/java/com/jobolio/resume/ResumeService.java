package com.jobolio.resume;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jobolio.ai.AiAnalysisService;
import com.jobolio.common.AppProperties;
import com.jobolio.common.BadRequestException;
import com.jobolio.common.ResourceNotFoundException;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.springframework.core.io.Resource;
import org.springframework.core.io.UrlResource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;
import java.util.UUID;

@Service
public class ResumeService {
    private static final long MAX_FILE_SIZE = 10L * 1024 * 1024;

    private final ResumeRepository resumeRepository;
    private final AiAnalysisService aiAnalysisService;
    private final ObjectMapper objectMapper;
    private final Path storageRoot;

    public ResumeService(
        ResumeRepository resumeRepository,
        AiAnalysisService aiAnalysisService,
        ObjectMapper objectMapper,
        AppProperties properties
    ) {
        this.resumeRepository = resumeRepository;
        this.aiAnalysisService = aiAnalysisService;
        this.objectMapper = objectMapper;
        this.storageRoot = Paths.get(properties.storageDir()).toAbsolutePath().normalize();
    }

    @Transactional(readOnly = true)
    public List<ResumeDtos.ResumeDto> listResumes(Long userId) {
        return resumeRepository.findByUserIdOrderByPrimaryResumeDescUpdatedAtDesc(userId)
            .stream()
            .map(this::toDto)
            .toList();
    }

    @Transactional(readOnly = true)
    public ResumeDtos.ResumeDetailDto getResumeDetail(Long userId, Long resumeId) {
        Resume resume = getOwnedResume(userId, resumeId);
        return new ResumeDtos.ResumeDetailDto(
            resume.getId(),
            resume.getVersionName(),
            resume.getCategory(),
            resume.getOriginalFilename(),
            resume.getContentType(),
            resume.getFileSizeBytes(),
            readSkills(resume.getExtractedSkillsJson()),
            resume.getExtractedText(),
            resume.getAiSummary(),
            resume.isPrimaryResume(),
            resume.isDemo(),
            resume.getCreatedAt(),
            resume.getUpdatedAt()
        );
    }

    @Transactional
    public ResumeDtos.ResumeDto uploadResume(
        Long userId,
        MultipartFile file,
        String versionName,
        String category,
        boolean primaryResume
    ) {
        if (file == null || file.isEmpty()) {
            throw new BadRequestException("Resume PDF file is required");
        }
        if (file.getSize() > MAX_FILE_SIZE) {
            throw new BadRequestException("Resume file exceeds 10MB limit");
        }
        String originalFilename = sanitizeFilename(file.getOriginalFilename());
        String contentType = file.getContentType() != null ? file.getContentType() : "application/pdf";
        if (!originalFilename.toLowerCase().endsWith(".pdf") && !"application/pdf".equalsIgnoreCase(contentType)) {
            throw new BadRequestException("Only PDF resume files are supported");
        }

        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (IOException e) {
            throw new BadRequestException("Unable to read uploaded resume file");
        }

        if (!isPdfHeader(bytes)) {
            throw new BadRequestException("Invalid PDF file header");
        }

        String extractedText = extractPdfText(bytes);
        AiAnalysisService.ResumeAnalysisResult analysis = aiAnalysisService.analyzeResume(extractedText, versionName);

        String storedFilename = userId + "_" + UUID.randomUUID() + ".pdf";
        try {
            Files.createDirectories(storageRoot);
            Path target = storageRoot.resolve(storedFilename).normalize();
            if (!target.startsWith(storageRoot)) {
                throw new BadRequestException("Invalid storage path");
            }
            Files.write(target, bytes);
        } catch (IOException e) {
            throw new IllegalStateException("Failed to persist resume file", e);
        }

        if (primaryResume) {
            clearPrimaryFlag(userId);
        }

        Resume resume = new Resume();
        resume.setUserId(userId);
        resume.setVersionName(versionName != null && !versionName.isBlank() ? versionName.trim() : originalFilename);
        resume.setCategory(category != null && !category.isBlank() ? category.trim() : "General");
        resume.setOriginalFilename(originalFilename);
        resume.setStoredFilename(storedFilename);
        resume.setContentType("application/pdf");
        resume.setFileSizeBytes(file.getSize());
        resume.setExtractedText(extractedText);
        resume.setExtractedSkillsJson(writeSkills(analysis.skills()));
        resume.setAiSummary(analysis.summary());
        resume.setPrimaryResume(primaryResume || resumeRepository.findByUserIdOrderByPrimaryResumeDescUpdatedAtDesc(userId).isEmpty());
        resume = resumeRepository.save(resume);

        return toDto(resume);
    }

    @Transactional
    public ResumeDtos.ResumeDto updateResume(Long userId, Long resumeId, ResumeDtos.UpdateResumeRequest req) {
        Resume resume = getOwnedResume(userId, resumeId);
        if (req.primaryResume()) {
            clearPrimaryFlag(userId);
        }
        resume.setVersionName(req.versionName().trim());
        resume.setCategory(req.category().trim());
        resume.setPrimaryResume(req.primaryResume());
        return toDto(resumeRepository.save(resume));
    }

    @Transactional
    public ResumeDtos.ResumeAnalysisDto analyzeResume(Long userId, Long resumeId) {
        Resume resume = getOwnedResume(userId, resumeId);
        AiAnalysisService.ResumeAnalysisResult result = aiAnalysisService.analyzeResume(
            resume.getExtractedText(),
            resume.getVersionName()
        );
        resume.setExtractedSkillsJson(writeSkills(result.skills()));
        resume.setAiSummary(result.summary());
        resumeRepository.save(resume);

        return new ResumeDtos.ResumeAnalysisDto(
            resume.getId(),
            resume.getVersionName(),
            result.skills(),
            result.wordCount(),
            result.quantifiedBulletCount(),
            result.strengths(),
            result.improvementSuggestions(),
            result.summary(),
            result.providerUsed()
        );
    }

    @Transactional(readOnly = true)
    public Resource downloadResume(Long userId, Long resumeId) {
        Resume resume = getOwnedResume(userId, resumeId);
        try {
            Path path = storageRoot.resolve(resume.getStoredFilename()).normalize();
            if (!path.startsWith(storageRoot) || !Files.exists(path)) {
                throw new ResourceNotFoundException("Stored PDF file not found on disk (demo resumes use extracted text preview)");
            }
            return new UrlResource(path.toUri());
        } catch (ResourceNotFoundException e) {
            throw e;
        } catch (Exception e) {
            throw new ResourceNotFoundException("Unable to load resume file");
        }
    }

    @Transactional
    public void deleteResume(Long userId, Long resumeId) {
        Resume resume = getOwnedResume(userId, resumeId);
        try {
            Path path = storageRoot.resolve(resume.getStoredFilename()).normalize();
            if (path.startsWith(storageRoot)) {
                Files.deleteIfExists(path);
            }
        } catch (IOException ignored) {}
        resumeRepository.delete(resume);
    }

    public Resume getOwnedResume(Long userId, Long resumeId) {
        return resumeRepository.findByIdAndUserId(resumeId, userId)
            .orElseThrow(() -> new ResourceNotFoundException("Resume not found"));
    }

    private void clearPrimaryFlag(Long userId) {
        List<Resume> existing = resumeRepository.findByUserIdOrderByPrimaryResumeDescUpdatedAtDesc(userId);
        for (Resume r : existing) {
            if (r.isPrimaryResume()) {
                r.setPrimaryResume(false);
                resumeRepository.save(r);
            }
        }
    }

    private String extractPdfText(byte[] bytes) {
        try (PDDocument doc = Loader.loadPDF(bytes)) {
            PDFTextStripper stripper = new PDFTextStripper();
            String text = stripper.getText(doc);
            return text != null ? text.trim() : "";
        } catch (Exception e) {
            throw new BadRequestException("Could not parse PDF content: " + e.getMessage());
        }
    }

    private boolean isPdfHeader(byte[] bytes) {
        return bytes.length >= 4
            && bytes[0] == '%'
            && bytes[1] == 'P'
            && bytes[2] == 'D'
            && bytes[3] == 'F';
    }

    private String sanitizeFilename(String name) {
        if (name == null || name.isBlank()) return "resume.pdf";
        return Paths.get(name).getFileName().toString().replaceAll("[^a-zA-Z0-9._-]", "_");
    }

    private ResumeDtos.ResumeDto toDto(Resume r) {
        String text = r.getExtractedText() != null ? r.getExtractedText() : "";
        String preview = text.length() <= 320 ? text : text.substring(0, 320) + "...";
        return new ResumeDtos.ResumeDto(
            r.getId(),
            r.getVersionName(),
            r.getCategory(),
            r.getOriginalFilename(),
            r.getContentType(),
            r.getFileSizeBytes(),
            readSkills(r.getExtractedSkillsJson()),
            preview,
            r.getAiSummary(),
            r.isPrimaryResume(),
            r.isDemo(),
            r.getCreatedAt(),
            r.getUpdatedAt()
        );
    }

    private List<String> readSkills(String json) {
        if (json == null || json.isBlank()) return List.of();
        try {
            return objectMapper.readValue(json, new TypeReference<>() {});
        } catch (Exception e) {
            return List.of();
        }
    }

    private String writeSkills(List<String> skills) {
        try {
            return objectMapper.writeValueAsString(skills);
        } catch (Exception e) {
            return "[]";
        }
    }
}
