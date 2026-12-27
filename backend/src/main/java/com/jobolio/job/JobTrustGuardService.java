package com.jobolio.job;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Service;

import java.io.InputStream;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Pure-ML Job Trust Guard classifier using exported TF-IDF + Logistic Regression
 * weights trained on the EMSCAD Fake Job Postings dataset (17,880 labeled jobs).
 */
@Service
public class JobTrustGuardService {
    private static final Logger log = LoggerFactory.getLogger(JobTrustGuardService.class);
    private static final Pattern TOKEN_PATTERN = Pattern.compile("[a-z0-9_]{2,}");

    public record FeatureWeight(double idf, double weight) {}

    public record SecurityScanResult(
        int trustScore,
        int fraudProbabilityPercent,
        String riskLevel,
        List<String> riskyTerms,
        List<String> safeTerms,
        String summary,
        String modelType,
        double modelRocAuc,
        int datasetRows
    ) {}

    private record TermContribution(String term, double contribution) {}

    private final ObjectMapper objectMapper;
    private volatile Map<String, FeatureWeight> features = Map.of();
    private volatile double intercept = 0.0;
    private volatile double modelRocAuc = 0.0;
    private volatile int datasetRows = 0;
    private volatile String modelType = "TFIDF_LOGISTIC_REGRESSION";
    private volatile boolean modelLoaded = false;
    private volatile CompletableFuture<Void> loadFuture = CompletableFuture.completedFuture(null);

    public JobTrustGuardService(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    @PostConstruct
    void initAsync() {
        this.loadFuture = CompletableFuture.runAsync(this::loadModel);
    }

    void ensureModelLoaded() {
        CompletableFuture<Void> future = this.loadFuture;
        if (future != null && !future.isDone()) {
            future.join();
        }
    }

    void loadModel() {
        ClassPathResource resource = new ClassPathResource("ml/job_security_model.json");
        if (!resource.exists()) {
            log.warn("ML model file ml/job_security_model.json not found on classpath");
            return;
        }
        try (InputStream in = resource.getInputStream()) {
            JsonNode root = objectMapper.readTree(in);
            this.modelType = root.path("modelType").asText("TFIDF_LOGISTIC_REGRESSION");
            this.intercept = root.path("intercept").asDouble(0.0);
            this.datasetRows = root.path("datasetRows").asInt(0);
            this.modelRocAuc = root.path("metrics").path("rocAuc").asDouble(0.0);

            Map<String, FeatureWeight> loaded = new HashMap<>(10_000);
            JsonNode featuresNode = root.path("features");
            Iterator<Map.Entry<String, JsonNode>> fields = featuresNode.fields();
            while (fields.hasNext()) {
                Map.Entry<String, JsonNode> entry = fields.next();
                double idf = entry.getValue().path("idf").asDouble(0.0);
                double weight = entry.getValue().path("weight").asDouble(0.0);
                loaded.put(entry.getKey(), new FeatureWeight(idf, weight));
            }
            this.features = Map.copyOf(loaded);
            this.modelLoaded = !this.features.isEmpty();
            log.info("Loaded Job Trust Guard ML model ({} features, {} dataset rows, ROC-AUC {})",
                this.features.size(), this.datasetRows, this.modelRocAuc);
        } catch (Exception ex) {
            log.error("Failed to load Job Trust Guard ML model: {}", ex.getMessage());
        }
    }

    public SecurityScanResult analyze(String title, String companyName, String description) {
        ensureModelLoaded();
        if (!modelLoaded) {
            return new SecurityScanResult(
                50, 50, "MEDIUM", List.of(), List.of(),
                "ML model is unavailable; review posting carefully.",
                modelType, modelRocAuc, datasetRows
            );
        }

        String combined = (safe(title) + " " + safe(companyName) + " " + safe(description))
            .toLowerCase(Locale.ROOT)
            .trim();

        List<String> tokens = new ArrayList<>();
        Matcher matcher = TOKEN_PATTERN.matcher(combined);
        while (matcher.find()) {
            tokens.add(matcher.group());
        }

        Map<String, Integer> tf = new HashMap<>();
        for (int i = 0; i < tokens.size(); i++) {
            String tok = tokens.get(i);
            if (features.containsKey(tok)) {
                tf.merge(tok, 1, Integer::sum);
            }
            if (i + 1 < tokens.size()) {
                String bigram = tok + " " + tokens.get(i + 1);
                if (features.containsKey(bigram)) {
                    tf.merge(bigram, 1, Integer::sum);
                }
            }
        }

        if (tf.isEmpty()) {
            double prob = sigmoid(intercept);
            return buildResult(prob, List.of(), List.of(), tokens.size());
        }

        Map<String, Double> tfidfValues = new HashMap<>(tf.size() * 2);
        double normSq = 0.0;
        for (Map.Entry<String, Integer> entry : tf.entrySet()) {
            FeatureWeight fw = features.get(entry.getKey());
            double val = (1.0 + Math.log(entry.getValue())) * fw.idf();
            tfidfValues.put(entry.getKey(), val);
            normSq += val * val;
        }
        double norm = normSq > 0.0 ? Math.sqrt(normSq) : 1.0;

        double logit = intercept;
        List<TermContribution> positive = new ArrayList<>();
        List<TermContribution> negative = new ArrayList<>();
        for (Map.Entry<String, Double> entry : tfidfValues.entrySet()) {
            FeatureWeight fw = features.get(entry.getKey());
            double contrib = (entry.getValue() / norm) * fw.weight();
            logit += contrib;
            if (contrib > 0.01) {
                positive.add(new TermContribution(entry.getKey(), contrib));
            } else if (contrib < -0.01) {
                negative.add(new TermContribution(entry.getKey(), contrib));
            }
        }

        positive.sort(Comparator.comparingDouble(TermContribution::contribution).reversed());
        negative.sort(Comparator.comparingDouble(TermContribution::contribution));

        List<String> riskyTerms = positive.stream().limit(5).map(TermContribution::term).toList();
        List<String> safeTerms = negative.stream().limit(4).map(TermContribution::term).toList();

        return buildResult(sigmoid(logit), riskyTerms, safeTerms, tokens.size());
    }

    private SecurityScanResult buildResult(
        double fraudProb,
        List<String> riskyTerms,
        List<String> safeTerms,
        int tokenCount
    ) {
        int fraudPercent = (int) Math.max(0, Math.min(100, Math.round(fraudProb * 100.0)));
        int trustScore = 100 - fraudPercent;
        String riskLevel;
        String summary;

        if (trustScore >= 65) {
            riskLevel = "LOW";
            summary = "Pure-ML classifier predicts standard legitimate job language (" + trustScore + "/100 trust).";
        } else if (trustScore >= 30) {
            riskLevel = "MEDIUM";
            summary = tokenCount < 15
                ? "Short job snippet — add full job description for a sharper ML trust prediction."
                : "Mixed ML language signals detected (" + fraudPercent + "% fraud probability); verify company details before applying.";
        } else {
            riskLevel = "HIGH";
            summary = "High fraud-language probability (" + fraudPercent + "%) predicted by the ML classifier — verify carefully before sharing details.";
        }

        return new SecurityScanResult(
            trustScore,
            fraudPercent,
            riskLevel,
            riskyTerms,
            safeTerms,
            summary,
            modelType,
            modelRocAuc,
            datasetRows
        );
    }

    private double sigmoid(double z) {
        if (z > 30) return 1.0;
        if (z < -30) return 0.0;
        return 1.0 / (1.0 + Math.exp(-z));
    }

    private String safe(String s) {
        return s == null ? "" : s;
    }
}
