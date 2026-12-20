package com.jobolio.email;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(name = "email_suggestions")
public class EmailSuggestion {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "processed_email_id", nullable = false)
    private Long processedEmailId;

    @Column(name = "email_analysis_id", nullable = false)
    private Long emailAnalysisId;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(name = "suggested_application_id")
    private Long suggestedApplicationId;

    @Column(name = "suggested_action", nullable = false, length = 50)
    private String suggestedAction;

    @Column(name = "suggested_status", length = 40)
    private String suggestedStatus;

    @Column(name = "match_confidence", nullable = false, precision = 5, scale = 2)
    private BigDecimal matchConfidence;

    @Column(name = "match_reason", columnDefinition = "TEXT")
    private String matchReason;

    @Column(name = "approval_status", nullable = false, length = 30)
    private String approvalStatus = "PENDING";

    @Column(name = "reviewed_at")
    private Instant reviewedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Long getProcessedEmailId() { return processedEmailId; }
    public void setProcessedEmailId(Long processedEmailId) { this.processedEmailId = processedEmailId; }
    public Long getEmailAnalysisId() { return emailAnalysisId; }
    public void setEmailAnalysisId(Long emailAnalysisId) { this.emailAnalysisId = emailAnalysisId; }
    public Long getUserId() { return userId; }
    public void setUserId(Long userId) { this.userId = userId; }
    public Long getSuggestedApplicationId() { return suggestedApplicationId; }
    public void setSuggestedApplicationId(Long suggestedApplicationId) { this.suggestedApplicationId = suggestedApplicationId; }
    public String getSuggestedAction() { return suggestedAction; }
    public void setSuggestedAction(String suggestedAction) { this.suggestedAction = suggestedAction; }
    public String getSuggestedStatus() { return suggestedStatus; }
    public void setSuggestedStatus(String suggestedStatus) { this.suggestedStatus = suggestedStatus; }
    public BigDecimal getMatchConfidence() { return matchConfidence; }
    public void setMatchConfidence(BigDecimal matchConfidence) { this.matchConfidence = matchConfidence; }
    public String getMatchReason() { return matchReason; }
    public void setMatchReason(String matchReason) { this.matchReason = matchReason; }
    public String getApprovalStatus() { return approvalStatus; }
    public void setApprovalStatus(String approvalStatus) { this.approvalStatus = approvalStatus; }
    public Instant getReviewedAt() { return reviewedAt; }
    public void setReviewedAt(Instant reviewedAt) { this.reviewedAt = reviewedAt; }
    public Instant getCreatedAt() { return createdAt; }
}
