package com.jobolio.gmail;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jobolio.common.AppProperties;
import com.jobolio.common.BadRequestException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;
import org.springframework.web.util.UriComponentsBuilder;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.*;

@Service
public class GmailConnector {
    private static final Logger log = LoggerFactory.getLogger(GmailConnector.class);
    private static final String GMAIL_API_BASE = "https://gmail.googleapis.com/gmail/v1/users/me";

    public record OAuthTokens(String accessToken, String refreshToken, Instant expiresAt, String scopes) {}

    public record RawGmailMessage(
        String messageId,
        String threadId,
        String senderEmail,
        String senderName,
        String subject,
        String snippet,
        String bodyText,
        Instant receivedAt
    ) {}

    public record SyncFetchResult(List<RawGmailMessage> messages, String latestHistoryId) {}

    private final AppProperties properties;
    private final ObjectMapper objectMapper;
    private final RestClient restClient;

    public GmailConnector(AppProperties properties, ObjectMapper objectMapper) {
        this.properties = properties;
        this.objectMapper = objectMapper;
        this.restClient = RestClient.create();
    }

    public boolean isConfigured() {
        return properties.gmail().clientId() != null && !properties.gmail().clientId().isBlank()
            && properties.gmail().clientSecret() != null && !properties.gmail().clientSecret().isBlank();
    }

    public String buildAuthorizationUrl(Long userId) {
        if (!isConfigured()) {
            throw new BadRequestException(
                "Gmail OAuth credentials (GOOGLE_CLIENT_ID / GOOGLE_CLIENT_SECRET) are not configured on the server."
            );
        }
        String state = signState(userId);
        return UriComponentsBuilder.fromUriString("https://accounts.google.com/o/oauth2/v2/auth")
            .queryParam("client_id", properties.gmail().clientId().trim())
            .queryParam("redirect_uri", properties.gmail().redirectUri().trim())
            .queryParam("response_type", "code")
            .queryParam("scope", properties.gmail().scopes().trim())
            .queryParam("access_type", "offline")
            .queryParam("prompt", "consent")
            .queryParam("include_granted_scopes", "true")
            .queryParam("state", state)
            .build()
            .toUriString();
    }

    public Long verifyStateAndExtractUserId(String state) {
        if (state == null || !state.contains(".")) {
            throw new BadRequestException("Invalid OAuth state parameter");
        }
        String[] parts = state.split("\\.");
        if (parts.length != 3) {
            throw new BadRequestException("Malformed OAuth state");
        }
        long userId = Long.parseLong(parts[0]);
        long issuedAt = Long.parseLong(parts[1]);
        if (Instant.now().getEpochSecond() - issuedAt > 900) {
            throw new BadRequestException("OAuth session expired; please try connecting again");
        }
        String expected = hmac(parts[0] + "." + parts[1]);
        if (!expected.equals(parts[2])) {
            throw new BadRequestException("OAuth state signature verification failed");
        }
        return userId;
    }

    public OAuthTokens exchangeCode(String code) {
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("code", code);
        form.add("client_id", properties.gmail().clientId().trim());
        form.add("client_secret", properties.gmail().clientSecret().trim());
        form.add("redirect_uri", properties.gmail().redirectUri().trim());
        form.add("grant_type", "authorization_code");

        try {
            String raw = restClient.post()
                .uri("https://oauth2.googleapis.com/token")
                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .body(form)
                .retrieve()
                .body(String.class);
            JsonNode node = objectMapper.readTree(raw);
            return new OAuthTokens(
                node.path("access_token").asText(),
                node.path("refresh_token").asText(null),
                Instant.now().plusSeconds(node.path("expires_in").asLong(3600)),
                node.path("scope").asText(properties.gmail().scopes())
            );
        } catch (Exception e) {
            log.warn("Gmail OAuth code exchange failed: {}", e.getMessage());
            throw new BadRequestException("Failed to complete Google OAuth token exchange");
        }
    }

    public OAuthTokens refreshAccessToken(String refreshToken) {
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("refresh_token", refreshToken);
        form.add("client_id", properties.gmail().clientId().trim());
        form.add("client_secret", properties.gmail().clientSecret().trim());
        form.add("grant_type", "refresh_token");

        try {
            String raw = restClient.post()
                .uri("https://oauth2.googleapis.com/token")
                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .body(form)
                .retrieve()
                .body(String.class);
            JsonNode node = objectMapper.readTree(raw);
            return new OAuthTokens(
                node.path("access_token").asText(),
                refreshToken,
                Instant.now().plusSeconds(node.path("expires_in").asLong(3600)),
                node.path("scope").asText(properties.gmail().scopes())
            );
        } catch (Exception e) {
            log.warn("Gmail OAuth token refresh failed: {}", e.getMessage());
            throw new BadRequestException("Gmail authorization expired; please reconnect your Gmail account");
        }
    }

    public String fetchUserEmail(String accessToken) {
        try {
            String raw = restClient.get()
                .uri("https://www.googleapis.com/oauth2/v2/userinfo")
                .header("Authorization", "Bearer " + accessToken)
                .retrieve()
                .body(String.class);
            return objectMapper.readTree(raw).path("email").asText(null);
        } catch (Exception e) {
            return null;
        }
    }

    public SyncFetchResult fetchRecentOrIncrementalMessages(String accessToken, String lastHistoryId) {
        Set<String> messageIds = new LinkedHashSet<>();
        String latestHistoryId = lastHistoryId;

        try {
            if (lastHistoryId != null && !lastHistoryId.isBlank()) {
                String historyJson = restClient.get()
                    .uri(GMAIL_API_BASE + "/history?startHistoryId={hid}&historyTypes=messageAdded", lastHistoryId)
                    .header("Authorization", "Bearer " + accessToken)
                    .retrieve()
                    .body(String.class);
                JsonNode histRoot = objectMapper.readTree(historyJson);
                if (histRoot.has("historyId")) {
                    latestHistoryId = histRoot.get("historyId").asText();
                }
                for (JsonNode h : histRoot.path("history")) {
                    for (JsonNode added : h.path("messagesAdded")) {
                        String id = added.path("message").path("id").asText(null);
                        if (id != null) messageIds.add(id);
                    }
                }
            }
        } catch (Exception ex) {
            log.info("Incremental Gmail history unavailable, falling back to recent message list");
            lastHistoryId = null;
        }

        if (lastHistoryId == null || lastHistoryId.isBlank()) {
            String listUrl = UriComponentsBuilder.fromUriString(GMAIL_API_BASE + "/messages")
                .queryParam("maxResults", 12)
                .queryParam("q", "newer_than:30d (application OR interview OR assessment OR offer OR recruiter OR career)")
                .build()
                .toUriString();
            try {
                String listJson = restClient.get()
                    .uri(listUrl)
                    .header("Authorization", "Bearer " + accessToken)
                    .retrieve()
                    .body(String.class);
                JsonNode listRoot = objectMapper.readTree(listJson);
                for (JsonNode msg : listRoot.path("messages")) {
                    String id = msg.path("id").asText(null);
                    if (id != null) messageIds.add(id);
                }
                String profileJson = restClient.get()
                    .uri(GMAIL_API_BASE + "/profile")
                    .header("Authorization", "Bearer " + accessToken)
                    .retrieve()
                    .body(String.class);
                JsonNode profile = objectMapper.readTree(profileJson);
                if (profile.has("historyId")) {
                    latestHistoryId = profile.get("historyId").asText();
                }
            } catch (Exception e) {
                throw new BadRequestException("Failed to sync messages from Gmail API: " + e.getMessage());
            }
        }

        List<RawGmailMessage> fetched = new ArrayList<>();
        for (String id : messageIds) {
            fetchMessageDetail(accessToken, id).ifPresent(fetched::add);
        }
        return new SyncFetchResult(fetched, latestHistoryId);
    }

    private Optional<RawGmailMessage> fetchMessageDetail(String accessToken, String messageId) {
        try {
            String raw = restClient.get()
                .uri(GMAIL_API_BASE + "/messages/{id}?format=full", messageId)
                .header("Authorization", "Bearer " + accessToken)
                .retrieve()
                .body(String.class);
            JsonNode msg = objectMapper.readTree(raw);
            String threadId = msg.path("threadId").asText(null);
            String snippet = msg.path("snippet").asText("");
            long internalDateMs = msg.path("internalDate").asLong(Instant.now().toEpochMilli());

            String subject = "(No subject)";
            String fromHeader = "";
            for (JsonNode header : msg.path("payload").path("headers")) {
                String name = header.path("name").asText("");
                if ("Subject".equalsIgnoreCase(name)) subject = header.path("value").asText(subject);
                if ("From".equalsIgnoreCase(name)) fromHeader = header.path("value").asText("");
            }

            String senderName = null;
            String senderEmail = fromHeader;
            int lt = fromHeader.indexOf('<');
            int gt = fromHeader.indexOf('>');
            if (lt >= 0 && gt > lt) {
                senderName = fromHeader.substring(0, lt).replace("\"", "").trim();
                senderEmail = fromHeader.substring(lt + 1, gt).trim();
            }

            String body = extractPlainBody(msg.path("payload"));
            if (body.isBlank()) body = snippet;

            return Optional.of(new RawGmailMessage(
                messageId, threadId, senderEmail, senderName, subject, snippet, body,
                Instant.ofEpochMilli(internalDateMs)
            ));
        } catch (Exception e) {
            return Optional.empty();
        }
    }

    private String extractPlainBody(JsonNode payload) {
        String mime = payload.path("mimeType").asText("");
        String data = payload.path("body").path("data").asText("");
        if ("text/plain".equalsIgnoreCase(mime) && !data.isBlank()) {
            return decodeBase64Url(data);
        }
        for (JsonNode part : payload.path("parts")) {
            String found = extractPlainBody(part);
            if (!found.isBlank()) return found;
        }
        if (!data.isBlank()) {
            return decodeBase64Url(data).replaceAll("<[^>]+>", " ");
        }
        return "";
    }

    private String decodeBase64Url(String encoded) {
        try {
            return new String(Base64.getUrlDecoder().decode(encoded), StandardCharsets.UTF_8);
        } catch (Exception e) {
            return "";
        }
    }

    private String signState(Long userId) {
        String payload = userId + "." + Instant.now().getEpochSecond();
        return payload + "." + hmac(payload);
    }

    private String hmac(String payload) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(properties.jwt().secret().getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            byte[] sig = mac.doFinal(payload.getBytes(StandardCharsets.UTF_8));
            return Base64.getUrlEncoder().withoutPadding().encodeToString(sig);
        } catch (Exception e) {
            throw new IllegalStateException("HMAC calculation failed", e);
        }
    }
}
