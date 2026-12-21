# Deploying Jobolio for Free ($0 Stack)

This project is pre-configured for a **$0 Forever-Free** deployment stack:
**Aiven Free PostgreSQL (`free-1-1gb`) + Render Free Docker (`backend/`) + Vercel Free (`frontend/`)**.

*(Local Windows development continues to use MySQL 8.0 seamlessly.)*

---

## 1. Database (Aiven Free PostgreSQL — Already Created)
Your `$0.000/hr` Aiven PostgreSQL 18 instance (`jobolio-db` in Bangalore) uses:
- `SPRING_PROFILES_ACTIVE` = `postgres`
- `DB_HOST` = `jobolio-db-mittalayush0212-7c77.h.aivencloud.com`
- `DB_PORT` = `25844`
- `DB_NAME` = `defaultdb`
- `DB_USERNAME` = `avnadmin`
- `DB_PASSWORD` = *(copy from https://console.aiven.io → `jobolio-db` → Connection information)*

Flyway (`classpath:db/migration-postgres`) creates all tables on startup automatically.

---

## 2. Deploy Backend (`backend/Dockerfile`) on Render ($0)
1. Go to **https://dashboard.render.com** → **New +** → **Web Service** → select **`ayushmittal3295/Jobolio`**.
2. Set:
   - **Root Directory:** `backend`
   - **Language / Runtime:** **Docker**
   - **Instance Type:** **Free (`$0/month`)**
3. Add Environment Variables:
   - `SPRING_PROFILES_ACTIVE` = `postgres`
   - `DB_HOST` = `jobolio-db-mittalayush0212-7c77.h.aivencloud.com`
   - `DB_PORT` = `25844`
   - `DB_NAME` = `defaultdb`
   - `DB_USERNAME` = `avnadmin`
   - `DB_PASSWORD` = *(from Aiven console)*
   - `JWT_SECRET` = *(64+ random characters)*
   - `TOKEN_ENCRYPTION_KEY` = *(44-char base64 key)*
   - `FRONTEND_URL` = `http://localhost:5173` *(update to your Vercel URL right after Step 3)*
   - *(Optional)* `GEMINI_API_KEY`
4. Click **Deploy Web Service** and copy your live Render URL (`https://<service>.onrender.com`).

---

## 3. Deploy Frontend (`frontend/`) on Vercel ($0)
1. Set `VITE_API_BASE_URL` = `https://<your-render-service>.onrender.com/api/v1` and deploy `frontend/` on Vercel (uses [frontend/vercel.json](frontend/vercel.json)).
2. Update `FRONTEND_URL` on Render to your exact `https://<app>.vercel.app` URL for CORS.
