# Jobolio

> **Your entire job hunt. One dashboard.**

Jobolio is an AI-powered job application management and interview intelligence platform built with **React + TypeScript + Tailwind CSS**, **Spring Boot + Java + MySQL + Flyway**, a **Chrome/Edge MV3 Extension**, and a **Pure-ML Job Trust Guard**, featuring **Gmail OAuth 2.0 Email Intelligence**, **Google Gemini AI analysis**, **Interview Memory Bank (Voice Debrief)**, **Offline-First Extension Sync Queue**, **Resume Lab (PDF extraction & skill matching)**, **Application Tracking**, **Calendar**, and **Career Assistant**.

---

## Key Engineering Highlights

- **Pure-ML Job Trust Guard (`98.01%` Test Accuracy, `0.9905` ROC-AUC):** Trained `TfidfVectorizer` + `LogisticRegression(class_weight="balanced")` on `17,880` labeled postings from the Kaggle EMSCAD dataset (`train_model.py`) and exported `7,999` learned weights to JSON (`job_security_model.json`) so Spring Boot and the Chrome Extension score job listings locally in milliseconds—displaying a live floating pill on LinkedIn, Naukri, Indeed, Wellfound, and Superset, and blocking `High Risk` (`< 30/100`) captures unless manually overridden.
- **Offline-First Extension Sync Queue + Idempotency:** The Chrome/Edge MV3 extension (`browser-extension/`) captures jobs into `chrome.storage.local` when the backend is offline, schedules exponential-backoff retries (`10s` to `5m`) via `chrome.alarms`, and sends a SHA-256 `Idempotency-Key` backed by MySQL unique constraints (`V3__extension_capture_idempotency.sql`) to prevent duplicate entries.
- **Interview Memory Bank + Voice Debrief:** Speak a post-interview recap via browser Web Speech API (or upload/paste a transcript) to auto-extract Questions Asked, Weak Topics, Confidence Rating (`1–5`), and revision takeaways via Gemini AI with deterministic Java fallback (`AiAnalysisService`).

---

## Architecture Overview

```
jobolio/
├── backend/                 # Spring Boot 3.4 REST API, JWT + BCrypt, Flyway, MySQL 8
│   ├── src/main/java/com/jobolio/
│   │   ├── ai/              # Gemini API client, SkillExtractor, debrief & AI fallback
│   │   ├── analytics/       # Dashboard KPIs, conversion funnel, CSV export
│   │   ├── application/     # Applications, timelines, notes, tags, duplicate detection
│   │   ├── assistant/       # Career Assistant conversations & workspace context
│   │   ├── auth/            # JWT auth, registration, BCrypt, password reset, demo login
│   │   ├── calendar/        # Unified calendar aggregator + optional Google Calendar hook
│   │   ├── common/          # AppProperties, GlobalExceptionHandler, pagination DTOs
│   │   ├── company/         # Normalized company registry
│   │   ├── demo/            # Isolated Demo Mode seed workspace
│   │   ├── email/           # Email Intelligence pipeline (filter, classify, match, approve)
│   │   ├── gmail/           # Official Google OAuth 2.0 & Gmail API v1 connector
│   │   ├── interview/       # Interview schedule, Memory Bank, Voice/AI debrief extraction
│   │   ├── job/             # Job Discovery, idempotent capture API, Pure-ML JobTrustGuardService
│   │   ├── notification/    # Notifications & Reminders
│   │   ├── resume/          # Secure PDF upload, Apache PDFBox extraction, skill audit
│   │   ├── security/        # JWT filter, AES-256-GCM token encryption, rate limiting, CORS
│   │   ├── settings/        # Data export & integration status
│   │   └── user/            # User profiles, preferences, password change, account deletion
│   └── src/main/resources/
│       ├── db/migration/    # V1__init_schema.sql, V2__interview_memory_bank.sql, V3__extension_capture_idempotency.sql
│       └── ml/              # Exported job_security_model.json (7,999 TF-IDF + LogisticRegression weights)
├── frontend/                # Vite + React 19 + TypeScript + Tailwind v4 + Recharts
├── browser-extension/       # Chrome/Edge MV3 clipper (content.js floating pill, background.js offline queue, ML scorer)
├── ml/                      # Python training script (train_model.py) for EMSCAD dataset
├── start-dev.ps1            # Windows launcher for backend (:8080) and frontend (:5173)
└── .env.example             # Environment variable template
```

---

## Prerequisites (Windows)

- **Java 17+** (`java -version`)
- **Apache Maven 3.9+** (`mvn -version`)
- **Node.js 20+** and **npm 10+** (`node -v`, `npm -v`)
- **MySQL Server 8.0+** running on `localhost:3306`

---

## Quick Start on Windows (PowerShell)

### 1. Configure Environment Variables

Copy `.env.example` to `.env` (or export variables in PowerShell before starting the backend):

```powershell
$env:DB_HOST="localhost"
$env:DB_PORT="3306"
$env:DB_NAME="jobolio"
$env:DB_USERNAME="root"
$env:DB_PASSWORD="your_mysql_password"
$env:JWT_SECRET="replace-with-a-64-char-random-secret-for-production-jwt-signing"
$env:TOKEN_ENCRYPTION_KEY="MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY="
# Optional AI & Gmail credentials:
$env:GEMINI_API_KEY=""
$env:GOOGLE_CLIENT_ID=""
$env:GOOGLE_CLIENT_SECRET=""
```

Create the MySQL database (or let Flyway + `createDatabaseIfNotExist=true` initialize it automatically if your MySQL user has `CREATE DATABASE` privileges):

```sql
CREATE DATABASE IF NOT EXISTS jobolio CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
```

### 2. Run the Backend

```powershell
cd backend
mvn spring-boot:run
```

- API base URL: `http://localhost:8080/api/v1`
- Swagger / OpenAPI UI: `http://localhost:8080/swagger-ui.html`
- Health endpoint: `http://localhost:8080/actuator/health`

### 3. Run the Frontend

In a second PowerShell window:

```powershell
cd frontend
npm install
npm run dev
```

Open `http://localhost:5173`. Click **Launch Interactive Demo Workspace** on the login page to explore an isolated, pre-populated Demo Mode workspace, or **Create an account** for your personal workspace.

---

## Testing

```powershell
# Backend integration tests (runs Flyway + JPA + Spring Security + REST API tests on H2 MySQL mode)
cd backend
mvn test

# Frontend TypeScript check & production build
cd frontend
npm run build
```

---

## Integrations & Extension Setup

- **Browser Extension (`browser-extension/`):** Open `chrome://extensions` or `edge://extensions`, enable **Developer mode**, click **Load unpacked**, and select `browser-extension/`.
- **ML Model Training (`ml/`):** Download Kaggle's `fake_job_postings.csv` (EMSCAD) into `ml/` and run `python ml/train_model.py` to regenerate `job_security_model.json`.
- See [backend/README.md](backend/README.md) and [frontend/README.md](frontend/README.md) for detailed instructions on MySQL 8.0, Flyway migrations, `GEMINI_API_KEY`, and Gmail OAuth 2.0.
