# Deploying Jobolio to Production

Follow these steps to host **Jobolio** live on a free/starter stack (**Aiven/Railway MySQL + Render/Railway Backend + Vercel Frontend**).

---

## 1. Provision Managed MySQL 8
Create a MySQL 8 database (`jobolio`) on **Aiven**, **Railway**, or **TiDB Cloud**, and note:
- `DB_HOST`, `DB_PORT`, `DB_NAME`, `DB_USERNAME`, `DB_PASSWORD`

Flyway (`V1__init_schema.sql`, `V2__interview_memory_bank.sql`, `V3__extension_capture_idempotency.sql`) creates and migrates all tables automatically on first boot.

---

## 2. Deploy Backend (`backend/Dockerfile`) on Render or Railway
1. Connect your GitHub repository (`ayushmittal3295/Jobolio`) as a **Docker** service with **Root Directory** set to `backend`.
2. Add these Environment Variables:
   - `DB_HOST`, `DB_PORT`, `DB_NAME`, `DB_USERNAME`, `DB_PASSWORD`
   - `DB_SSL` = `true` *(required by Aiven / TiDB Cloud free MySQL)*
   - `JWT_SECRET` (64+ random characters — never reuse the dev default)
   - `TOKEN_ENCRYPTION_KEY` (base64 32-byte key for Gmail token encryption)
   - `FRONTEND_URL` = `https://<your-app>.vercel.app` (after Step 3, update if needed)
   - Optional: `GEMINI_API_KEY`, `GOOGLE_CLIENT_ID`, `GOOGLE_CLIENT_SECRET`, `GOOGLE_REDIRECT_URI`
3. Verify `/actuator/health` returns `{"status":"UP"}`.

---

## 3. Deploy Frontend (`frontend/`) on Vercel
1. Import the GitHub repository in **Vercel** with **Root Directory** set to `frontend`.
2. Set Environment Variable:
   - `VITE_API_BASE_URL` = `https://<your-backend-host>/api/v1`
3. Deploy — [frontend/vercel.json](frontend/vercel.json) handles React Router SPA rewrites automatically so page refreshes on `/discover` or `/interviews` work without 404s.
4. Go back to your Backend host and ensure `FRONTEND_URL` matches your exact Vercel URL (for CORS).

---

## 4. Point the Chrome/Edge Extension at Production (Optional)
1. Reload `browser-extension/` in `chrome://extensions` or `edge://extensions` (`manifest.json` supports `https://*.vercel.app/*`, `https://*.onrender.com/*`, and `https://*.up.railway.app/*`).
2. Open the extension popup → **API Base URL** → set `https://<your-backend-host>/api/v1` and sign in.

*(Note: Uploaded resume PDFs in `APP_STORAGE_DIR` use container local storage by default; attach a persistent disk on Render/Railway if you want uploaded files kept across redeploys.)*
