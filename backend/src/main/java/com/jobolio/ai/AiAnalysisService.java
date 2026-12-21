package com.jobolio.ai;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
public class AiAnalysisService {
    private final GeminiClient geminiClient;
    private final SkillExtractor skillExtractor;
    private final ObjectMapper objectMapper;

    public AiAnalysisService(GeminiClient geminiClient, SkillExtractor skillExtractor, ObjectMapper objectMapper) {
        this.geminiClient = geminiClient;
        this.skillExtractor = skillExtractor;
        this.objectMapper = objectMapper;
    }

    public record EmailExtractionResult(
        boolean jobRelated,
        String classification,
        double confidenceScore,
        String companyName,
        String jobTitle,
        String candidateName,
        String recruiterName,
        String recruiterEmail,
        String eventType,
        String applicationStatus,
        LocalDate interviewDate,
        String interviewTime,
        LocalDate assessmentDeadline,
        String offerDetails,
        List<String> relevantLinks,
        String importantNotes,
        String rawJson,
        String providerUsed
    ) {}

    public record JobMatchResult(
        int matchScore,
        List<String> matchedSkills,
        List<String> missingSkills,
        List<String> relevantExperience,
        List<String> recommendations,
        List<String> resumeSuggestions,
        List<String> interviewTopics,
        String explanation,
        String providerUsed
    ) {}

    public record ResumeAnalysisResult(
        List<String> skills,
        int wordCount,
        int quantifiedBulletCount,
        List<String> strengths,
        List<String> improvementSuggestions,
        String summary,
        String providerUsed
    ) {}

    public record InterviewDebriefResult(
        String questionsAsked,
        List<String> weakTopics,
        int selfRating,
        String reflectionSummary,
        String providerUsed
    ) {}

    public EmailExtractionResult analyzeEmail(String senderEmail, String senderName, String subject, String bodyText) {
        String systemPrompt = """
            You are Jobolio Email Intelligence. Classify the incoming email and extract structured job-search data.
            Return ONLY JSON with keys:
            jobRelated (boolean),
            classification (one of: APPLICATION_CONFIRMATION, ASSESSMENT_INVITATION, INTERVIEW_INVITATION, INTERVIEW_RESCHEDULING, REJECTION, OFFER_LETTER, RECRUITER_COMMUNICATION, FOLLOW_UP, JOB_ALERT, OTHER),
            confidenceScore (number 0-100),
            companyName (string or null),
            jobTitle (string or null),
            candidateName (string or null),
            recruiterName (string or null),
            recruiterEmail (string or null),
            eventType (string or null),
            applicationStatus (one of: SAVED, APPLIED, UNDER_REVIEW, ASSESSMENT, INTERVIEW_SCHEDULED, INTERVIEW_COMPLETED, OFFER_RECEIVED, REJECTED, WITHDRAWN, or null),
            interviewDate (YYYY-MM-DD or null),
            interviewTime (string or null),
            assessmentDeadline (YYYY-MM-DD or null),
            offerDetails (string or null),
            relevantLinks (array of strings),
            importantNotes (string).
            """;

        String userPrompt = "From: " + safe(senderName) + " <" + safe(senderEmail) + ">\n"
            + "Subject: " + safe(subject) + "\n\n"
            + "Body:\n" + truncate(safe(bodyText), 6000);

        Optional<JsonNode> aiOpt = geminiClient.generateJson(systemPrompt, userPrompt);
        if (aiOpt.isPresent()) {
            try {
                JsonNode n = aiOpt.get();
                return new EmailExtractionResult(
                    n.path("jobRelated").asBoolean(true),
                    n.path("classification").asText("OTHER"),
                    n.path("confidenceScore").asDouble(85.0),
                    textOrNull(n, "companyName"),
                    textOrNull(n, "jobTitle"),
                    textOrNull(n, "candidateName"),
                    textOrNull(n, "recruiterName") != null ? textOrNull(n, "recruiterName") : senderName,
                    textOrNull(n, "recruiterEmail") != null ? textOrNull(n, "recruiterEmail") : senderEmail,
                    textOrNull(n, "eventType"),
                    textOrNull(n, "applicationStatus"),
                    parseDate(textOrNull(n, "interviewDate")),
                    textOrNull(n, "interviewTime"),
                    parseDate(textOrNull(n, "assessmentDeadline")),
                    textOrNull(n, "offerDetails"),
                    readStringList(n.get("relevantLinks")),
                    n.path("importantNotes").asText(""),
                    objectMapper.writeValueAsString(n),
                    "gemini:" + geminiClient.getModelName()
                );
            } catch (Exception ignored) {
                // Fall back to deterministic extraction
            }
        }

        return heuristicEmailAnalysis(senderEmail, senderName, subject, bodyText);
    }

    private EmailExtractionResult heuristicEmailAnalysis(String senderEmail, String senderName, String subject, String bodyText) {
        String combined = (safe(subject) + "\n" + safe(bodyText)).toLowerCase(Locale.ROOT);
        String classification = "OTHER";
        String suggestedStatus = null;
        String eventType = null;
        double confidence = 62.0;

        if (combined.contains("offer letter") || combined.contains("pleased to extend an offer") || combined.contains("compensation package")) {
            classification = "OFFER_LETTER";
            suggestedStatus = "OFFER_RECEIVED";
            eventType = "OFFER_RECEIVED";
            confidence = 92.0;
        } else if (combined.contains("reschedule") && combined.contains("interview")) {
            classification = "INTERVIEW_RESCHEDULING";
            suggestedStatus = "INTERVIEW_SCHEDULED";
            eventType = "INTERVIEW_SCHEDULED";
            confidence = 88.0;
        } else if (combined.contains("interview") && (combined.contains("schedule") || combined.contains("invitation") || combined.contains("meet.google.com") || combined.contains("zoom.us") || combined.contains("teams.microsoft"))) {
            classification = "INTERVIEW_INVITATION";
            suggestedStatus = "INTERVIEW_SCHEDULED";
            eventType = "INTERVIEW_SCHEDULED";
            confidence = 90.0;
        } else if (combined.contains("assessment") || combined.contains("hackerrank") || combined.contains("codility") || combined.contains("codesignal") || combined.contains("take-home") || combined.contains("coding challenge")) {
            classification = "ASSESSMENT_INVITATION";
            suggestedStatus = "ASSESSMENT";
            eventType = "ASSESSMENT_INVITATION";
            confidence = 89.0;
        } else if (combined.contains("unfortunately") || combined.contains("not moving forward") || combined.contains("other candidates") || combined.contains("decided not to proceed")) {
            classification = "REJECTION";
            suggestedStatus = "REJECTED";
            eventType = "REJECTION";
            confidence = 91.0;
        } else if (combined.contains("thank you for applying") || combined.contains("application received") || combined.contains("we received your application") || combined.contains("application confirmation")) {
            classification = "APPLICATION_CONFIRMATION";
            suggestedStatus = "APPLIED";
            eventType = "CONFIRMATION_EMAIL";
            confidence = 88.0;
        } else if (combined.contains("job alert") || combined.contains("jobs you might like") || combined.contains("recommended jobs")) {
            classification = "JOB_ALERT";
            confidence = 82.0;
        } else if (combined.contains("follow up") || combined.contains("checking in")) {
            classification = "FOLLOW_UP";
            eventType = "RECRUITER_COMMUNICATION";
            confidence = 75.0;
        } else if (combined.contains("recruiter") || combined.contains("opportunity") || combined.contains("role") || combined.contains("position")) {
            classification = "RECRUITER_COMMUNICATION";
            eventType = "RECRUITER_COMMUNICATION";
            confidence = 76.0;
        }

        boolean jobRelated = !"OTHER".equals(classification) || combined.contains("application") || combined.contains("career") || combined.contains("hiring");
        String company = extractCompany(senderEmail, senderName, subject, bodyText);
        String jobTitle = extractJobTitle(subject, bodyText);
        List<String> links = extractLinks(bodyText);
        LocalDate extractedDate = extractFirstDate(bodyText);
        String extractedTime = extractFirstTime(bodyText);

        LocalDate interviewDate = ("INTERVIEW_INVITATION".equals(classification) || "INTERVIEW_RESCHEDULING".equals(classification)) ? extractedDate : null;
        LocalDate assessmentDeadline = "ASSESSMENT_INVITATION".equals(classification) ? extractedDate : null;

        String notes = "Classified via deterministic NLP analyzer (" + classification.replace('_', ' ').toLowerCase(Locale.ROOT) + ").";
        String rawJson = "{\"provider\":\"heuristic-fallback\",\"classification\":\"" + classification + "\"}";

        return new EmailExtractionResult(
            jobRelated,
            classification,
            confidence,
            company,
            jobTitle,
            null,
            senderName,
            senderEmail,
            eventType,
            suggestedStatus,
            interviewDate,
            extractedTime,
            assessmentDeadline,
            "OFFER_LETTER".equals(classification) ? "Offer details detected in email body. Review compensation and start date." : null,
            links,
            notes,
            rawJson,
            "heuristic-fallback"
        );
    }

    public JobMatchResult analyzeJobMatch(String resumeText, String jobTitle, String companyName, String jobDescription) {
        String systemPrompt = """
            You are Jobolio Job Match Intelligence. Compare the candidate's resume against the target job description.
            Do NOT claim the score predicts hiring outcomes; present an explainable alignment score based on skills and experience overlap.
            Return ONLY JSON with keys:
            matchScore (integer 0-100),
            matchedSkills (array of strings),
            missingSkills (array of strings),
            relevantExperience (array of concise bullet strings),
            recommendations (array of actionable strings),
            resumeSuggestions (array of bullet improvement strings),
            interviewTopics (array of preparation topics),
            explanation (concise transparent explanation of how the score was derived).
            """;

        String userPrompt = "Target Role: " + safe(jobTitle) + " at " + safe(companyName) + "\n\n"
            + "Job Description:\n" + truncate(safe(jobDescription), 5000) + "\n\n"
            + "Candidate Resume:\n" + truncate(safe(resumeText), 6000);

        Optional<JsonNode> aiOpt = geminiClient.generateJson(systemPrompt, userPrompt);
        if (aiOpt.isPresent()) {
            try {
                JsonNode n = aiOpt.get();
                return new JobMatchResult(
                    Math.max(0, Math.min(100, n.path("matchScore").asInt(70))),
                    readStringList(n.get("matchedSkills")),
                    readStringList(n.get("missingSkills")),
                    readStringList(n.get("relevantExperience")),
                    readStringList(n.get("recommendations")),
                    readStringList(n.get("resumeSuggestions")),
                    readStringList(n.get("interviewTopics")),
                    n.path("explanation").asText("Alignment score computed from skill, keyword, and experience coverage."),
                    "gemini:" + geminiClient.getModelName()
                );
            } catch (Exception ignored) {
                // fallback
            }
        }

        List<String> jdSkills = skillExtractor.extractSkills(jobTitle + "\n" + jobDescription);
        List<String> resumeSkills = skillExtractor.extractSkills(resumeText);
        Set<String> resumeLower = new HashSet<>();
        for (String s : resumeSkills) resumeLower.add(s.toLowerCase(Locale.ROOT));

        List<String> matched = new ArrayList<>();
        List<String> missing = new ArrayList<>();
        for (String skill : jdSkills) {
            if (resumeLower.contains(skill.toLowerCase(Locale.ROOT))) {
                matched.add(skill);
            } else {
                missing.add(skill);
            }
        }

        int score;
        if (!jdSkills.isEmpty()) {
            double skillRatio = (double) matched.size() / jdSkills.size();
            score = (int) Math.round(35 + skillRatio * 60);
        } else {
            score = resumeText != null && resumeText.length() > 300 ? 68 : 45;
        }
        score = Math.max(25, Math.min(96, score));

        List<String> relevantExp = new ArrayList<>();
        if (!matched.isEmpty()) {
            relevantExp.add("Direct resume coverage for " + matched.size() + " of " + Math.max(jdSkills.size(), matched.size()) + " detected job skills: " + String.join(", ", matched.subList(0, Math.min(6, matched.size()))));
        }
        if (resumeText != null && resumeText.matches("(?s).*\\b\\d+%.*")) {
            relevantExp.add("Resume includes quantified impact metrics, which strengthen technical screening reviews.");
        }
        if (relevantExp.isEmpty()) {
            relevantExp.add("General software engineering & delivery background detected in uploaded resume.");
        }

        List<String> recommendations = new ArrayList<>();
        if (!missing.isEmpty()) {
            recommendations.add("Address missing job skills explicitly in your summary or project bullets if you have hands-on experience: " + String.join(", ", missing));
        }
        recommendations.add("Mirror key terminology from the " + safe(jobTitle) + " posting in your top 2 experience entries.");

        List<String> resumeSuggestions = List.of(
            "Lead your top role with measurable outcomes (latency reduction, throughput, conversion lift, or delivery speed).",
            missing.isEmpty() ? "Keep core technical stack prominently grouped near the top of page 1."
                : "Add a targeted project or achievement highlighting " + missing.get(0) + "."
        );

        List<String> interviewTopics = new ArrayList<>();
        for (int i = 0; i < Math.min(4, matched.size()); i++) {
            interviewTopics.add("Deep dive on " + matched.get(i) + " architecture and production trade-offs");
        }
        for (int i = 0; i < Math.min(2, missing.size()); i++) {
            interviewTopics.add("Foundational concepts & readiness for " + missing.get(i));
        }
        if (interviewTopics.isEmpty()) {
            interviewTopics.add("System design & scalability for " + safe(jobTitle));
            interviewTopics.add("Behavioral STAR stories focused on ownership and cross-team delivery");
        }

        String explanation = String.format(
            "Explainable score (%d/100) computed from %d matched skills and %d missing skills extracted from the job description. This alignment metric highlights resume coverage and preparation areas; it does not predict hiring outcomes.",
            score, matched.size(), missing.size()
        );

        return new JobMatchResult(
            score,
            matched,
            missing,
            relevantExp,
            recommendations,
            resumeSuggestions,
            interviewTopics,
            explanation,
            "heuristic-fallback"
        );
    }

    public ResumeAnalysisResult analyzeResume(String resumeText, String versionName) {
        List<String> extractedSkills = skillExtractor.extractSkills(resumeText);
        int wordCount = resumeText == null || resumeText.isBlank() ? 0 : resumeText.trim().split("\\s+").length;
        int quantified = countMatches(resumeText, "\\b\\d+(?:\\.\\d+)?%\\b|\\$\\d+[kKmMbB]?|\\b\\d+x\\b");

        String systemPrompt = """
            You are Jobolio Resume Lab. Analyze the candidate's resume text and return ONLY JSON with keys:
            skills (array of strings),
            strengths (array of 3-4 concise strings),
            improvementSuggestions (array of 3-4 actionable strings),
            summary (2-sentence candidate summary).
            """;

        Optional<JsonNode> aiOpt = geminiClient.generateJson(systemPrompt, "Resume (" + safe(versionName) + "):\n" + truncate(safe(resumeText), 7000));
        if (aiOpt.isPresent()) {
            try {
                JsonNode n = aiOpt.get();
                List<String> aiSkills = readStringList(n.get("skills"));
                return new ResumeAnalysisResult(
                    aiSkills.isEmpty() ? extractedSkills : aiSkills,
                    wordCount,
                    quantified,
                    readStringList(n.get("strengths")),
                    readStringList(n.get("improvementSuggestions")),
                    n.path("summary").asText(""),
                    "gemini:" + geminiClient.getModelName()
                );
            } catch (Exception ignored) {}
        }

        List<String> strengths = new ArrayList<>();
        if (extractedSkills.size() >= 6) {
            strengths.add("Strong technical keyword density (" + extractedSkills.size() + " core technologies identified).");
        }
        if (quantified >= 3) {
            strengths.add("Effective use of quantified metrics (" + quantified + " measurable impact indicators found).");
        }
        if (wordCount >= 250 && wordCount <= 900) {
            strengths.add("Concise, scannable resume length (" + wordCount + " words).");
        }
        if (strengths.isEmpty()) {
            strengths.add("Clear structural foundation ready for role-specific tailoring.");
        }

        List<String> improvements = new ArrayList<>();
        if (quantified < 3) {
            improvements.add("Add quantified results (%, latency, revenue, or user scale) to at least 3-5 experience bullets.");
        }
        if (wordCount < 200) {
            improvements.add("Expand technical project descriptions with architecture choices and measurable outcomes.");
        } else if (wordCount > 950) {
            improvements.add("Tighten older experience bullets to keep the resume crisp and high-signal.");
        }
        improvements.add("Tailor the headline and top skills block to match each target job description.");

        String summary = "Extracted " + extractedSkills.size() + " key skills across " + wordCount + " words"
            + (extractedSkills.isEmpty() ? "." : ", led by " + String.join(", ", extractedSkills.subList(0, Math.min(5, extractedSkills.size()))) + ".");

        return new ResumeAnalysisResult(
            extractedSkills,
            wordCount,
            quantified,
            strengths,
            improvements,
            summary,
            "heuristic-fallback"
        );
    }

    public String chatCareerAssistant(String userContextSummary, List<Map<String, String>> history, String message) {
        String systemPrompt = """
            You are Jobolio Career Assistant, a pragmatic, senior engineering & career coach.
            Use the candidate's real Jobolio workspace context below when relevant. Be concise, actionable, and use clean Markdown.
            Never fabricate applications, companies, or interviews that are not in the user context.

            Candidate Workspace Context:
            """ + userContextSummary;

        List<Map<String, String>> turns = new ArrayList<>(history);
        turns.add(Map.of("role", "user", "content", message));

        Optional<String> aiReply = geminiClient.generateText(systemPrompt, turns);
        if (aiReply.isPresent()) {
            return aiReply.get();
        }

        // Context-grounded local coach when GEMINI_API_KEY is not configured
        String lower = message.toLowerCase(Locale.ROOT);
        StringBuilder sb = new StringBuilder();
        sb.append("### Jobolio Career Coach\n\n");
        if (lower.contains("follow") || lower.contains("recruiter") || lower.contains("email")) {
            sb.append("Here is a crisp recruiter follow-up template tailored for your active pipeline:\n\n")
              .append("> **Subject:** Following up on my [Role Title] application — [Your Name]\n>\n")
              .append("> Hi [Recruiter Name],\n>\n")
              .append("> I hope you're having a great week. I wanted to briefly follow up on my application for the **[Role Title]** position at **[Company]**. ")
              .append("My background aligns closely with the team's stack, and I'd welcome the chance to share how I've delivered similar production systems.\n>\n")
              .append("> Happy to share any additional context. Thank you for your time!\n\n");
        } else if (lower.contains("interview") || lower.contains("prep")) {
            sb.append("**Focused Interview Preparation Plan:**\n")
              .append("1. **First 15 min:** Prepare a crisp 90-second pitch connecting your most impactful project to the company's domain.\n")
              .append("2. **System Design:** Practice walking through requirements, API contracts, data model, scaling bottlenecks, and observability.\n")
              .append("3. **Behavioral (STAR):** Prepare 3 stories covering conflict resolution, ownership under ambiguity, and a technical trade-off.\n\n");
        } else if (lower.contains("resume") || lower.contains("skill")) {
            sb.append("**High-Impact Resume Optimization Checklist:**\n")
              .append("- Lead every bullet with an **action verb + scope + measurable outcome** (e.g., *Reduced p95 API latency by 42%*).\n")
              .append("- Keep your top 6–8 core technologies immediately visible in the skills header.\n")
              .append("- Use **Resume Lab** & **Job Match** to compare your primary resume against each target job description before applying.\n\n");
        } else {
            sb.append("**Pipeline Strategy & Next Steps:**\n")
              .append("- Prioritize **High/Urgent** applications that have been in `Applied` or `Under Review` for 7+ days with a polite follow-up.\n")
              .append("- Pair each new application with your best-matching resume version in **Resume Lab**.\n")
              .append("- Review pending detections in **Email Intelligence** so interviews and assessments stay synced to your calendar.\n\n");
        }
        sb.append("**Your Current Jobolio Snapshot:**\n").append(userContextSummary)
          .append(geminiClient.isConfigured()
              ? "\n\n_Gemini API is temporarily busy (high demand); showing Jobolio local coach response._"
              : "\n\n_Tip: Set `GEMINI_API_KEY` in your backend environment to enable live Gemini conversational reasoning._");
        return sb.toString();
    }

    public InterviewDebriefResult extractInterviewDebrief(
        String companyName,
        String jobTitle,
        String interviewType,
        String transcriptOrNotes
    ) {
        String systemPrompt = """
            You are Jobolio Interview Memory Bank. Analyze the candidate's raw post-interview voice brain-dump or interview transcript.
            Extract structured reflection fields and return ONLY JSON with keys:
            questionsAsked (concise summary/list of the interview questions asked),
            weakTopics (array of 1 to 6 concise topic names where the candidate struggled, forgot, or hesitated — e.g. "SQL Indexing", "Java Concurrency"),
            selfRating (integer 1 to 5 estimating candidate confidence/performance based on their notes),
            reflectionSummary (1-2 sentence actionable takeaway of what to revise before the next interview).
            """;

        String userPrompt = "Company: " + safe(companyName)
            + "\nRole: " + safe(jobTitle)
            + "\nRound Type: " + safe(interviewType)
            + "\n\nTranscript / Voice Brain-Dump:\n" + truncate(safe(transcriptOrNotes), 7000);

        Optional<JsonNode> aiOpt = geminiClient.generateJson(systemPrompt, userPrompt);
        if (aiOpt.isPresent()) {
            try {
                JsonNode n = aiOpt.get();
                int rating = Math.max(1, Math.min(5, n.path("selfRating").asInt(3)));
                return new InterviewDebriefResult(
                    n.path("questionsAsked").asText("").trim(),
                    readStringList(n.get("weakTopics")),
                    rating,
                    n.path("reflectionSummary").asText("").trim(),
                    "gemini:" + geminiClient.getModelName()
                );
            } catch (Exception ignored) {
                // fall back to deterministic extraction
            }
        }

        return heuristicDebriefExtraction(transcriptOrNotes);
    }

    private InterviewDebriefResult heuristicDebriefExtraction(String raw) {
        String text = safe(raw).trim();
        String[] sentences = text.split("(?<=[.!?\\n])\\s+");

        List<String> questions = new ArrayList<>();
        Set<String> weakTopics = new LinkedHashSet<>();
        List<String> weakCues = List.of(
            "forgot", "struggled", "stuck", "missed", "weak", "confused",
            "couldn't", "could not", "did not know", "didn't know", "blanked",
            "hard", "unsure", "mistake", "hesitated", "face a problem",
            "facing problem", "facing a problem", "not able", "unable to", "trouble", "difficult"
        );
        List<String> topicKeywords = List.of(
            "SQL Indexing", "Database Locking", "System Design", "Caching", "Load Balancing",
            "Java Concurrency", "Multithreading", "HashMap Internals", "JVM Memory",
            "REST API", "GraphQL", "Microservices", "Kafka", "Redis", "Docker", "Kubernetes",
            "Dynamic Programming", "Graphs", "Trees", "Binary Search", "Time Complexity",
            "React Hooks", "State Management", "TypeScript", "Behavioral STAR", "Authentication",
            "DBMS", "MySQL", "Primary Key", "Foreign Key", "Data Structures", "OOP",
            "Operating Systems", "Computer Networks"
        );

        for (String sentence : sentences) {
            String s = sentence.trim();
            if (s.isEmpty()) continue;
            String lower = s.toLowerCase(Locale.ROOT);

            if (s.endsWith("?") || lower.contains("asked") || lower.contains("question") || lower.startsWith("interviewer:") || lower.contains("difference between")) {
                questions.add(s);
            }
            boolean hasWeakCue = weakCues.stream().anyMatch(lower::contains);
            if (hasWeakCue) {
                for (String skill : skillExtractor.extractSkills(s)) {
                    weakTopics.add(skill);
                }
                for (String kw : topicKeywords) {
                    if (lower.contains(kw.toLowerCase(Locale.ROOT))) {
                        weakTopics.add(kw);
                    }
                }
                if (lower.contains("index")) weakTopics.add("SQL Indexing");
                if (lower.contains("b-tree") || lower.contains("btree")) weakTopics.add("B-Tree Indexing");
                if (lower.contains("thread") || lower.contains("concurren")) weakTopics.add("Concurrency");
                if (lower.contains("cache")) weakTopics.add("Caching");
                if (lower.contains("lock") || lower.contains("deadlock")) weakTopics.add("Database Locking");
                if (lower.contains("complexity") || lower.contains("big o")) weakTopics.add("Time Complexity");
                if (lower.contains("primary key") || lower.contains("foreign key")) weakTopics.add("Primary & Foreign Keys");
                if (lower.contains("data structure")) weakTopics.add("Data Structures");
            }
        }

        if (weakTopics.isEmpty()) {
            for (String skill : skillExtractor.extractSkills(text)) {
                if (weakTopics.size() < 3) weakTopics.add(skill);
            }
        }

        String lowerAll = text.toLowerCase(Locale.ROOT);
        long weakHits = weakCues.stream().filter(lowerAll::contains).count();
        long strongHits = List.of("nailed", "great", "good", "well", "smooth", "solved", "confident", "easy").stream()
            .filter(lowerAll::contains).count();
        int rating = (int) Math.max(1, Math.min(5, 4 - weakHits + (strongHits > 0 ? 1 : 0)));

        String questionsSummary = questions.isEmpty()
            ? truncate(text, 400)
            : String.join("\n", questions.stream().limit(6).toList());

        List<String> topicList = new ArrayList<>(weakTopics);
        String summary = topicList.isEmpty()
            ? "Captured post-interview notes; review key questions and prepare concise examples for your next round."
            : "Focus revision on " + String.join(", ", topicList.subList(0, Math.min(4, topicList.size()))) + " before your next interview.";

        return new InterviewDebriefResult(questionsSummary, topicList, rating, summary, "heuristic-fallback");
    }

    private String extractCompany(String senderEmail, String senderName, String subject, String body) {
        Matcher m = Pattern.compile("(?:at|from|with)\\s+([A-Z][A-Za-z0-9&.\\- ]{1,35})").matcher(safe(subject));
        if (m.find()) {
            return m.group(1).trim();
        }
        if (senderEmail != null && senderEmail.contains("@")) {
            String domain = senderEmail.substring(senderEmail.indexOf('@') + 1).toLowerCase(Locale.ROOT);
            String[] parts = domain.split("\\.");
            if (parts.length >= 2 && !Set.of("gmail", "yahoo", "outlook", "greenhouse", "lever", "ashbyhq", "workday", "smartrecruiters").contains(parts[0])) {
                return capitalize(parts[0]);
            }
        }
        if (senderName != null && !senderName.isBlank()) {
            return senderName.replaceAll("(?i)\\b(recruiting|talent|careers|hr|team)\\b", "").trim();
        }
        return null;
    }

    private String extractJobTitle(String subject, String body) {
        Matcher m = Pattern.compile("(?:for|position|role)[:\\s\\-]+([A-Z][A-Za-z0-9/\\-&, ]{3,55})").matcher(safe(subject));
        if (m.find()) {
            return m.group(1).trim();
        }
        Matcher bodyM = Pattern.compile("(?i)(?:role|position)\\s+(?:of|for)\\s+([A-Z][A-Za-z0-9/\\-& ]{3,55})").matcher(safe(body));
        if (bodyM.find()) {
            return bodyM.group(1).trim();
        }
        return null;
    }

    private List<String> extractLinks(String body) {
        if (body == null) return List.of();
        List<String> links = new ArrayList<>();
        Matcher m = Pattern.compile("https?://[^\\s<>\"')]+").matcher(body);
        while (m.find() && links.size() < 5) {
            links.add(m.group());
        }
        return links;
    }

    private LocalDate extractFirstDate(String text) {
        if (text == null) return null;
        Matcher iso = Pattern.compile("\\b(20\\d{2}-\\d{2}-\\d{2})\\b").matcher(text);
        if (iso.find()) {
            return parseDate(iso.group(1));
        }
        return null;
    }

    private String extractFirstTime(String text) {
        if (text == null) return null;
        Matcher m = Pattern.compile("\\b(\\d{1,2}:\\d{2}\\s?(?:AM|PM|am|pm)(?:\\s?[A-Z]{2,4})?)\\b").matcher(text);
        return m.find() ? m.group(1) : null;
    }

    private int countMatches(String text, String regex) {
        if (text == null) return 0;
        Matcher m = Pattern.compile(regex).matcher(text);
        int count = 0;
        while (m.find()) count++;
        return count;
    }

    private List<String> readStringList(JsonNode node) {
        if (node == null || !node.isArray()) return List.of();
        List<String> list = new ArrayList<>();
        node.forEach(item -> {
            if (!item.asText().isBlank()) list.add(item.asText());
        });
        return list;
    }

    private String textOrNull(JsonNode node, String field) {
        JsonNode child = node.get(field);
        if (child == null || child.isNull() || child.asText().isBlank() || "null".equalsIgnoreCase(child.asText())) {
            return null;
        }
        return child.asText().trim();
    }

    private LocalDate parseDate(String val) {
        if (val == null || val.isBlank()) return null;
        try {
            return LocalDate.parse(val.trim());
        } catch (Exception e) {
            return null;
        }
    }

    private String capitalize(String s) {
        if (s == null || s.isEmpty()) return s;
        return Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }

    private String safe(String s) { return s == null ? "" : s; }
    private String truncate(String s, int max) { return s.length() <= max ? s : s.substring(0, max); }
}
