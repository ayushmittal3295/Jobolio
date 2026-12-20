package com.jobolio.email;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "processed_emails")
public class ProcessedEmail {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(name = "integration_id")
    private Long integrationId;

    @Column(name = "external_message_id", nullable = false, length = 255)
    private String externalMessageId;

    @Column(name = "thread_id", length = 255)
    private String threadId;

    @Column(name = "sender_email", nullable = false, length = 255)
    private String senderEmail;

    @Column(name = "sender_name", length = 200)
    private String senderName;

    @Column(nullable = false, length = 500)
    private String subject;

    @Column(columnDefinition = "TEXT")
    private String snippet;

    @Column(name = "received_at", nullable = false)
    private Instant receivedAt;

    @Column(name = "is_job_related", nullable = false)
    private boolean jobRelated = true;

    @Column(name = "is_demo", nullable = false)
    private boolean demo = false;

    @Column(name = "processing_status", nullable = false, length = 40)
    private String processingStatus = "PROCESSED";

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Long getUserId() { return userId; }
    public void setUserId(Long userId) { this.userId = userId; }
    public Long getIntegrationId() { return integrationId; }
    public void setIntegrationId(Long integrationId) { this.integrationId = integrationId; }
    public String getExternalMessageId() { return externalMessageId; }
    public void setExternalMessageId(String externalMessageId) { this.externalMessageId = externalMessageId; }
    public String getThreadId() { return threadId; }
    public void setThreadId(String threadId) { this.threadId = threadId; }
    public String getSenderEmail() { return senderEmail; }
    public void setSenderEmail(String senderEmail) { this.senderEmail = senderEmail; }
    public String getSenderName() { return senderName; }
    public void setSenderName(String senderName) { this.senderName = senderName; }
    public String getSubject() { return subject; }
    public void setSubject(String subject) { this.subject = subject; }
    public String getSnippet() { return snippet; }
    public void setSnippet(String snippet) { this.snippet = snippet; }
    public Instant getReceivedAt() { return receivedAt; }
    public void setReceivedAt(Instant receivedAt) { this.receivedAt = receivedAt; }
    public boolean isJobRelated() { return jobRelated; }
    public void setJobRelated(boolean jobRelated) { this.jobRelated = jobRelated; }
    public boolean isDemo() { return demo; }
    public void setDemo(boolean demo) { this.demo = demo; }
    public String getProcessingStatus() { return processingStatus; }
    public void setProcessingStatus(String processingStatus) { this.processingStatus = processingStatus; }
    public Instant getCreatedAt() { return createdAt; }
}
