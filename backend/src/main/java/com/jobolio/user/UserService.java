package com.jobolio.user;

import com.jobolio.common.BadRequestException;
import com.jobolio.common.ResourceNotFoundException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class UserService {
    private final UserRepository userRepository;
    private final UserProfileRepository profileRepository;
    private final UserPreferenceRepository preferenceRepository;
    private final PasswordEncoder passwordEncoder;

    public UserService(
        UserRepository userRepository,
        UserProfileRepository profileRepository,
        UserPreferenceRepository preferenceRepository,
        PasswordEncoder passwordEncoder
    ) {
        this.userRepository = userRepository;
        this.profileRepository = profileRepository;
        this.preferenceRepository = preferenceRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @Transactional(readOnly = true)
    public UserDtos.UserDto getUserProfile(Long userId) {
        User user = userRepository.findById(userId)
            .orElseThrow(() -> new ResourceNotFoundException("User not found"));
        UserProfile profile = profileRepository.findById(userId).orElseGet(() -> {
            UserProfile p = new UserProfile();
            p.setUserId(userId);
            return p;
        });
        UserPreference pref = preferenceRepository.findById(userId).orElseGet(() -> {
            UserPreference pr = new UserPreference();
            pr.setUserId(userId);
            return pr;
        });
        return toUserDto(user, profile, pref);
    }

    @Transactional
    public UserDtos.UserDto updateProfile(Long userId, UserDtos.UpdateProfileRequest req) {
        User user = userRepository.findById(userId)
            .orElseThrow(() -> new ResourceNotFoundException("User not found"));
        user.setFullName(req.fullName().trim());
        userRepository.save(user);

        UserProfile profile = profileRepository.findById(userId).orElseGet(() -> {
            UserProfile p = new UserProfile();
            p.setUserId(userId);
            return p;
        });
        profile.setHeadline(req.headline());
        profile.setPhone(req.phone());
        profile.setLocation(req.location());
        profile.setCurrentTitle(req.currentTitle());
        profile.setTargetRoles(req.targetRoles());
        profile.setExperienceYears(req.experienceYears());
        profile.setLinkedinUrl(req.linkedinUrl());
        profile.setPortfolioUrl(req.portfolioUrl());
        profile.setGithubUrl(req.githubUrl());
        profile.setSummary(req.summary());
        profileRepository.save(profile);

        UserPreference pref = preferenceRepository.findById(userId).orElseGet(() -> {
            UserPreference pr = new UserPreference();
            pr.setUserId(userId);
            return pr;
        });
        return toUserDto(user, profile, pref);
    }

    @Transactional
    public UserDtos.PreferencesDto updatePreferences(Long userId, UserDtos.UpdatePreferencesRequest req) {
        UserPreference pref = preferenceRepository.findById(userId).orElseGet(() -> {
            UserPreference pr = new UserPreference();
            pr.setUserId(userId);
            return pr;
        });
        pref.setTheme(req.theme());
        pref.setAutoApplyEmailStatus(req.autoApplyEmailStatus());
        pref.setEmailNotifications(req.emailNotifications());
        pref.setInterviewReminders(req.interviewReminders());
        pref.setAssessmentReminders(req.assessmentReminders());
        pref.setFollowupReminders(req.followupReminders());
        pref.setDailyDigest(req.dailyDigest());
        pref.setAiProvider(req.aiProvider());
        pref.setTimezone(req.timezone());
        preferenceRepository.save(pref);
        return toPrefDto(pref);
    }

    @Transactional
    public void changePassword(Long userId, UserDtos.ChangePasswordRequest req) {
        User user = userRepository.findById(userId)
            .orElseThrow(() -> new ResourceNotFoundException("User not found"));
        if (user.isDemoUser()) {
            throw new BadRequestException("Demo account password cannot be changed");
        }
        if (!passwordEncoder.matches(req.currentPassword(), user.getPasswordHash())) {
            throw new BadRequestException("Current password is incorrect");
        }
        user.setPasswordHash(passwordEncoder.encode(req.newPassword()));
        userRepository.save(user);
    }

    @Transactional
    public void deleteAccount(Long userId) {
        User user = userRepository.findById(userId)
            .orElseThrow(() -> new ResourceNotFoundException("User not found"));
        if (user.isDemoUser()) {
            throw new BadRequestException("Demo account cannot be deleted");
        }
        userRepository.delete(user);
    }

    public UserDtos.UserDto toUserDto(User user, UserProfile profile, UserPreference pref) {
        return new UserDtos.UserDto(
            user.getId(),
            user.getEmail(),
            user.getFullName(),
            user.getRole(),
            user.isDemoUser(),
            new UserDtos.ProfileDto(
                profile.getHeadline(),
                profile.getPhone(),
                profile.getLocation(),
                profile.getCurrentTitle(),
                profile.getTargetRoles(),
                profile.getExperienceYears(),
                profile.getLinkedinUrl(),
                profile.getPortfolioUrl(),
                profile.getGithubUrl(),
                profile.getSummary(),
                profile.getAvatarUrl()
            ),
            toPrefDto(pref)
        );
    }

    private UserDtos.PreferencesDto toPrefDto(UserPreference pref) {
        return new UserDtos.PreferencesDto(
            pref.getTheme(),
            pref.isAutoApplyEmailStatus(),
            pref.isEmailNotifications(),
            pref.isInterviewReminders(),
            pref.isAssessmentReminders(),
            pref.isFollowupReminders(),
            pref.isDailyDigest(),
            pref.getAiProvider(),
            pref.getTimezone()
        );
    }
}
