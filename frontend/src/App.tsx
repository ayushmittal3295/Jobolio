import React, { Suspense, lazy } from 'react';
import { BrowserRouter, Navigate, Route, Routes } from 'react-router-dom';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { Toaster } from 'sonner';
import { AuthProvider, useAuth } from '@/context/AuthContext';
import { ThemeProvider } from '@/context/ThemeContext';
import { AppShell } from '@/components/layout/AppShell';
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
  const { user, loading } = useAuth();
  if (loading) {
    return (
      <div className="flex min-h-screen items-center justify-center bg-[var(--bg-canvas)] text-xs text-zinc-500">
        Loading Jobolio...
      </div>
    );
  }
  if (!user) {
    return <Navigate to="/login" replace />;
  }
  return <>{children}</>;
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
