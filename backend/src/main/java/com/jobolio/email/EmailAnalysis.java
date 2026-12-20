package com.jobolio.email;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

@Entity
@Table(name = "email_analysis")
public class EmailAnalysis {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "processed_email_id", nullable = false, unique = true)
    private Long processedEmailId;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(nullable = false, length = 60)
    private String classification;

    @Column(name = "confidence_score", nullable = false, precision = 5, scale = 2)
    private BigDecimal confidenceScore;

    @Column(name = "extracted_company", length = 200)
    private String extractedCompany;

    @Column(name = "extracted_job_title", length = 200)
    private String extractedJobTitle;

    @Column(name = "extracted_candidate_name", length = 150)
    private String extractedCandidateName;

    @Column(name = "extracted_recruiter_name", length = 150)
    private String extractedRecruiterName;

    @Column(name = "extracted_recruiter_email", length = 255)
    private String extractedRecruiterEmail;

    @Column(name = "extracted_event_type", length = 60)
    private String extractedEventType;

    @Column(name = "extracted_status", length = 40)
    private String extractedStatus;

    @Column(name = "extracted_interview_date")
    private LocalDate extractedInterviewDate;

    @Column(name = "extracted_interview_time", length = 40)
    private String extractedInterviewTime;

    @Column(name = "extracted_assessment_deadline")
    private LocalDate extractedAssessmentDeadline;

    @Column(name = "extracted_offer_details", columnDefinition = "TEXT")
    private String extractedOfferDetails;

    @Column(name = "extracted_links_json", columnDefinition = "TEXT")
    private String extractedLinksJson;

    @Column(name = "important_notes", columnDefinition = "TEXT")
    private String importantNotes;

    @Column(name = "raw_ai_json", columnDefinition = "LONGTEXT")
    private String rawAiJson;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Long getProcessedEmailId() { return processedEmailId; }
    public void setProcessedEmailId(Long processedEmailId) { this.processedEmailId = processedEmailId; }
    public Long getUserId() { return userId; }
    public void setUserId(Long userId) { this.userId = userId; }
    public String getClassification() { return classification; }
    public void setClassification(String classification) { this.classification = classification; }
    public BigDecimal getConfidenceScore() { return confidenceScore; }
    public void setConfidenceScore(BigDecimal confidenceScore) { this.confidenceScore = confidenceScore; }
    public String getExtractedCompany() { return extractedCompany; }
    public void setExtractedCompany(String extractedCompany) { this.extractedCompany = extractedCompany; }
    public String getExtractedJobTitle() { return extractedJobTitle; }
    public void setExtractedJobTitle(String extractedJobTitle) { this.extractedJobTitle = extractedJobTitle; }
    public String getExtractedCandidateName() { return extractedCandidateName; }
    public void setExtractedCandidateName(String extractedCandidateName) { this.extractedCandidateName = extractedCandidateName; }
    public String getExtractedRecruiterName() { return extractedRecruiterName; }
    public void setExtractedRecruiterName(String extractedRecruiterName) { this.extractedRecruiterName = extractedRecruiterName; }
    public String getExtractedRecruiterEmail() { return extractedRecruiterEmail; }
    public void setExtractedRecruiterEmail(String extractedRecruiterEmail) { this.extractedRecruiterEmail = extractedRecruiterEmail; }
    public String getExtractedEventType() { return extractedEventType; }
    public void setExtractedEventType(String extractedEventType) { this.extractedEventType = extractedEventType; }
    public String getExtractedStatus() { return extractedStatus; }
    public void setExtractedStatus(String extractedStatus) { this.extractedStatus = extractedStatus; }
    public LocalDate getExtractedInterviewDate() { return extractedInterviewDate; }
    public void setExtractedInterviewDate(LocalDate extractedInterviewDate) { this.extractedInterviewDate = extractedInterviewDate; }
    public String getExtractedInterviewTime() { return extractedInterviewTime; }
    public void setExtractedInterviewTime(String extractedInterviewTime) { this.extractedInterviewTime = extractedInterviewTime; }
    public LocalDate getExtractedAssessmentDeadline() { return extractedAssessmentDeadline; }
    public void setExtractedAssessmentDeadline(LocalDate extractedAssessmentDeadline) { this.extractedAssessmentDeadline = extractedAssessmentDeadline; }
    public String getExtractedOfferDetails() { return extractedOfferDetails; }
    public void setExtractedOfferDetails(String extractedOfferDetails) { this.extractedOfferDetails = extractedOfferDetails; }
    public String getExtractedLinksJson() { return extractedLinksJson; }
    public void setExtractedLinksJson(String extractedLinksJson) { this.extractedLinksJson = extractedLinksJson; }
    public String getImportantNotes() { return importantNotes; }
    public void setImportantNotes(String importantNotes) { this.importantNotes = importantNotes; }
    public String getRawAiJson() { return rawAiJson; }
    public void setRawAiJson(String rawAiJson) { this.rawAiJson = rawAiJson; }
    public Instant getCreatedAt() { return createdAt; }
}
