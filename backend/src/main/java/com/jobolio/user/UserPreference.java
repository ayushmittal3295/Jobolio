package com.jobolio.user;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "user_preferences")
public class UserPreference {
    @Id
    @Column(name = "user_id")
    private Long userId;

    @Column(nullable = false, length = 20)
    private String theme = "system";

    @Column(name = "auto_apply_email_status", nullable = false)
    private boolean autoApplyEmailStatus = false;

    @Column(name = "email_notifications", nullable = false)
    private boolean emailNotifications = true;

    @Column(name = "interview_reminders", nullable = false)
    private boolean interviewReminders = true;

    @Column(name = "assessment_reminders", nullable = false)
    private boolean assessmentReminders = true;

    @Column(name = "followup_reminders", nullable = false)
    private boolean followupReminders = true;

    @Column(name = "daily_digest", nullable = false)
    private boolean dailyDigest = false;

    @Column(name = "ai_provider", nullable = false, length = 40)
    private String aiProvider = "gemini";

    @Column(nullable = false, length = 64)
    private String timezone = "UTC";

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt = Instant.now();

    @PreUpdate
    public void preUpdate() {
        this.updatedAt = Instant.now();
    }

    public Long getUserId() { return userId; }
    public void setUserId(Long userId) { this.userId = userId; }
    public String getTheme() { return theme; }
    public void setTheme(String theme) { this.theme = theme; }
    public boolean isAutoApplyEmailStatus() { return autoApplyEmailStatus; }
    public void setAutoApplyEmailStatus(boolean autoApplyEmailStatus) { this.autoApplyEmailStatus = autoApplyEmailStatus; }
    public boolean isEmailNotifications() { return emailNotifications; }
    public void setEmailNotifications(boolean emailNotifications) { this.emailNotifications = emailNotifications; }
    public boolean isInterviewReminders() { return interviewReminders; }
    public void setInterviewReminders(boolean interviewReminders) { this.interviewReminders = interviewReminders; }
    public boolean isAssessmentReminders() { return assessmentReminders; }
    public void setAssessmentReminders(boolean assessmentReminders) { this.assessmentReminders = assessmentReminders; }
    public boolean isFollowupReminders() { return followupReminders; }
    public void setFollowupReminders(boolean followupReminders) { this.followupReminders = followupReminders; }
    public boolean isDailyDigest() { return dailyDigest; }
    public void setDailyDigest(boolean dailyDigest) { this.dailyDigest = dailyDigest; }
    public String getAiProvider() { return aiProvider; }
    public void setAiProvider(String aiProvider) { this.aiProvider = aiProvider; }
    public String getTimezone() { return timezone; }
    public void setTimezone(String timezone) { this.timezone = timezone; }
    public Instant getUpdatedAt() { return updatedAt; }
}
