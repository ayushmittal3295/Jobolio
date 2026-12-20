# Jobolio Backend (Spring Boot)

## Stack
- Java 17+, Spring Boot 3.4.5, Spring Web, Spring Data JPA, Spring Security (Stateless JWT + BCrypt)
- MySQL 8.0+ with Flyway (`src/main/resources/db/migration/V1__init_schema.sql`)
- Apache PDFBox 3.0.4 for PDF resume text extraction
- Apache Commons CSV for CSV job import & analytics export
- SpringDoc OpenAPI (`/swagger-ui.html`)

## Environment Variables

| Variable | Default | Purpose |
|---|---|---|
| `DB_HOST` | `localhost` | MySQL host |
| `DB_PORT` | `3306` | MySQL port |
| `DB_NAME` | `jobolio` | Database schema name |
| `DB_USERNAME` | `root` | MySQL username |
| `DB_PASSWORD` | _(empty)_ | MySQL password |
| `JWT_SECRET` | dev fallback | Signing key for access/refresh JWTs (use 64+ random chars in prod) |
| `TOKEN_ENCRYPTION_KEY` | dev fallback | Key used to derive AES-256-GCM encryption for OAuth tokens at rest |
| `GEMINI_API_KEY` | _(empty)_ | Optional Google Gemini API key; falls back cleanly to heuristic analyzer if unset |
| `GEMINI_MODEL` | `gemini-3.8-flash` | Gemini model ID |
| `GOOGLE_CLIENT_ID` | _(empty)_ | Google Cloud OAuth 2.0 Client ID for Gmail read-only sync |
| `GOOGLE_CLIENT_SECRET` | _(empty)_ | Google Cloud OAuth 2.0 Client Secret |
| `GOOGLE_REDIRECT_URI` | `http://localhost:8080/api/v1/email/gmail/callback` | Registered OAuth callback URL |
| `FRONTEND_URL` | `http://localhost:5173` | Allowed CORS origin & post-OAuth redirect target |
| `APP_STORAGE_DIR` | `./storage/resumes` | Directory for uploaded PDF resumes |

## Gmail OAuth 2.0 Setup (Optional Live Inbox Sync)
1. Go to [Google Cloud Console](https://console.cloud.google.com/) and create/select a project.
2. Enable **Gmail API**.
3. Configure the **OAuth consent screen** and add the read-only scope `https://www.googleapis.com/auth/gmail.readonly` and `https://www.googleapis.com/auth/userinfo.email`.
4. Create **OAuth 2.0 Client ID (Web application)** with Authorized redirect URI `http://localhost:8080/api/v1/email/gmail/callback`.
5. Set `GOOGLE_CLIENT_ID` and `GOOGLE_CLIENT_SECRET` in your environment.
6. Without credentials, Jobolio transparently reports `NOT_CONFIGURED` and provides a **Demo Sample Email Scan** and **Test Email Classifier** without faking Gmail connectivity.

## Running & Testing on Windows
```powershell
mvn test
mvn spring-boot:run
```
