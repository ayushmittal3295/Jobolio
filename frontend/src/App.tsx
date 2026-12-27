import React, { Suspense, lazy } from 'react';
import { BrowserRouter, Navigate, Route, Routes } from 'react-router-dom';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { Loader2, RefreshCw } from 'lucide-react';
import { Toaster } from 'sonner';
import { AuthProvider, useAuth } from '@/context/AuthContext';
import { ThemeProvider } from '@/context/ThemeContext';
import { AppShell } from '@/components/layout/AppShell';
import { Button } from '@/components/ui/button';
import { ForgotPasswordPage, LoginPage, RegisterPage } from '@/pages/AuthPages';

const OverviewPage = lazy(() => import('@/pages/OverviewPage').then((m) => ({ default: m.OverviewPage })));
const ApplicationsPage = lazy(() => import('@/pages/ApplicationsPage').then((m) => ({ default: m.ApplicationsPage })));
const ApplicationDetailPage = lazy(() =>
  import('@/pages/ApplicationDetailPage').then((m) => ({ default: m.ApplicationDetailPage }))
);
const DiscoverJobsPage = lazy(() => import('@/pages/DiscoverJobsPage').then((m) => ({ default: m.DiscoverJobsPage })));
const EmailIntelligencePage = lazy(() =>
  import('@/pages/EmailIntelligencePage').then((m) => ({ default: m.EmailIntelligencePage }))
);
const InterviewsPage = lazy(() => import('@/pages/InterviewsPage').then((m) => ({ default: m.InterviewsPage })));
const AnalyticsPage = lazy(() => import('@/pages/AnalyticsPage').then((m) => ({ default: m.AnalyticsPage })));
const ResumeLabPage = lazy(() => import('@/pages/ResumeLabPage').then((m) => ({ default: m.ResumeLabPage })));
const CareerAssistantPage = lazy(() =>
  import('@/pages/CareerAssistantPage').then((m) => ({ default: m.CareerAssistantPage }))
);
const CalendarPage = lazy(() => import('@/pages/CalendarPage').then((m) => ({ default: m.CalendarPage })));
const SettingsPage = lazy(() => import('@/pages/SettingsPage').then((m) => ({ default: m.SettingsPage })));

const queryClient = new QueryClient({
  defaultOptions: {
    queries: {
      staleTime: 15_000,
      retry: 1,
    },
  },
});

function ProtectedRoute({ children }: { children: React.ReactNode }) {
  const { user, loading, wakingUp, wakeSeconds, retryAuth, logout } = useAuth();
  if (loading) {
    return (
      <div className="flex min-h-screen items-center justify-center bg-[var(--bg-canvas)] px-4">
        <div className="w-full max-w-sm rounded-2xl border border-zinc-200 bg-white p-6 text-center shadow-sm dark:border-zinc-800 dark:bg-zinc-900">
          <Loader2 className="mx-auto mb-3 h-6 w-6 animate-spin text-indigo-600" />
          <p className="text-sm font-medium text-zinc-900 dark:text-zinc-100">
            {wakingUp ? 'Waking up Jobolio server...' : 'Loading Jobolio...'}
          </p>
          {wakingUp && (
            <>
              <p className="mt-1.5 text-xs leading-relaxed text-zinc-500 dark:text-zinc-400">
                The free backend sleeps after 15 min of inactivity and usually takes 1–2 min to wake up ({wakeSeconds}s elapsed). Retrying automatically...
              </p>
              <div className="mt-4 flex items-center justify-center gap-2">
                <Button size="sm" variant="outline" onClick={retryAuth}>
                  <RefreshCw className="h-3.5 w-3.5" />
                  Retry now
                </Button>
                <Button size="sm" variant="ghost" onClick={() => void logout()}>
                  Sign in again
                </Button>
              </div>
            </>
          )}
        </div>
      </div>
    );
  }
  if (!user) {
    return <Navigate to="/login" replace />;
  }
  return (
    <>
      {wakingUp && (
        <div className="sticky top-0 z-50 flex items-center justify-between gap-3 border-b border-amber-300 bg-amber-50 px-4 py-2 text-xs text-amber-900 dark:border-amber-800 dark:bg-amber-950/90 dark:text-amber-200">
          <span>
            Waking up backend server on Render free tier ({wakeSeconds}s)... UI is loaded; live data will sync automatically once ready.
          </span>
          <button
            type="button"
            onClick={retryAuth}
            className="shrink-0 rounded border border-amber-400 px-2 py-0.5 font-medium hover:bg-amber-100 dark:border-amber-700 dark:hover:bg-amber-900"
          >
            Sync now
          </button>
        </div>
      )}
      {children}
    </>
  );
}

export function App() {
  return (
    <ThemeProvider>
      <QueryClientProvider client={queryClient}>
        <AuthProvider>
          <BrowserRouter>
            <Suspense
              fallback={
                <div className="flex min-h-screen items-center justify-center bg-[var(--bg-canvas)] text-xs text-zinc-500">
                  Loading workspace...
                </div>
              }
            >
              <Routes>
                <Route path="/login" element={<LoginPage />} />
                <Route path="/register" element={<RegisterPage />} />
                <Route path="/forgot-password" element={<ForgotPasswordPage />} />
                <Route
                  path="/"
                  element={
                    <ProtectedRoute>
                      <AppShell />
                    </ProtectedRoute>
                  }
                >
                  <Route index element={<OverviewPage />} />
                  <Route path="applications" element={<ApplicationsPage />} />
                  <Route path="applications/:id" element={<ApplicationDetailPage />} />
                  <Route path="discover" element={<DiscoverJobsPage />} />
                  <Route path="email-intelligence" element={<EmailIntelligencePage />} />
                  <Route path="interviews" element={<InterviewsPage />} />
                  <Route path="analytics" element={<AnalyticsPage />} />
                  <Route path="resume-lab" element={<ResumeLabPage />} />
                  <Route path="assistant" element={<CareerAssistantPage />} />
                  <Route path="calendar" element={<CalendarPage />} />
                  <Route path="settings" element={<SettingsPage />} />
                </Route>
                <Route path="*" element={<Navigate to="/" replace />} />
              </Routes>
            </Suspense>
          </BrowserRouter>
          <Toaster richColors position="bottom-right" />
        </AuthProvider>
      </QueryClientProvider>
    </ThemeProvider>
  );
}

export default App;
