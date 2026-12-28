package com.jobolio.auth;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jobolio.common.AppProperties;
import com.jobolio.common.BadRequestException;
import com.jobolio.user.*;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;
import org.springframework.web.util.UriComponentsBuilder;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class GoogleAuthService {
    private static final Logger log = LoggerFactory.getLogger(GoogleAuthService.class);

    private record PendingExchange(Long userId, Instant expiresAt) {}

    private final AppProperties properties;
    private final ObjectMapper objectMapper;
    private final UserRepository userRepository;
    private final UserProfileRepository profileRepository;
    private final UserPreferenceRepository preferenceRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuthService authService;
    private final String configuredRedirectUri;
    private final RestClient restClient = RestClient.create();
    private final SecureRandom secureRandom = new SecureRandom();
    private final Map<String, PendingExchange> pendingExchanges = new ConcurrentHashMap<>();

    public GoogleAuthService(
        AppProperties properties,
        ObjectMapper objectMapper,
        UserRepository userRepository,
        UserProfileRepository profileRepository,
        UserPreferenceRepository preferenceRepository,
        PasswordEncoder passwordEncoder,
        AuthService authService,
        @Value("${GOOGLE_AUTH_REDIRECT_URI:}") String configuredRedirectUri
    ) {
        this.properties = properties;
        this.objectMapper = objectMapper;
        this.userRepository = userRepository;
        this.profileRepository = profileRepository;
        this.preferenceRepository = preferenceRepository;
        this.passwordEncoder = passwordEncoder;
        this.authService = authService;
        this.configuredRedirectUri = configuredRedirectUri;
    }

    public boolean isGoogleConfigured() {
        return properties.gmail().clientId() != null && !properties.gmail().clientId().isBlank()
            && properties.gmail().clientSecret() != null && !properties.gmail().clientSecret().isBlank();
    }

    public String resolveRedirectUri(HttpServletRequest request) {
        if (configuredRedirectUri != null && !configuredRedirectUri.isBlank()) {
            return configuredRedirectUri.trim();
        }
        return ServletUriComponentsBuilder.fromContextPath(request)
            .path("/api/v1/auth/google/callback")
            .build()
            .toUriString();
    }

    public String buildAuthorizationUrl(HttpServletRequest request) {
        if (!isGoogleConfigured()) {
            throw new BadRequestException("Google Sign-In is not configured on the server (missing GOOGLE_CLIENT_ID/GOOGLE_CLIENT_SECRET).");
        }
        String state = signState();
        return UriComponentsBuilder.fromUriString("https://accounts.google.com/o/oauth2/v2/auth")
            .queryParam("client_id", properties.gmail().clientId().trim())
            .queryParam("redirect_uri", resolveRedirectUri(request))
            .queryParam("response_type", "code")
            .queryParam("scope", "openid email profile")
            .queryParam("prompt", "select_account")
            .queryParam("state", state)
            .build()
            .toUriString();
    }

    @Transactional
    public String handleCallback(String code, String state, HttpServletRequest request) {
        verifyState(state);
        if (!isGoogleConfigured()) {
            throw new BadRequestException("Google Sign-In is not configured on the server.");
        }

        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("code", code);
        form.add("client_id", properties.gmail().clientId().trim());
        form.add("client_secret", properties.gmail().clientSecret().trim());
        form.add("redirect_uri", resolveRedirectUri(request));
        form.add("grant_type", "authorization_code");

        String accessToken;
        try {
            String tokenRaw = restClient.post()
                .uri("https://oauth2.googleapis.com/token")
                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .body(form)
                .retrieve()
                .body(String.class);
            JsonNode tokenNode = objectMapper.readTree(tokenRaw);
            accessToken = tokenNode.path("access_token").asText(null);
            if (accessToken == null || accessToken.isBlank()) {
                throw new BadRequestException("Google did not return an access token.");
            }
        } catch (BadRequestException e) {
            throw e;
        } catch (Exception e) {
            log.warn("Google Sign-In token exchange failed: {}", e.getMessage());
            throw new BadRequestException("Google Sign-In verification failed.");
        }

        String email;
        String fullName;
        String picture;
        try {
            String userInfoRaw = restClient.get()
                .uri("https://www.googleapis.com/oauth2/v2/userinfo")
                .header("Authorization", "Bearer " + accessToken)
                .retrieve()
                .body(String.class);
            JsonNode info = objectMapper.readTree(userInfoRaw);
            email = info.path("email").asText("").trim().toLowerCase();
            boolean verified = info.path("verified_email").asBoolean(false);
            fullName = info.path("name").asText("").trim();
            picture = info.path("picture").asText(null);
            if (email.isBlank() || !verified) {
                throw new BadRequestException("Google account does not have a verified email address.");
            }
        } catch (BadRequestException e) {
            throw e;
        } catch (Exception e) {
            log.warn("Google userinfo fetch failed: {}", e.getMessage());
            throw new BadRequestException("Could not read Google account profile.");
        }

        User user = findOrCreateGoogleUser(email, fullName, picture);
        pruneExpiredExchanges();

        byte[] rawBytes = new byte[32];
        secureRandom.nextBytes(rawBytes);
        String oneTimeCode = Base64.getUrlEncoder().withoutPadding().encodeToString(rawBytes);
        pendingExchanges.put(oneTimeCode, new PendingExchange(user.getId(), Instant.now().plusSeconds(90)));
        return oneTimeCode;
    }

    @Transactional(readOnly = true)
    public AuthDtos.AuthResponse exchangeOneTimeCode(String oneTimeCode) {
        pruneExpiredExchanges();
        PendingExchange pending = pendingExchanges.remove(oneTimeCode.trim());
        if (pending == null || pending.expiresAt().isBefore(Instant.now())) {
            throw new BadRequestException("Google Sign-In session expired. Please try signing in again.");
        }
        User user = userRepository.findById(pending.userId())
            .orElseThrow(() -> new BadRequestException("User account no longer exists"));
        return authService.issueTokens(user);
    }

    private User findOrCreateGoogleUser(String email, String fullName, String picture) {
        return userRepository.findByEmailIgnoreCase(email).map(existing -> {
            boolean dirty = false;
            if (!existing.isEmailVerified()) {
                existing.setEmailVerified(true);
                dirty = true;
            }
            if ((existing.getFullName() == null || existing.getFullName().isBlank()) && !fullName.isBlank()) {
                existing.setFullName(fullName);
                dirty = true;
            }
            if (dirty) {
                userRepository.save(existing);
            }
            if (picture != null && !picture.isBlank()) {
                profileRepository.findById(existing.getId()).ifPresent(profile -> {
                    if (profile.getAvatarUrl() == null || profile.getAvatarUrl().isBlank()) {
                        profile.setAvatarUrl(picture);
                        profileRepository.save(profile);
                    }
                });
            }
            return existing;
        }).orElseGet(() -> {
            byte[] randomPass = new byte[32];
            secureRandom.nextBytes(randomPass);
            String placeholderSecret = Base64.getUrlEncoder().withoutPadding().encodeToString(randomPass);

            User user = new User();
            user.setEmail(email);
            user.setFullName(!fullName.isBlank() ? fullName : email.split("@")[0]);
            user.setPasswordHash(passwordEncoder.encode(placeholderSecret));
            user.setRole("USER");
            user.setDemoUser(false);
            user.setEmailVerified(true);
            user = userRepository.save(user);

            UserProfile profile = new UserProfile();
            profile.setUserId(user.getId());
            if (picture != null && !picture.isBlank()) {
                profile.setAvatarUrl(picture);
            }
            profileRepository.save(profile);

            UserPreference preference = new UserPreference();
            preference.setUserId(user.getId());
            preferenceRepository.save(preference);
            return user;
        });
    }

    private void pruneExpiredExchanges() {
        Instant now = Instant.now();
        pendingExchanges.entrySet().removeIf(e -> e.getValue().expiresAt().isBefore(now));
    }

    private String signState() {
        byte[] nonceBytes = new byte[16];
        secureRandom.nextBytes(nonceBytes);
        String payload = Base64.getUrlEncoder().withoutPadding().encodeToString(nonceBytes) + ":" + Instant.now().getEpochSecond();
        return payload + "." + hmac(payload);
    }

    private void verifyState(String state) {
        if (state == null || !state.contains(".")) {
            throw new BadRequestException("Invalid Google Sign-In state.");
        }
        int dot = state.lastIndexOf('.');
        String payload = state.substring(0, dot);
        String sig = state.substring(dot + 1);
        if (!MessageDigest.isEqual(hmac(payload).getBytes(StandardCharsets.UTF_8), sig.getBytes(StandardCharsets.UTF_8))) {
            throw new BadRequestException("Google Sign-In state verification failed.");
        }
        int colon = payload.lastIndexOf(':');
        if (colon < 0) {
            throw new BadRequestException("Malformed Google Sign-In state.");
        }
        long issued = Long.parseLong(payload.substring(colon + 1));
        if (Instant.now().getEpochSecond() - issued > 600) {
            throw new BadRequestException("Google Sign-In session timed out. Please try again.");
        }
    }

    private String hmac(String data) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(properties.jwt().secret().getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return Base64.getUrlEncoder().withoutPadding().encodeToString(mac.doFinal(data.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException("Failed to sign OAuth state", e);
        }
    }
}
