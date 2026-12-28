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
    private final GoogleAuthService googleAuthService;
    private final AppProperties appProperties;

    public AuthController(AuthService authService, GoogleAuthService googleAuthService, AppProperties appProperties) {
        this.authService = authService;
        this.googleAuthService = googleAuthService;
        this.appProperties = appProperties;
    }

    @GetMapping("/providers")
    public Map<String, Object> providers() {
        return Map.of("googleEnabled", googleAuthService.isGoogleConfigured());
    }

    @GetMapping("/google/url")
    public Map<String, String> googleAuthUrl(HttpServletRequest request) {
        return Map.of("authorizationUrl", googleAuthService.buildAuthorizationUrl(request));
    }

    @GetMapping("/google/callback")
    public void googleCallback(
        @RequestParam(required = false) String code,
        @RequestParam(required = false) String state,
        @RequestParam(required = false) String error,
        HttpServletRequest request,
        HttpServletResponse response
    ) throws IOException {
        String frontendBase = appProperties.frontendUrl().split(",")[0].trim();
        if (error != null || code == null || state == null) {
            String msg = URLEncoder.encode(error != null ? error : "Google sign-in was cancelled", StandardCharsets.UTF_8);
            response.sendRedirect(frontendBase + "/login?google_error=" + msg);
            return;
        }
        try {
            String oneTimeCode = googleAuthService.handleCallback(code, state, request);
            response.sendRedirect(frontendBase + "/login?google_code=" + URLEncoder.encode(oneTimeCode, StandardCharsets.UTF_8));
        } catch (Exception ex) {
            String msg = URLEncoder.encode(ex.getMessage() != null ? ex.getMessage() : "Google sign-in failed", StandardCharsets.UTF_8);
            response.sendRedirect(frontendBase + "/login?google_error=" + msg);
        }
    }

    @PostMapping("/google/exchange")
    public AuthDtos.AuthResponse googleExchange(@Valid @RequestBody AuthDtos.GoogleExchangeRequest req) {
        return googleAuthService.exchangeOneTimeCode(req.code());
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
