package com.jobolio.auth;

import com.jobolio.common.BadRequestException;
import com.jobolio.common.ConflictException;
import com.jobolio.security.JwtService;
import com.jobolio.security.UserPrincipal;
import com.jobolio.user.*;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.HexFormat;

@Service
public class AuthService {
    private final UserRepository userRepository;
    private final UserProfileRepository profileRepository;
    private final UserPreferenceRepository preferenceRepository;
    private final PasswordResetTokenRepository resetTokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final UserService userService;
    private final DemoAccountProvider demoAccountProvider;
    private final SecureRandom secureRandom = new SecureRandom();

    public AuthService(
        UserRepository userRepository,
        UserProfileRepository profileRepository,
        UserPreferenceRepository preferenceRepository,
        PasswordResetTokenRepository resetTokenRepository,
        PasswordEncoder passwordEncoder,
        JwtService jwtService,
        UserService userService,
        DemoAccountProvider demoAccountProvider
    ) {
        this.userRepository = userRepository;
        this.profileRepository = profileRepository;
        this.preferenceRepository = preferenceRepository;
        this.resetTokenRepository = resetTokenRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.userService = userService;
        this.demoAccountProvider = demoAccountProvider;
    }

    @Transactional
    public AuthDtos.AuthResponse register(AuthDtos.RegisterRequest req) {
        String email = req.email().trim().toLowerCase();
        if (userRepository.existsByEmailIgnoreCase(email)) {
            throw new ConflictException("An account with this email already exists");
        }

        User user = new User();
        user.setEmail(email);
        user.setFullName(req.fullName().trim());
        user.setPasswordHash(passwordEncoder.encode(req.password()));
        user.setRole("USER");
        user.setDemoUser(false);
        user = userRepository.save(user);

        UserProfile profile = new UserProfile();
        profile.setUserId(user.getId());
        profileRepository.save(profile);

        UserPreference preference = new UserPreference();
        preference.setUserId(user.getId());
        preferenceRepository.save(preference);

        return issueTokens(user);
    }

    @Transactional(readOnly = true)
    public AuthDtos.AuthResponse login(AuthDtos.LoginRequest req) {
        User user = userRepository.findByEmailIgnoreCase(req.email().trim())
            .orElseThrow(() -> new BadCredentialsException("Invalid credentials"));
        if (!passwordEncoder.matches(req.password(), user.getPasswordHash())) {
            throw new BadCredentialsException("Invalid credentials");
        }
        return issueTokens(user);
    }

    @Transactional(readOnly = true)
    public AuthDtos.AuthResponse refresh(AuthDtos.RefreshTokenRequest req) {
        if (!jwtService.isValidRefreshToken(req.refreshToken())) {
            throw new BadRequestException("Invalid or expired refresh token");
        }
        Long userId = jwtService.extractUserId(req.refreshToken());
        User user = userRepository.findById(userId)
            .orElseThrow(() -> new BadRequestException("User account no longer exists"));
        return issueTokens(user);
    }

    @Transactional
    public AuthDtos.AuthResponse loginDemo() {
        User demoUser = demoAccountProvider.ensureDemoUserSeeded();
        return issueTokens(demoUser);
    }

    @Transactional
    public AuthDtos.ForgotPasswordResponse forgotPassword(AuthDtos.ForgotPasswordRequest req) {
        String email = req.email().trim().toLowerCase();
        var userOpt = userRepository.findByEmailIgnoreCase(email);
        String devToken = null;
        if (userOpt.isPresent() && !userOpt.get().isDemoUser()) {
            byte[] bytes = new byte[32];
            secureRandom.nextBytes(bytes);
            String rawToken = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
            PasswordResetToken prt = new PasswordResetToken();
            prt.setUserId(userOpt.get().getId());
            prt.setTokenHash(sha256(rawToken));
            prt.setExpiresAt(Instant.now().plus(30, ChronoUnit.MINUTES));
            resetTokenRepository.save(prt);
            devToken = rawToken;
        }
        return new AuthDtos.ForgotPasswordResponse(
            "If an account exists for that email, password reset instructions have been generated.",
            devToken
        );
    }

    @Transactional
    public void resetPassword(AuthDtos.ResetPasswordRequest req) {
        String hash = sha256(req.token().trim());
        PasswordResetToken prt = resetTokenRepository.findByTokenHash(hash)
            .orElseThrow(() -> new BadRequestException("Invalid or expired reset token"));
        if (prt.getUsedAt() != null || prt.getExpiresAt().isBefore(Instant.now())) {
            throw new BadRequestException("Reset token has expired or already been used");
        }
        User user = userRepository.findById(prt.getUserId())
            .orElseThrow(() -> new BadRequestException("Account not found"));
        user.setPasswordHash(passwordEncoder.encode(req.newPassword()));
        userRepository.save(user);
        prt.setUsedAt(Instant.now());
        resetTokenRepository.save(prt);
    }

    private AuthDtos.AuthResponse issueTokens(User user) {
        UserPrincipal principal = new UserPrincipal(
            user.getId(),
            user.getEmail(),
            user.getPasswordHash(),
            user.getRole(),
            user.isDemoUser()
        );
        String accessToken = jwtService.generateAccessToken(principal);
        String refreshToken = jwtService.generateRefreshToken(principal);
        UserDtos.UserDto userDto = userService.getUserProfile(user.getId());
        return new AuthDtos.AuthResponse(accessToken, refreshToken, "Bearer", userDto);
    }

    private String sha256(String value) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                .digest(value.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (Exception e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }
}
