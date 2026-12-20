-- Jobolio Initial Relational Schema (MySQL 8.0+)

CREATE TABLE users (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    email VARCHAR(255) NOT NULL,
    password_hash VARCHAR(255) NOT NULL,
    full_name VARCHAR(150) NOT NULL,
    role VARCHAR(30) NOT NULL DEFAULT 'USER',
    is_demo_user BOOLEAN NOT NULL DEFAULT FALSE,
    email_verified BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uk_users_email UNIQUE (email)
);

CREATE TABLE password_reset_tokens (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id BIGINT NOT NULL,
    token_hash VARCHAR(255) NOT NULL,
    expires_at TIMESTAMP NOT NULL,
    used_at TIMESTAMP NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uk_reset_token_hash UNIQUE (token_hash),
    CONSTRAINT fk_reset_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE
);

CREATE TABLE user_profiles (
    user_id BIGINT PRIMARY KEY,
    headline VARCHAR(200),
    phone VARCHAR(40),
    location VARCHAR(150),
    current_title VARCHAR(150),
    target_roles VARCHAR(500),
    experience_years INT,
    linkedin_url VARCHAR(500),
    portfolio_url VARCHAR(500),
    github_url VARCHAR(500),
    summary TEXT,
    avatar_url VARCHAR(500),
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_profile_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE
);

CREATE TABLE user_preferences (
    user_id BIGINT PRIMARY KEY,
    theme VARCHAR(20) NOT NULL DEFAULT 'system',
    auto_apply_email_status BOOLEAN NOT NULL DEFAULT FALSE,
    email_notifications BOOLEAN NOT NULL DEFAULT TRUE,
    interview_reminders BOOLEAN NOT NULL DEFAULT TRUE,
    assessment_reminders BOOLEAN NOT NULL DEFAULT TRUE,
    followup_reminders BOOLEAN NOT NULL DEFAULT TRUE,
    daily_digest BOOLEAN NOT NULL DEFAULT FALSE,
    ai_provider VARCHAR(40) NOT NULL DEFAULT 'gemini',
    timezone VARCHAR(64) NOT NULL DEFAULT 'UTC',
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_pref_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE
);

CREATE TABLE companies (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id BIGINT NOT NULL,
    name VARCHAR(200) NOT NULL,
    normalized_name VARCHAR(200) NOT NULL,
    website VARCHAR(500),
    industry VARCHAR(120),
    location VARCHAR(150),
    size_range VARCHAR(80),
    notes TEXT,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_company_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE,
    CONSTRAINT uk_company_user_norm UNIQUE (user_id, normalized_name)
);

CREATE INDEX idx_companies_user ON companies(user_id);

CREATE TABLE resumes (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id BIGINT NOT NULL,
    version_name VARCHAR(150) NOT NULL,
    category VARCHAR(100) NOT NULL DEFAULT 'General',
    original_filename VARCHAR(255) NOT NULL,
    stored_filename VARCHAR(255) NOT NULL,
    content_type VARCHAR(120) NOT NULL,
    file_size_bytes BIGINT NOT NULL,
    extracted_text LONGTEXT,
    extracted_skills_json TEXT,
    ai_summary TEXT,
    is_primary BOOLEAN NOT NULL DEFAULT FALSE,
    is_demo BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_resume_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE
);

CREATE INDEX idx_resumes_user ON resumes(user_id);

CREATE TABLE applications (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id BIGINT NOT NULL,
    company_id BIGINT NULL,
    resume_id BIGINT NULL,
    company_name VARCHAR(200) NOT NULL,
    job_title VARCHAR(200) NOT NULL,
    job_description LONGTEXT,
    company_website VARCHAR(500),
    job_posting_url VARCHAR(1000),
    job_source VARCHAR(80) NOT NULL DEFAULT 'LinkedIn',
    location VARCHAR(150),
    work_mode VARCHAR(40) NOT NULL DEFAULT 'HYBRID',
    employment_type VARCHAR(40) NOT NULL DEFAULT 'FULL_TIME',
    salary_range VARCHAR(120),
    date_applied DATE NULL,
    status VARCHAR(40) NOT NULL DEFAULT 'APPLIED',
    recruiter_name VARCHAR(150),
    recruiter_email VARCHAR(255),
    priority VARCHAR(20) NOT NULL DEFAULT 'MEDIUM',
    next_followup_date DATE NULL,
    source_job_id BIGINT NULL,
    is_demo BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_app_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE,
    CONSTRAINT fk_app_company FOREIGN KEY (company_id) REFERENCES companies(id) ON DELETE SET NULL,
    CONSTRAINT fk_app_resume FOREIGN KEY (resume_id) REFERENCES resumes(id) ON DELETE SET NULL
);

CREATE INDEX idx_app_user_status ON applications(user_id, status);
CREATE INDEX idx_app_user_date ON applications(user_id, date_applied);
CREATE INDEX idx_app_user_company ON applications(user_id, company_name);
CREATE INDEX idx_app_user_source ON applications(user_id, job_source);

CREATE TABLE application_events (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    application_id BIGINT NOT NULL,
    user_id BIGINT NOT NULL,
    event_type VARCHAR(50) NOT NULL,
    title VARCHAR(200) NOT NULL,
    description TEXT,
    event_timestamp TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    metadata_json TEXT,
    is_auto_generated BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_event_app FOREIGN KEY (application_id) REFERENCES applications(id) ON DELETE CASCADE,
    CONSTRAINT fk_event_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE
);

CREATE INDEX idx_events_app_time ON application_events(application_id, event_timestamp);

CREATE TABLE application_notes (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    application_id BIGINT NOT NULL,
    user_id BIGINT NOT NULL,
    content TEXT NOT NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_note_app FOREIGN KEY (application_id) REFERENCES applications(id) ON DELETE CASCADE,
    CONSTRAINT fk_note_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE
);

CREATE INDEX idx_notes_app ON application_notes(application_id);

CREATE TABLE tags (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id BIGINT NOT NULL,
    name VARCHAR(60) NOT NULL,
    color VARCHAR(30) NOT NULL DEFAULT 'slate',
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_tag_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE,
    CONSTRAINT uk_tag_user_name UNIQUE (user_id, name)
);

CREATE TABLE application_tags (
    application_id BIGINT NOT NULL,
    tag_id BIGINT NOT NULL,
    PRIMARY KEY (application_id, tag_id),
    CONSTRAINT fk_apptag_app FOREIGN KEY (application_id) REFERENCES applications(id) ON DELETE CASCADE,
    CONSTRAINT fk_apptag_tag FOREIGN KEY (tag_id) REFERENCES tags(id) ON DELETE CASCADE
);

CREATE TABLE jobs (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id BIGINT NOT NULL,
    external_id VARCHAR(255),
    source VARCHAR(80) NOT NULL DEFAULT 'MANUAL',
    company_name VARCHAR(200) NOT NULL,
    title VARCHAR(200) NOT NULL,
    location VARCHAR(150),
    work_mode VARCHAR(40) NOT NULL DEFAULT 'HYBRID',
    employment_type VARCHAR(40) NOT NULL DEFAULT 'FULL_TIME',
    experience_level VARCHAR(60),
    salary_range VARCHAR(120),
    job_url VARCHAR(1000),
    description LONGTEXT,
    skills_json TEXT,
    posted_at DATE NULL,
    is_demo BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_job_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE
);

CREATE INDEX idx_jobs_user ON jobs(user_id);

CREATE TABLE saved_jobs (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id BIGINT NOT NULL,
    job_id BIGINT NOT NULL,
    status VARCHAR(40) NOT NULL DEFAULT 'SAVED',
    notes TEXT,
    applied_application_id BIGINT NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_saved_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE,
    CONSTRAINT fk_saved_job FOREIGN KEY (job_id) REFERENCES jobs(id) ON DELETE CASCADE,
    CONSTRAINT fk_saved_app FOREIGN KEY (applied_application_id) REFERENCES applications(id) ON DELETE SET NULL,
    CONSTRAINT uk_saved_user_job UNIQUE (user_id, job_id)
);

CREATE TABLE job_matches (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id BIGINT NOT NULL,
    resume_id BIGINT NULL,
    application_id BIGINT NULL,
    job_id BIGINT NULL,
    job_title VARCHAR(200) NOT NULL,
    company_name VARCHAR(200),
    job_description LONGTEXT NOT NULL,
    match_score INT NOT NULL,
    matched_skills_json TEXT,
    missing_skills_json TEXT,
    relevant_experience_json TEXT,
    recommendations_json TEXT,
    resume_suggestions_json TEXT,
    interview_topics_json TEXT,
    explanation TEXT,
    provider_used VARCHAR(50) NOT NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_match_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE,
    CONSTRAINT fk_match_resume FOREIGN KEY (resume_id) REFERENCES resumes(id) ON DELETE SET NULL,
    CONSTRAINT fk_match_app FOREIGN KEY (application_id) REFERENCES applications(id) ON DELETE SET NULL,
    CONSTRAINT fk_match_job FOREIGN KEY (job_id) REFERENCES jobs(id) ON DELETE SET NULL
);

CREATE INDEX idx_matches_user ON job_matches(user_id);

CREATE TABLE email_integrations (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id BIGINT NOT NULL,
    provider VARCHAR(40) NOT NULL DEFAULT 'GMAIL',
    email_address VARCHAR(255),
    encrypted_access_token TEXT,
    encrypted_refresh_token TEXT,
    token_expires_at TIMESTAMP NULL,
    scopes VARCHAR(500),
    last_history_id VARCHAR(120),
    sync_status VARCHAR(40) NOT NULL DEFAULT 'DISCONNECTED',
    last_synced_at TIMESTAMP NULL,
    last_error TEXT,
    connected_at TIMESTAMP NULL,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_email_int_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE,
    CONSTRAINT uk_email_int_user_provider UNIQUE (user_id, provider)
);

CREATE TABLE processed_emails (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id BIGINT NOT NULL,
    integration_id BIGINT NULL,
    external_message_id VARCHAR(255) NOT NULL,
    thread_id VARCHAR(255),
    sender_email VARCHAR(255) NOT NULL,
    sender_name VARCHAR(200),
    subject VARCHAR(500) NOT NULL,
    snippet TEXT,
    received_at TIMESTAMP NOT NULL,
    is_job_related BOOLEAN NOT NULL DEFAULT TRUE,
    is_demo BOOLEAN NOT NULL DEFAULT FALSE,
    processing_status VARCHAR(40) NOT NULL DEFAULT 'PROCESSED',
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_proc_email_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE,
    CONSTRAINT fk_proc_email_int FOREIGN KEY (integration_id) REFERENCES email_integrations(id) ON DELETE SET NULL,
    CONSTRAINT uk_proc_email_msg UNIQUE (user_id, external_message_id)
);

CREATE INDEX idx_proc_email_user_received ON processed_emails(user_id, received_at);

CREATE TABLE email_analysis (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    processed_email_id BIGINT NOT NULL,
    user_id BIGINT NOT NULL,
    classification VARCHAR(60) NOT NULL,
    confidence_score DECIMAL(5,2) NOT NULL,
    extracted_company VARCHAR(200),
    extracted_job_title VARCHAR(200),
    extracted_candidate_name VARCHAR(150),
    extracted_recruiter_name VARCHAR(150),
    extracted_recruiter_email VARCHAR(255),
    extracted_event_type VARCHAR(60),
    extracted_status VARCHAR(40),
    extracted_interview_date DATE NULL,
    extracted_interview_time VARCHAR(40),
    extracted_assessment_deadline DATE NULL,
    extracted_offer_details TEXT,
    extracted_links_json TEXT,
    important_notes TEXT,
    raw_ai_json LONGTEXT,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_analysis_email FOREIGN KEY (processed_email_id) REFERENCES processed_emails(id) ON DELETE CASCADE,
    CONSTRAINT fk_analysis_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE,
    CONSTRAINT uk_analysis_email UNIQUE (processed_email_id)
);

CREATE TABLE email_suggestions (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    processed_email_id BIGINT NOT NULL,
    email_analysis_id BIGINT NOT NULL,
    user_id BIGINT NOT NULL,
    suggested_application_id BIGINT NULL,
    suggested_action VARCHAR(50) NOT NULL,
    suggested_status VARCHAR(40),
    match_confidence DECIMAL(5,2) NOT NULL,
    match_reason TEXT,
    approval_status VARCHAR(30) NOT NULL DEFAULT 'PENDING',
    reviewed_at TIMESTAMP NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_sugg_email FOREIGN KEY (processed_email_id) REFERENCES processed_emails(id) ON DELETE CASCADE,
    CONSTRAINT fk_sugg_analysis FOREIGN KEY (email_analysis_id) REFERENCES email_analysis(id) ON DELETE CASCADE,
    CONSTRAINT fk_sugg_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE,
    CONSTRAINT fk_sugg_app FOREIGN KEY (suggested_application_id) REFERENCES applications(id) ON DELETE SET NULL
);

CREATE INDEX idx_sugg_user_status ON email_suggestions(user_id, approval_status);

CREATE TABLE interviews (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id BIGINT NOT NULL,
    application_id BIGINT NULL,
    company_name VARCHAR(200) NOT NULL,
    job_title VARCHAR(200) NOT NULL,
    interview_type VARCHAR(40) NOT NULL DEFAULT 'TECHNICAL',
    round_name VARCHAR(120),
    interview_date DATE NOT NULL,
    interview_time TIME NULL,
    duration_minutes INT NOT NULL DEFAULT 60,
    meeting_link VARCHAR(1000),
    recruiter_name VARCHAR(150),
    recruiter_email VARCHAR(255),
    prep_notes TEXT,
    interview_notes TEXT,
    outcome VARCHAR(40) NOT NULL DEFAULT 'SCHEDULED',
    reminder_minutes_before INT NOT NULL DEFAULT 60,
    is_demo BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_int_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE,
    CONSTRAINT fk_int_app FOREIGN KEY (application_id) REFERENCES applications(id) ON DELETE SET NULL
);

CREATE INDEX idx_int_user_date ON interviews(user_id, interview_date);

CREATE TABLE reminders (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id BIGINT NOT NULL,
    application_id BIGINT NULL,
    title VARCHAR(200) NOT NULL,
    description TEXT,
    reminder_type VARCHAR(40) NOT NULL DEFAULT 'FOLLOW_UP',
    due_at TIMESTAMP NOT NULL,
    completed BOOLEAN NOT NULL DEFAULT FALSE,
    completed_at TIMESTAMP NULL,
    is_demo BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_rem_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE,
    CONSTRAINT fk_rem_app FOREIGN KEY (application_id) REFERENCES applications(id) ON DELETE CASCADE
);

CREATE INDEX idx_rem_user_due ON reminders(user_id, due_at);

CREATE TABLE notifications (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id BIGINT NOT NULL,
    type VARCHAR(50) NOT NULL,
    title VARCHAR(200) NOT NULL,
    message TEXT NOT NULL,
    link_url VARCHAR(500),
    is_read BOOLEAN NOT NULL DEFAULT FALSE,
    read_at TIMESTAMP NULL,
    is_demo BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_notif_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE
);

CREATE INDEX idx_notif_user_read ON notifications(user_id, is_read);

CREATE TABLE career_assistant_conversations (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id BIGINT NOT NULL,
    title VARCHAR(200) NOT NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_ca_conv_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE
);

CREATE INDEX idx_ca_conv_user ON career_assistant_conversations(user_id);

CREATE TABLE career_assistant_messages (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    conversation_id BIGINT NOT NULL,
    user_id BIGINT NOT NULL,
    role VARCHAR(20) NOT NULL,
    content LONGTEXT NOT NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_ca_msg_conv FOREIGN KEY (conversation_id) REFERENCES career_assistant_conversations(id) ON DELETE CASCADE,
    CONSTRAINT fk_ca_msg_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE
);

CREATE INDEX idx_ca_msg_conv ON career_assistant_messages(conversation_id);
