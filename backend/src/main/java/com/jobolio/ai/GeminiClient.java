package com.jobolio.ai;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jobolio.common.AppProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

@Service
public class GeminiClient {
    private static final Logger log = LoggerFactory.getLogger(GeminiClient.class);

    private final AppProperties properties;
    private final ObjectMapper objectMapper;
    private final RestClient restClient;
    private volatile long rateLimitedUntilMs = 0L;

    public GeminiClient(AppProperties properties, ObjectMapper objectMapper) {
        this.properties = properties;
        this.objectMapper = objectMapper;
        this.restClient = RestClient.builder()
            .baseUrl(properties.gemini().baseUrl())
            .build();
    }

    public boolean isConfigured() {
        String key = properties.gemini().apiKey();
        return key != null && !key.isBlank();
    }

    public String getModelName() {
        return properties.gemini().model();
    }

    private List<String> candidateModels() {
        Set<String> models = new LinkedHashSet<>();
        if (properties.gemini().model() != null && !properties.gemini().model().isBlank()) {
            models.add(properties.gemini().model().trim());
        }
        models.add("gemini-3-flash-preview");
        return List.copyOf(models);
    }

    public Optional<JsonNode> generateJson(String systemInstruction, String userPrompt) {
        if (!isConfigured() || System.currentTimeMillis() < rateLimitedUntilMs) {
            return Optional.empty();
        }
        Map<String, Object> body = Map.of(
            "system_instruction", Map.of(
                "parts", List.of(Map.of("text", systemInstruction))
            ),
            "contents", List.of(
                Map.of("role", "user", "parts", List.of(Map.of("text", userPrompt)))
            ),
            "generationConfig", Map.of(
                "temperature", 0.2,
                "responseMimeType", "application/json"
            )
        );

        for (String model : candidateModels()) {
            try {
                String response = restClient.post()
                    .uri("/models/{model}:generateContent?key={key}",
                        model,
                        properties.gemini().apiKey().trim())
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(body)
                    .retrieve()
                    .body(String.class);

                if (response == null) continue;
                JsonNode root = objectMapper.readTree(response);
                JsonNode textNode = root.at("/candidates/0/content/parts/0/text");
                if (textNode.isMissingNode() || textNode.asText().isBlank()) {
                    continue;
                }
                String jsonText = stripCodeFence(textNode.asText());
                return Optional.of(objectMapper.readTree(jsonText));
            } catch (HttpClientErrorException.TooManyRequests ex) {
                log.warn("Gemini Free Tier rate limit (429) reached; pausing Gemini calls for 25s and falling back locally");
                rateLimitedUntilMs = System.currentTimeMillis() + 25_000L;
                return Optional.empty();
            } catch (Exception ex) {
                log.warn("Gemini structured JSON call failed on model {}: {}", model, ex.getMessage());
            }
        }
        return Optional.empty();
    }

    public Optional<String> generateText(String systemInstruction, List<Map<String, String>> turns) {
        if (!isConfigured() || System.currentTimeMillis() < rateLimitedUntilMs) {
            return Optional.empty();
        }
        List<Map<String, Object>> contents = turns.stream()
            .map(t -> Map.<String, Object>of(
                "role", "assistant".equalsIgnoreCase(t.get("role")) ? "model" : "user",
                "parts", List.of(Map.of("text", t.get("content")))
            ))
            .toList();

        Map<String, Object> body = Map.of(
            "system_instruction", Map.of(
                "parts", List.of(Map.of("text", systemInstruction))
            ),
            "contents", contents,
            "generationConfig", Map.of("temperature", 0.4)
        );

        for (String model : candidateModels()) {
            try {
                String response = restClient.post()
                    .uri("/models/{model}:generateContent?key={key}",
                        model,
                        properties.gemini().apiKey().trim())
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(body)
                    .retrieve()
                    .body(String.class);

                if (response == null) continue;
                JsonNode root = objectMapper.readTree(response);
                JsonNode textNode = root.at("/candidates/0/content/parts/0/text");
                if (textNode.isMissingNode() || textNode.asText().isBlank()) {
                    continue;
                }
                return Optional.of(textNode.asText());
            } catch (HttpClientErrorException.TooManyRequests ex) {
                log.warn("Gemini Free Tier rate limit (429) reached; pausing Gemini calls for 25s");
                rateLimitedUntilMs = System.currentTimeMillis() + 25_000L;
                return Optional.empty();
            } catch (Exception ex) {
                log.warn("Gemini text call failed on model {}: {}", model, ex.getMessage());
            }
        }
        return Optional.empty();
    }

    private String stripCodeFence(String text) {
        String trimmed = text.trim();
        if (trimmed.startsWith("```")) {
            int firstNewline = trimmed.indexOf('\n');
            int lastFence = trimmed.lastIndexOf("```");
            if (firstNewline > 0 && lastFence > firstNewline) {
                return trimmed.substring(firstNewline + 1, lastFence).trim();
            }
        }
        return trimmed;
    }
}
