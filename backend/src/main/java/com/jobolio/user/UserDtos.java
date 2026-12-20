package com.jobolio.user;

import jakarta.validation.constraints.*;

public class UserDtos {
    public record UserDto(
        Long id,
        String email,
        String fullName,
        String role,
        boolean demoUser,
        ProfileDto profile,
        PreferencesDto preferences
    ) {}

    public record ProfileDto(
        String headline,
        String phone,
        String location,
        String currentTitle,
        String targetRoles,
        Integer experienceYears,
        String linkedinUrl,
        String portfolioUrl,
        String githubUrl,
        String summary,
        String avatarUrl
    ) {}

    public record PreferencesDto(
        String theme,
        boolean autoApplyEmailStatus,
        boolean emailNotifications,
        boolean interviewReminders,
        boolean assessmentReminders,
        boolean followupReminders,
        boolean dailyDigest,
        String aiProvider,
        String timezone
    ) {}

    public record UpdateProfileRequest(
        @NotBlank @Size(max = 150) String fullName,
        @Size(max = 200) String headline,
        @Size(max = 40) String phone,
        @Size(max = 150) String location,
        @Size(max = 150) String currentTitle,
        @Size(max = 500) String targetRoles,
        @Min(0) @Max(60) Integer experienceYears,
        @Size(max = 500) String linkedinUrl,
        @Size(max = 500) String portfolioUrl,
        @Size(max = 500) String githubUrl,
        @Size(max = 3000) String summary
    ) {}

    public record UpdatePreferencesRequest(
        @NotBlank @Pattern(regexp = "light|dark|system") String theme,
        boolean autoApplyEmailStatus,
        boolean emailNotifications,
        boolean interviewReminders,
        boolean assessmentReminders,
        boolean followupReminders,
        boolean dailyDigest,
        @NotBlank @Size(max = 40) String aiProvider,
        @NotBlank @Size(max = 64) String timezone
    ) {}

    public record ChangePasswordRequest(
        @NotBlank String currentPassword,
        @NotBlank @Size(min = 8, max = 100) String newPassword
    ) {}
}
