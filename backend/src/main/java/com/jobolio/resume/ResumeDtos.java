package com.jobolio.resume;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;

public class ResumeDtos {
    public record ResumeDto(
        Long id,
        String versionName,
        String category,
        String originalFilename,
        String contentType,
        long fileSizeBytes,
        List<String> extractedSkills,
        String extractedTextPreview,
        String aiSummary,
        boolean primaryResume,
        boolean demo,
        Instant createdAt,
        Instant updatedAt
    ) {}

    public record ResumeDetailDto(
        Long id,
        String versionName,
        String category,
        String originalFilename,
        String contentType,
        long fileSizeBytes,
        List<String> extractedSkills,
        String extractedText,
        String aiSummary,
        boolean primaryResume,
        boolean demo,
        Instant createdAt,
        Instant updatedAt
    ) {}

    public record ResumeAnalysisDto(
        Long resumeId,
        String versionName,
        List<String> skills,
        int wordCount,
        int quantifiedBulletCount,
        List<String> strengths,
        List<String> improvementSuggestions,
        String summary,
        String providerUsed
    ) {}

    public record UpdateResumeRequest(
        @NotBlank @Size(max = 150) String versionName,
        @NotBlank @Size(max = 100) String category,
        boolean primaryResume
    ) {}
}
