package com.jobolio;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jobolio.security.TokenEncryptionService;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.io.ByteArrayOutputStream;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class JobolioIntegrationTests {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private TokenEncryptionService tokenEncryptionService;

    @Test
    void tokenEncryptionRoundTripWorks() {
        String secret = "ya29.a0AfH6SMBxTestAccessToken12345";
        String encrypted = tokenEncryptionService.encrypt(secret);
        assertThat(encrypted).isNotEqualTo(secret);
        assertThat(tokenEncryptionService.decrypt(encrypted)).isEqualTo(secret);
    }

    @Test
    void fullAuthApplicationEmailResumeAnalyticsFlow() throws Exception {
        // 1. Register User A
        String regPayloadA = objectMapper.writeValueAsString(Map.of(
            "fullName", "Alice Engineer",
            "email", "alice@jobolio-test.com",
            "password", "StrongPass!123"
        ));
        MvcResult regResA = mockMvc.perform(post("/api/v1/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content(regPayloadA))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.accessToken").isNotEmpty())
            .andReturn();

        String tokenA = objectMapper.readTree(regResA.getResponse().getContentAsString()).get("accessToken").asText();

        // 2. Register User B (for strict user isolation check)
        String regPayloadB = objectMapper.writeValueAsString(Map.of(
            "fullName", "Bob Tester",
            "email", "bob@jobolio-test.com",
            "password", "StrongPass!456"
        ));
        MvcResult regResB = mockMvc.perform(post("/api/v1/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content(regPayloadB))
            .andExpect(status().isCreated())
            .andReturn();
        String tokenB = objectMapper.readTree(regResB.getResponse().getContentAsString()).get("accessToken").asText();

        // 3. Forgot password & reset workflow for User B
        MvcResult forgotRes = mockMvc.perform(post("/api/v1/auth/forgot-password")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of("email", "bob@jobolio-test.com"))))
            .andExpect(status().isOk())
            .andReturn();
        String resetToken = objectMapper.readTree(forgotRes.getResponse().getContentAsString()).get("devResetToken").asText();
        assertThat(resetToken).isNotBlank();

        mockMvc.perform(post("/api/v1/auth/reset-password")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of("token", resetToken, "newPassword", "NewStrongPass!789"))))
            .andExpect(status().isOk());

        mockMvc.perform(post("/api/v1/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of("email", "bob@jobolio-test.com", "password", "NewStrongPass!789"))))
            .andExpect(status().isOk());

        // 4. Upload real PDF Resume as User A
        byte[] pdfBytes = createSamplePdf("Alice Engineer - Java Spring Boot MySQL Docker Kubernetes React TypeScript");
        MockMultipartFile pdfFile = new MockMultipartFile("file", "alice_resume.pdf", "application/pdf", pdfBytes);
        MvcResult resumeRes = mockMvc.perform(multipart("/api/v1/resumes")
                .file(pdfFile)
                .param("versionName", "Backend Core v1")
                .param("category", "Backend")
                .param("primaryResume", "true")
                .header("Authorization", "Bearer " + tokenA))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.extractedSkills").isArray())
            .andReturn();
        Long resumeId = objectMapper.readTree(resumeRes.getResponse().getContentAsString()).get("id").asLong();

        // 5. Create Application as User A & verify duplicate protection
        String appPayload = objectMapper.writeValueAsString(Map.of(
            "companyName", "Stripe",
            "jobTitle", "Backend Engineer",
            "jobDescription", "Need Java, Spring Boot, MySQL, Kafka, and Docker experience.",
            "jobSource", "LinkedIn",
            "status", "APPLIED",
            "resumeId", resumeId,
            "priority", "HIGH"
        ));
        MvcResult appRes = mockMvc.perform(post("/api/v1/applications")
                .header("Authorization", "Bearer " + tokenA)
                .contentType(MediaType.APPLICATION_JSON)
                .content(appPayload))
            .andExpect(status().isCreated())
            .andReturn();
        Long appId = objectMapper.readTree(appRes.getResponse().getContentAsString()).get("id").asLong();

        // Duplicate check blocks unintentional duplicate (409)
        mockMvc.perform(post("/api/v1/applications")
                .header("Authorization", "Bearer " + tokenA)
                .contentType(MediaType.APPLICATION_JSON)
                .content(appPayload))
            .andExpect(status().isConflict());

        // User B cannot access User A's application (404 isolated)
        mockMvc.perform(get("/api/v1/applications/" + appId)
                .header("Authorization", "Bearer " + tokenB))
            .andExpect(status().isNotFound());

        // 6. Email Intelligence: classify custom interview email & approve suggestion
        String emailReq = objectMapper.writeValueAsString(Map.of(
            "senderEmail", "talent@stripe.com",
            "senderName", "Stripe Talent",
            "subject", "Interview Invitation: Backend Engineer at Stripe",
            "body", "We would like to invite you to an interview on 2026-12-10 at 10:30 AM via https://meet.google.com/abc-defg"
        ));
        MvcResult emailRes = mockMvc.perform(post("/api/v1/email/analyze-manual")
                .header("Authorization", "Bearer " + tokenA)
                .contentType(MediaType.APPLICATION_JSON)
                .content(emailReq))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.classification").value("INTERVIEW_INVITATION"))
            .andReturn();
        Long suggestionId = objectMapper.readTree(emailRes.getResponse().getContentAsString()).get("suggestionId").asLong();

        mockMvc.perform(post("/api/v1/email/suggestions/" + suggestionId + "/approve")
                .header("Authorization", "Bearer " + tokenA)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.approvalStatus").value("APPROVED"));

        // Verify application status moved to INTERVIEW_SCHEDULED & timeline updated
        mockMvc.perform(get("/api/v1/applications/" + appId)
                .header("Authorization", "Bearer " + tokenA))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.application.status").value("INTERVIEW_SCHEDULED"))
            .andExpect(jsonPath("$.timeline").isNotEmpty());

        // 7. Job Match Intelligence
        mockMvc.perform(post("/api/v1/jobs/match")
                .header("Authorization", "Bearer " + tokenA)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of(
                    "resumeId", resumeId,
                    "applicationId", appId,
                    "jobTitle", "Backend Engineer",
                    "companyName", "Stripe",
                    "jobDescription", "Looking for Java, Spring Boot, MySQL, Kafka, Docker."
                ))))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.matchScore").isNumber())
            .andExpect(jsonPath("$.matchedSkills").isNotEmpty());

        // 8. Dashboard & Analytics & CSV Export
        mockMvc.perform(get("/api/v1/analytics/dashboard")
                .header("Authorization", "Bearer " + tokenA))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.kpis.totalApplications").value(1));

        mockMvc.perform(get("/api/v1/analytics/export-csv")
                .header("Authorization", "Bearer " + tokenA))
            .andExpect(status().isOk())
            .andExpect(content().string(org.hamcrest.Matchers.containsString("Stripe")));

        // 9. Career Assistant
        mockMvc.perform(post("/api/v1/assistant/chat")
                .header("Authorization", "Bearer " + tokenA)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of(
                    "message", "How should I prepare for my Stripe interview?",
                    "includeWorkspaceContext", true
                ))))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.assistantMessage.content").isNotEmpty());
        // 10. Browser Extension Capture API + CORS check
        mockMvc.perform(options("/api/v1/jobs/capture")
                .header("Origin", "chrome-extension://abcdefghijklmnop")
                .header("Access-Control-Request-Method", "POST"))
            .andExpect(status().isOk())
            .andExpect(header().string("Access-Control-Allow-Origin", "chrome-extension://abcdefghijklmnop"));

        mockMvc.perform(post("/api/v1/jobs/capture")
                .header("Authorization", "Bearer " + tokenA)
                .header("Origin", "chrome-extension://abcdefghijklmnop")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of(
                    "jobUrl", "https://linear.app/careers/backend",
                    "title", "Backend Engineer",
                    "companyName", "Linear",
                    "source", "Company Career Page",
                    "workMode", "REMOTE",
                    "autoCreateApplication", true,
                    "applicationStatus", "APPLIED"
                ))))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.job.companyName").value("Linear"))
            .andExpect(jsonPath("$.application.status").value("APPLIED"));

        // 11. Interview Memory Bank: schedule two interviews, log debriefs, verify recurring weak topics
        MvcResult iv1 = mockMvc.perform(post("/api/v1/interviews")
                .header("Authorization", "Bearer " + tokenA)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of(
                    "applicationId", appId,
                    "companyName", "Stripe",
                    "jobTitle", "Backend Engineer",
                    "interviewType", "TECHNICAL",
                    "interviewDate", "2026-12-01"
                ))))
            .andExpect(status().isCreated())
            .andReturn();
        Long ivId1 = objectMapper.readTree(iv1.getResponse().getContentAsString()).get("id").asLong();

        MvcResult iv2 = mockMvc.perform(post("/api/v1/interviews")
                .header("Authorization", "Bearer " + tokenA)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of(
                    "companyName", "Linear",
                    "jobTitle", "Backend Engineer",
                    "interviewType", "CODING",
                    "interviewDate", "2026-12-02"
                ))))
            .andExpect(status().isCreated())
            .andReturn();
        Long ivId2 = objectMapper.readTree(iv2.getResponse().getContentAsString()).get("id").asLong();

        mockMvc.perform(patch("/api/v1/interviews/" + ivId1 + "/reflection")
                .header("Authorization", "Bearer " + tokenA)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of(
                    "questionsAsked", "Explain B-Tree composite indexes and idempotency keys",
                    "weakTopics", java.util.List.of("SQL Indexing", "Idempotency"),
                    "selfRating", 3,
                    "reflectionSummary", "Need sharper explanation of index cardinality.",
                    "outcome", "COMPLETED"
                ))))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.weakTopics[0]").value("SQL Indexing"));

        mockMvc.perform(patch("/api/v1/interviews/" + ivId2 + "/reflection")
                .header("Authorization", "Bearer " + tokenA)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of(
                    "questionsAsked", "Optimize slow query on orders table",
                    "weakTopics", java.util.List.of("sql indexing", "Locking"),
                    "selfRating", 5,
                    "reflectionSummary", "Solved query optimization well.",
                    "outcome", "COMPLETED"
                ))))
            .andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/interviews/memory-bank")
                .header("Authorization", "Bearer " + tokenA))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.totalReflections").value(2))
            .andExpect(jsonPath("$.avgConfidenceRating").value(4.0))
            .andExpect(jsonPath("$.recurringWeakTopics[0].topic").value("SQL Indexing"))
            .andExpect(jsonPath("$.recurringWeakTopics[0].count").value(2));

        mockMvc.perform(post("/api/v1/interviews/extract-debrief")
                .header("Authorization", "Bearer " + tokenA)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of(
                    "companyName", "Acme Corp",
                    "jobTitle", "Backend Engineer",
                    "interviewType", "TECHNICAL",
                    "transcript", "They asked how SQL indexing works and why Redis caching failed under concurrency? I struggled with repeatable read isolation."
                ))))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.questionsAsked").isNotEmpty())
            .andExpect(jsonPath("$.weakTopics").isArray())
            .andExpect(jsonPath("$.selfRating").isNumber())
            .andExpect(jsonPath("$.reflectionSummary").isNotEmpty())
            .andExpect(jsonPath("$.providerUsed").value("heuristic-fallback"));

        String captureBody = objectMapper.writeValueAsString(Map.of(
            "companyName", "Stripe",
            "title", "Backend Software Engineer",
            "source", "LinkedIn",
            "location", "Bengaluru",
            "workMode", "HYBRID",
            "employmentType", "FULL_TIME",
            "jobUrl", "https://www.linkedin.com/jobs/view/99887766",
            "description", "Java, Spring Boot, MySQL, distributed systems.",
            "autoCreateApplication", true,
            "applicationStatus", "SAVED"
        ));

        MvcResult firstCapture = mockMvc.perform(post("/api/v1/jobs/capture")
                .header("Authorization", "Bearer " + tokenA)
                .header("Idempotency-Key", "url:test-key-99887766")
                .contentType(MediaType.APPLICATION_JSON)
                .content(captureBody))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.deduplicated").value(false))
            .andExpect(jsonPath("$.job.id").isNumber())
            .andExpect(jsonPath("$.application.id").isNumber())
            .andReturn();

        Long firstJobId = objectMapper.readTree(firstCapture.getResponse().getContentAsString()).path("job").path("id").asLong();
        Long firstAppId = objectMapper.readTree(firstCapture.getResponse().getContentAsString()).path("application").path("id").asLong();

        mockMvc.perform(post("/api/v1/jobs/capture")
                .header("Authorization", "Bearer " + tokenA)
                .header("Idempotency-Key", "url:test-key-99887766")
                .contentType(MediaType.APPLICATION_JSON)
                .content(captureBody))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.deduplicated").value(true))
            .andExpect(jsonPath("$.job.id").value(firstJobId))
            .andExpect(jsonPath("$.application.id").value(firstAppId));

        String fallbackUrlBody = objectMapper.writeValueAsString(Map.of(
            "companyName", "Cloudflare",
            "title", "Systems Engineer",
            "jobUrl", "https://careers.cloudflare.com/jobs/12345/",
            "autoCreateApplication", true,
            "applicationStatus", "SAVED"
        ));
        String fallbackUrlVariantBody = objectMapper.writeValueAsString(Map.of(
            "companyName", "Cloudflare",
            "title", "Systems Engineer",
            "jobUrl", "https://CAREERS.CLOUDFLARE.COM/jobs/12345",
            "autoCreateApplication", true,
            "applicationStatus", "SAVED"
        ));

        mockMvc.perform(post("/api/v1/jobs/capture")
                .header("Authorization", "Bearer " + tokenA)
                .contentType(MediaType.APPLICATION_JSON)
                .content(fallbackUrlBody))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.deduplicated").value(false));

        mockMvc.perform(post("/api/v1/jobs/capture")
                .header("Authorization", "Bearer " + tokenA)
                .contentType(MediaType.APPLICATION_JSON)
                .content(fallbackUrlVariantBody))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.deduplicated").value(true));

        mockMvc.perform(post("/api/v1/jobs/security-check")
                .header("Authorization", "Bearer " + tokenA)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of(
                    "title", "Backend Software Engineer",
                    "companyName", "Amazon",
                    "description", "Build scalable distributed Java Spring Boot microservices, REST APIs, MySQL databases, unit tests, and AWS deployment pipelines. Full-time health insurance benefits."
                ))))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.riskLevel").value("LOW"))
            .andExpect(jsonPath("$.modelType").value("TFIDF_LOGISTIC_REGRESSION"))
            .andExpect(jsonPath("$.datasetRows").value(17880));

        String scamDescription = "Urgent Immediate Start Earn $3500 weekly from home no experience needed. "
            + "Send money order or refundable security deposit for home office equipment setup.";

        mockMvc.perform(post("/api/v1/jobs/security-check")
                .header("Authorization", "Bearer " + tokenA)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of(
                    "title", "Data Entry Clerk",
                    "companyName", "QuickCash",
                    "description", scamDescription
                ))))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.riskLevel").value("HIGH"))
            .andExpect(jsonPath("$.riskyTerms").isArray());

        mockMvc.perform(post("/api/v1/jobs/capture")
                .header("Authorization", "Bearer " + tokenA)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of(
                    "companyName", "QuickCash",
                    "title", "Data Entry Clerk",
                    "jobUrl", "https://example.com/scam-job-1",
                    "description", scamDescription,
                    "autoCreateApplication", false
                ))))
            .andExpect(status().isBadRequest());

        mockMvc.perform(post("/api/v1/jobs/capture")
                .header("Authorization", "Bearer " + tokenA)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of(
                    "companyName", "QuickCash",
                    "title", "Data Entry Clerk",
                    "jobUrl", "https://example.com/scam-job-1",
                    "description", scamDescription,
                    "autoCreateApplication", false,
                    "forceSave", true
                ))))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.securityScan.riskLevel").value("HIGH"));
    }

    @Test
    void demoModeSeedsIsolatedDemoWorkspace() throws Exception {
        MvcResult demoRes = mockMvc.perform(post("/api/v1/auth/demo"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.user.demoUser").value(true))
            .andReturn();

        JsonNode root = objectMapper.readTree(demoRes.getResponse().getContentAsString());
        String demoToken = root.get("accessToken").asText();

        mockMvc.perform(get("/api/v1/analytics/dashboard")
                .header("Authorization", "Bearer " + demoToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.kpis.totalApplications").value(org.hamcrest.Matchers.greaterThanOrEqualTo(8)));
    }

    @Test
    void googleAuthEndpointsBehaveSafely() throws Exception {
        mockMvc.perform(get("/api/v1/auth/providers"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.googleEnabled").isBoolean())
            .andExpect(jsonPath("$.facebookEnabled").isBoolean());

        mockMvc.perform(post("/api/v1/auth/google/exchange")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"code\":\"invalid-one-time-code\"}"))
            .andExpect(status().isBadRequest());

        mockMvc.perform(get("/api/v1/auth/google/callback")
                .param("error", "access_denied"))
            .andExpect(status().is3xxRedirection())
            .andExpect(header().string("Location", org.hamcrest.Matchers.containsString("/login?google_error=")));

        mockMvc.perform(get("/api/v1/auth/facebook/callback")
                .param("error", "access_denied"))
            .andExpect(status().is3xxRedirection())
            .andExpect(header().string("Location", org.hamcrest.Matchers.containsString("/login?google_error=")));
    }

    private byte[] createSamplePdf(String text) throws Exception {
        try (PDDocument doc = new PDDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            PDPage page = new PDPage();
            doc.addPage(page);
            try (PDPageContentStream cs = new PDPageContentStream(doc, page)) {
                cs.beginText();
                cs.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA), 12);
                cs.newLineAtOffset(50, 700);
                cs.showText(text);
                cs.endText();
            }
            doc.save(out);
            return out.toByteArray();
        }
    }
}
