package com.jobolio.auth;

import com.jobolio.common.AppProperties;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {
    private final AuthService authService;
    private final SocialAuthService socialAuthService;
    private final AppProperties appProperties;

    public AuthController(AuthService authService, SocialAuthService socialAuthService, AppProperties appProperties) {
        this.authService = authService;
        this.socialAuthService = socialAuthService;
        this.appProperties = appProperties;
    }

    @GetMapping("/providers")
    public Map<String, Object> providers() {
        return Map.of(
            "googleEnabled", socialAuthService.isGoogleConfigured(),
            "facebookEnabled", socialAuthService.isFacebookConfigured()
        );
    }

    @GetMapping("/google/url")
    public Map<String, String> googleAuthUrl(HttpServletRequest request) {
        return Map.of("authorizationUrl", socialAuthService.buildAuthorizationUrl(SocialAuthService.Provider.GOOGLE, request));
    }

    @GetMapping("/google/callback")
    public void googleCallback(
        @RequestParam(required = false) String code,
        @RequestParam(required = false) String state,
        @RequestParam(required = false) String error,
        HttpServletRequest request,
        HttpServletResponse response
    ) throws IOException {
        handleSocialCallback(SocialAuthService.Provider.GOOGLE, code, state, error, request, response);
    }

    @PostMapping("/google/exchange")
    public AuthDtos.AuthResponse googleExchange(@Valid @RequestBody AuthDtos.GoogleExchangeRequest req) {
        return socialAuthService.exchangeOneTimeCode(req.code());
    }

    @GetMapping("/facebook/url")
    public Map<String, String> facebookAuthUrl(HttpServletRequest request) {
        return Map.of("authorizationUrl", socialAuthService.buildAuthorizationUrl(SocialAuthService.Provider.FACEBOOK, request));
    }

    @GetMapping("/facebook/callback")
    public void facebookCallback(
        @RequestParam(required = false) String code,
        @RequestParam(required = false) String state,
        @RequestParam(required = false) String error,
        HttpServletRequest request,
        HttpServletResponse response
    ) throws IOException {
        handleSocialCallback(SocialAuthService.Provider.FACEBOOK, code, state, error, request, response);
    }

    @PostMapping("/facebook/exchange")
    public AuthDtos.AuthResponse facebookExchange(@Valid @RequestBody AuthDtos.GoogleExchangeRequest req) {
        return socialAuthService.exchangeOneTimeCode(req.code());
    }

    private void handleSocialCallback(
        SocialAuthService.Provider provider,
        String code,
        String state,
        String error,
        HttpServletRequest request,
        HttpServletResponse response
    ) throws IOException {
        String frontendBase = appProperties.frontendUrl().split(",")[0].trim();
        if (error != null || code == null || state == null) {
            String msg = URLEncoder.encode(error != null ? error : "Sign-in was cancelled", StandardCharsets.UTF_8);
            response.sendRedirect(frontendBase + "/login?google_error=" + msg);
            return;
        }
        try {
            String oneTimeCode = socialAuthService.handleCallback(provider, code, state, request);
            response.sendRedirect(frontendBase + "/login?google_code=" + URLEncoder.encode(oneTimeCode, StandardCharsets.UTF_8));
        } catch (Exception ex) {
            String msg = URLEncoder.encode(ex.getMessage() != null ? ex.getMessage() : "Social sign-in failed", StandardCharsets.UTF_8);
            response.sendRedirect(frontendBase + "/login?google_error=" + msg);
        }
    }

    @PostMapping("/register")
    public ResponseEntity<AuthDtos.AuthResponse> register(@Valid @RequestBody AuthDtos.RegisterRequest req) {
        return ResponseEntity.status(HttpStatus.CREATED).body(authService.register(req));
    }

    @PostMapping("/login")
    public AuthDtos.AuthResponse login(@Valid @RequestBody AuthDtos.LoginRequest req) {
        return authService.login(req);
    }

    @PostMapping("/refresh")
    public AuthDtos.AuthResponse refresh(@Valid @RequestBody AuthDtos.RefreshTokenRequest req) {
        return authService.refresh(req);
    }

    @PostMapping("/demo")
    public AuthDtos.AuthResponse demo() {
        return authService.loginDemo();
    }

    @PostMapping("/logout")
    public ResponseEntity<Map<String, String>> logout() {
        return ResponseEntity.ok(Map.of("message", "Logged out successfully"));
    }

    @PostMapping("/forgot-password")
    public AuthDtos.ForgotPasswordResponse forgotPassword(@Valid @RequestBody AuthDtos.ForgotPasswordRequest req) {
        return authService.forgotPassword(req);
    }

    @PostMapping("/reset-password")
    public ResponseEntity<Map<String, String>> resetPassword(@Valid @RequestBody AuthDtos.ResetPasswordRequest req) {
        authService.resetPassword(req);
        return ResponseEntity.ok(Map.of("message", "Password has been reset successfully"));
    }
}
