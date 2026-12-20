# Jobolio Frontend (React + TypeScript + Vite)

## Stack
- React 19, TypeScript, Vite 6
- Tailwind CSS v4 (light & dark mode)
- TanStack Query v5, React Router v7
- React Hook Form + Zod validation
- Recharts for analytics & dashboard visualizations
- `@dnd-kit/core` for drag-and-drop Kanban application status management
- Lucide Icons & Sonner toast notifications

## Development Commands (Windows)
```powershell
npm install
npm run dev      # Starts Vite dev server on http://localhost:5173 (proxies /api -> localhost:8080)
npm run build    # Type-checks with tsc -b and builds production bundle into dist/
```

## Environment Variables
- `VITE_API_BASE_URL` (optional, defaults to `/api/v1` using Vite's dev proxy to `http://localhost:8080`).
