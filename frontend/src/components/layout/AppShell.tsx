import React, { useEffect, useState } from 'react';
import { NavLink, Outlet, useNavigate } from 'react-router-dom';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import {
  LayoutDashboard,
  Briefcase,
  Compass,
  Mail,
  CalendarClock,
  BarChart3,
  FileText,
  Sparkles,
  CalendarDays,
  Settings,
  PanelLeftClose,
  PanelLeftOpen,
  Search,
  Bell,
  Plus,
  Sun,
  Moon,
  LogOut,
  CheckCheck,
  Menu,
  X,
  FlaskConical,
  User as UserIcon,
} from 'lucide-react';
import { api } from '@/lib/api';
import { cn, formatRelativeTime } from '@/lib/utils';
import { useAuth } from '@/context/AuthContext';
import { useTheme } from '@/context/ThemeContext';
import { Button } from '@/components/ui/button';
import { Badge } from '@/components/ui/badge';
import { ApplicationFormModal } from '@/components/applications/ApplicationFormModal';
import type { Application, NotificationItem, PageResponse, Resume } from '@/types';

const NAV_ITEMS = [
  { to: '/', label: 'Overview', icon: LayoutDashboard, end: true },
  { to: '/applications', label: 'Applications', icon: Briefcase },
  { to: '/discover', label: 'Discover Jobs', icon: Compass },
  { to: '/email-intelligence', label: 'Email Intelligence', icon: Mail },
  { to: '/interviews', label: 'Interviews', icon: CalendarClock },
  { to: '/analytics', label: 'Analytics', icon: BarChart3 },
  { to: '/resume-lab', label: 'Resume Lab', icon: FileText },
  { to: '/assistant', label: 'Career Assistant', icon: Sparkles },
  { to: '/calendar', label: 'Calendar', icon: CalendarDays },
  { to: '/settings', label: 'Settings', icon: Settings },
];

export function AppShell() {
  const { user, logout } = useAuth();
  const { resolvedTheme, toggleTheme } = useTheme();
  const navigate = useNavigate();
  const queryClient = useQueryClient();

  const [collapsed, setCollapsed] = useState(false);
  const [mobileMenuOpen, setMobileMenuOpen] = useState(false);
  const [quickAddOpen, setQuickAddOpen] = useState(false);
  const [notifOpen, setNotifOpen] = useState(false);
  const [profileOpen, setProfileOpen] = useState(false);
  const [searchOpen, setSearchOpen] = useState(false);
  const [searchQuery, setSearchQuery] = useState('');

  const { data: notifData } = useQuery({
    queryKey: ['notifications'],
    queryFn: async () => (await api.get<{ unreadCount: number; items: NotificationItem[] }>('/notifications')).data,
    refetchInterval: 30000,
  });

  const { data: resumes = [] } = useQuery({
    queryKey: ['resumes'],
    queryFn: async () => (await api.get<Resume[]>('/resumes')).data,
  });

  const { data: searchResults } = useQuery({
    queryKey: ['global-search', searchQuery],
    queryFn: async () =>
      (await api.get<PageResponse<Application>>('/applications', { params: { q: searchQuery, size: 6 } })).data.items,
    enabled: searchOpen && searchQuery.trim().length > 0,
  });

  useEffect(() => {
    const onKeyDown = (e: KeyboardEvent) => {
      if ((e.metaKey || e.ctrlKey) && e.key.toLowerCase() === 'k') {
        e.preventDefault();
        setSearchOpen((prev) => !prev);
      }
      if (e.key === 'Escape') {
        setNotifOpen(false);
        setProfileOpen(false);
        setSearchOpen(false);
      }
    };
    window.addEventListener('keydown', onKeyDown);
    return () => window.removeEventListener('keydown', onKeyDown);
  }, []);

  const markRead = async (id: number) => {
    await api.post(`/notifications/${id}/read`);
    queryClient.invalidateQueries({ queryKey: ['notifications'] });
  };

  const markAllRead = async () => {
    await api.post('/notifications/read-all');
    queryClient.invalidateQueries({ queryKey: ['notifications'] });
  };

  const initials = user?.fullName
    ? user.fullName
        .split(' ')
        .map((p) => p[0])
        .join('')
        .slice(0, 2)
        .toUpperCase()
    : 'JB';

  const SidebarBody = ({ mobile = false }: { mobile?: boolean }) => (
    <div className="flex h-full flex-col justify-between">
      <div>
        <div className="flex h-14 items-center justify-between border-b border-zinc-200/80 px-3.5 dark:border-zinc-800/80">
          <div className="flex items-center gap-2.5 overflow-hidden">
            <div className="flex h-8 w-8 shrink-0 items-center justify-center rounded-lg bg-indigo-600 text-sm font-bold text-white shadow-xs">
              J
            </div>
            {(!collapsed || mobile) && (
              <div className="truncate">
                <span className="text-sm font-semibold tracking-tight text-zinc-900 dark:text-zinc-100">Jobolio</span>
                <p className="text-[10px] text-zinc-500 dark:text-zinc-400">Career OS</p>
              </div>
            )}
          </div>
          {!mobile ? (
            <button
              onClick={() => setCollapsed((c) => !c)}
              className="rounded-md p-1.5 text-zinc-400 hover:bg-zinc-100 hover:text-zinc-700 dark:hover:bg-zinc-800 dark:hover:text-zinc-200"
              title={collapsed ? 'Expand sidebar' : 'Collapse sidebar'}
            >
              {collapsed ? <PanelLeftOpen className="h-4 w-4" /> : <PanelLeftClose className="h-4 w-4" />}
            </button>
          ) : (
            <button onClick={() => setMobileMenuOpen(false)} className="rounded-md p-1.5 text-zinc-500">
              <X className="h-4 w-4" />
            </button>
          )}
        </div>

        <nav className="space-y-0.5 p-2.5">
          {NAV_ITEMS.map((item) => {
            const Icon = item.icon;
            return (
              <NavLink
                key={item.to}
                to={item.to}
                end={item.end}
                onClick={() => mobile && setMobileMenuOpen(false)}
                title={collapsed && !mobile ? item.label : undefined}
                className={({ isActive }) =>
                  cn(
                    'flex items-center gap-2.5 rounded-lg px-2.5 py-2 text-[13px] font-medium transition-colors',
                    isActive
                      ? 'bg-indigo-50 text-indigo-700 dark:bg-indigo-950/60 dark:text-indigo-300'
                      : 'text-zinc-600 hover:bg-zinc-100/80 hover:text-zinc-900 dark:text-zinc-400 dark:hover:bg-zinc-800/60 dark:hover:text-zinc-100'
                  )
                }
              >
                <Icon className="h-4 w-4 shrink-0" />
                {(!collapsed || mobile) && <span className="truncate">{item.label}</span>}
              </NavLink>
            );
          })}
        </nav>
      </div>

      <div className="border-t border-zinc-200/80 p-2.5 dark:border-zinc-800/80">
        {user?.demoUser && (!collapsed || mobile) && (
          <div className="mb-2 flex items-center gap-1.5 rounded-lg border border-amber-300/70 bg-amber-50/80 px-2.5 py-1.5 text-[11px] font-medium text-amber-800 dark:border-amber-800/70 dark:bg-amber-950/40 dark:text-amber-300">
            <FlaskConical className="h-3.5 w-3.5 shrink-0" />
            <span>Demo Workspace Active</span>
          </div>
        )}
        <button
          onClick={() => {
            navigate('/settings');
            if (mobile) setMobileMenuOpen(false);
          }}
          className="flex w-full items-center gap-2.5 rounded-lg p-2 text-left transition-colors hover:bg-zinc-100 dark:hover:bg-zinc-800/60"
        >
          <div className="flex h-8 w-8 shrink-0 items-center justify-center rounded-full bg-zinc-900 text-xs font-semibold text-white dark:bg-zinc-100 dark:text-zinc-900">
            {initials}
          </div>
          {(!collapsed || mobile) && (
            <div className="min-w-0 flex-1">
              <p className="truncate text-xs font-semibold text-zinc-900 dark:text-zinc-100">{user?.fullName}</p>
              <p className="truncate text-[11px] text-zinc-500 dark:text-zinc-400">{user?.email}</p>
            </div>
          )}
        </button>
      </div>
    </div>
  );

  return (
    <div className="flex min-h-screen bg-[var(--bg-canvas)] text-[var(--text-primary)]">
      {/* Desktop Sidebar */}
      <aside
        className={cn(
          'hidden md:flex md:flex-col md:shrink-0 border-r border-zinc-200/80 bg-[var(--bg-surface)] transition-all duration-200 dark:border-zinc-800/80',
          collapsed ? 'md:w-[68px]' : 'md:w-[240px]'
        )}
      >
        <SidebarBody />
      </aside>

      {/* Mobile Drawer */}
      {mobileMenuOpen && (
        <div className="fixed inset-0 z-50 flex md:hidden">
          <div className="fixed inset-0 bg-black/50" onClick={() => setMobileMenuOpen(false)} />
          <aside className="relative z-10 w-64 bg-[var(--bg-surface)] shadow-xl">
            <SidebarBody mobile />
          </aside>
        </div>
      )}

      {/* Main Content */}
      <div className="flex min-w-0 flex-1 flex-col">
        {/* Demo Mode Global Banner */}
        {user?.demoUser && (
          <div className="flex flex-wrap items-center justify-between gap-2 border-b border-amber-200 bg-amber-50/90 px-4 py-1.5 text-xs text-amber-900 dark:border-amber-900/60 dark:bg-amber-950/40 dark:text-amber-200">
            <div className="flex items-center gap-2">
              <FlaskConical className="h-3.5 w-3.5 text-amber-600 dark:text-amber-400" />
              <span>
                <strong>Demo Mode:</strong> You are viewing realistic sample job-search data. Real user accounts stay strictly isolated.
              </span>
            </div>
            <button
              onClick={async () => {
                await logout();
                navigate('/register');
              }}
              className="font-semibold underline underline-offset-2 hover:opacity-80"
            >
              Create Real Account
            </button>
          </div>
        )}

        {/* Top Bar */}
        <header className="sticky top-0 z-30 flex h-14 items-center justify-between gap-3 border-b border-zinc-200/80 bg-[var(--bg-surface)]/90 px-4 backdrop-blur-md dark:border-zinc-800/80 sm:px-6">
          <div className="flex items-center gap-2.5 flex-1 max-w-md">
            <button
              onClick={() => setMobileMenuOpen(true)}
              className="rounded-lg p-1.5 text-zinc-600 hover:bg-zinc-100 md:hidden dark:text-zinc-300 dark:hover:bg-zinc-800"
            >
              <Menu className="h-5 w-5" />
            </button>

            <div className="relative flex-1">
              <button
                onClick={() => setSearchOpen(true)}
                className="flex h-9 w-full items-center justify-between rounded-lg border border-zinc-200 bg-zinc-50/70 px-3 text-xs text-zinc-500 transition-colors hover:border-zinc-300 hover:bg-white dark:border-zinc-800 dark:bg-zinc-900/60 dark:text-zinc-400 dark:hover:border-zinc-700"
              >
                <span className="flex items-center gap-2">
                  <Search className="h-3.5 w-3.5" />
                  <span>Search applications, companies, roles...</span>
                </span>
                <kbd className="hidden rounded border border-zinc-200 bg-white px-1.5 py-0.5 font-mono text-[10px] text-zinc-400 sm:inline-block dark:border-zinc-700 dark:bg-zinc-800">
                  Ctrl K
                </kbd>
              </button>

              {searchOpen && (
                <div className="absolute left-0 right-0 top-11 z-50 rounded-xl border border-zinc-200 bg-white p-2 shadow-xl dark:border-zinc-800 dark:bg-[#111114]">
                  <div className="flex items-center gap-2 border-b border-zinc-100 px-2 pb-2 dark:border-zinc-800">
                    <Search className="h-4 w-4 text-zinc-400" />
                    <input
                      autoFocus
                      value={searchQuery}
                      onChange={(e) => setSearchQuery(e.target.value)}
                      placeholder="Type company or role..."
                      className="w-full bg-transparent text-sm outline-none placeholder:text-zinc-400"
                    />
                    <button onClick={() => setSearchOpen(false)} className="text-xs text-zinc-400 hover:text-zinc-600">
                      Esc
                    </button>
                  </div>
                  <div className="mt-1.5 max-h-64 overflow-y-auto">
                    {!searchQuery.trim() ? (
                      <div className="space-y-1 p-1 text-xs text-zinc-500">
                        <p className="px-2 py-1 text-[10px] font-semibold uppercase tracking-wider text-zinc-400">Quick Jump</p>
                        {NAV_ITEMS.slice(0, 6).map((n) => (
                          <button
                            key={n.to}
                            onClick={() => {
                              navigate(n.to);
                              setSearchOpen(false);
                            }}
                            className="flex w-full items-center gap-2 rounded-lg px-2 py-1.5 text-left hover:bg-zinc-100 dark:hover:bg-zinc-800"
                          >
                            <n.icon className="h-3.5 w-3.5" />
                            <span>{n.label}</span>
                          </button>
                        ))}
                      </div>
                    ) : searchResults && searchResults.length > 0 ? (
                      searchResults.map((app) => (
                        <button
                          key={app.id}
                          onClick={() => {
                            navigate(`/applications/${app.id}`);
                            setSearchOpen(false);
                            setSearchQuery('');
                          }}
                          className="flex w-full items-center justify-between rounded-lg px-2.5 py-2 text-left text-xs hover:bg-zinc-100 dark:hover:bg-zinc-800"
                        >
                          <div>
                            <p className="font-medium text-zinc-900 dark:text-zinc-100">{app.companyName}</p>
                            <p className="text-zinc-500">{app.jobTitle}</p>
                          </div>
                          <Badge variant="secondary">{app.status.replace('_', ' ')}</Badge>
                        </button>
                      ))
                    ) : (
                      <p className="px-3 py-4 text-center text-xs text-zinc-500">No matching applications found.</p>
                    )}
                  </div>
                </div>
              )}
            </div>
          </div>

          <div className="flex items-center gap-2">
            <Button size="sm" onClick={() => setQuickAddOpen(true)}>
              <Plus className="h-3.5 w-3.5" />
              <span className="hidden sm:inline">Quick Add</span>
            </Button>

            <button
              onClick={toggleTheme}
              className="flex h-9 w-9 items-center justify-center rounded-lg border border-zinc-200 bg-white text-zinc-600 transition-colors hover:bg-zinc-50 dark:border-zinc-800 dark:bg-zinc-900 dark:text-zinc-300 dark:hover:bg-zinc-800"
              title="Toggle theme"
            >
              {resolvedTheme === 'dark' ? <Sun className="h-4 w-4" /> : <Moon className="h-4 w-4" />}
            </button>

            {/* Notifications Popover */}
            <div className="relative">
              <button
                onClick={() => {
                  setNotifOpen((o) => !o);
                  setProfileOpen(false);
                }}
                className="relative flex h-9 w-9 items-center justify-center rounded-lg border border-zinc-200 bg-white text-zinc-600 transition-colors hover:bg-zinc-50 dark:border-zinc-800 dark:bg-zinc-900 dark:text-zinc-300 dark:hover:bg-zinc-800"
                title="Notifications"
              >
                <Bell className="h-4 w-4" />
                {(notifData?.unreadCount || 0) > 0 && (
                  <span className="absolute -right-1 -top-1 flex h-4 min-w-4 items-center justify-center rounded-full bg-indigo-600 px-1 text-[10px] font-bold text-white">
                    {notifData?.unreadCount}
                  </span>
                )}
              </button>

              {notifOpen && (
                <div className="absolute right-0 top-11 z-50 w-80 rounded-xl border border-zinc-200 bg-white shadow-xl dark:border-zinc-800 dark:bg-[#111114]">
                  <div className="flex items-center justify-between border-b border-zinc-100 px-3.5 py-2.5 dark:border-zinc-800">
                    <span className="text-xs font-semibold">Notifications</span>
                    <button
                      onClick={markAllRead}
                      className="flex items-center gap-1 text-[11px] font-medium text-indigo-600 hover:underline dark:text-indigo-400"
                    >
                      <CheckCheck className="h-3.5 w-3.5" />
                      Mark all read
                    </button>
                  </div>
                  <div className="max-h-80 divide-y divide-zinc-100 overflow-y-auto dark:divide-zinc-800/70">
                    {notifData?.items && notifData.items.length > 0 ? (
                      notifData.items.slice(0, 8).map((n) => (
                        <button
                          key={n.id}
                          onClick={() => {
                            if (!n.read) markRead(n.id);
                            if (n.linkUrl) navigate(n.linkUrl);
                            setNotifOpen(false);
                          }}
                          className={cn(
                            'flex w-full flex-col gap-0.5 px-3.5 py-2.5 text-left transition-colors hover:bg-zinc-50 dark:hover:bg-zinc-800/50',
                            !n.read && 'bg-indigo-50/40 dark:bg-indigo-950/20'
                          )}
                        >
                          <div className="flex items-center justify-between gap-2">
                            <span className="text-xs font-medium text-zinc-900 dark:text-zinc-100">{n.title}</span>
                            {!n.read && <span className="h-1.5 w-1.5 shrink-0 rounded-full bg-indigo-600" />}
                          </div>
                          <p className="line-clamp-2 text-[11px] text-zinc-500 dark:text-zinc-400">{n.message}</p>
                          <span className="text-[10px] text-zinc-400">{formatRelativeTime(n.createdAt)}</span>
                        </button>
                      ))
                    ) : (
                      <p className="px-4 py-8 text-center text-xs text-zinc-500">You're all caught up.</p>
                    )}
                  </div>
                </div>
              )}
            </div>

            {/* Profile Dropdown */}
            <div className="relative">
              <button
                onClick={() => {
                  setProfileOpen((o) => !o);
                  setNotifOpen(false);
                }}
                className="flex h-9 items-center gap-2 rounded-lg border border-zinc-200 bg-white px-2 text-xs font-medium text-zinc-700 hover:bg-zinc-50 dark:border-zinc-800 dark:bg-zinc-900 dark:text-zinc-200 dark:hover:bg-zinc-800"
              >
                <span className="flex h-6 w-6 items-center justify-center rounded-full bg-indigo-600 text-[11px] font-semibold text-white">
                  {initials}
                </span>
                <span className="hidden lg:inline max-w-[120px] truncate">{user?.fullName}</span>
              </button>

              {profileOpen && (
                <div className="absolute right-0 top-11 z-50 w-52 rounded-xl border border-zinc-200 bg-white p-1.5 shadow-xl dark:border-zinc-800 dark:bg-[#111114]">
                  <div className="border-b border-zinc-100 px-2.5 py-2 dark:border-zinc-800">
                    <p className="truncate text-xs font-semibold">{user?.fullName}</p>
                    <p className="truncate text-[11px] text-zinc-500">{user?.email}</p>
                  </div>
                  <button
                    onClick={() => {
                      navigate('/settings');
                      setProfileOpen(false);
                    }}
                    className="mt-1 flex w-full items-center gap-2 rounded-lg px-2.5 py-1.5 text-xs text-zinc-700 hover:bg-zinc-100 dark:text-zinc-200 dark:hover:bg-zinc-800"
                  >
                    <UserIcon className="h-3.5 w-3.5" />
                    Profile & Settings
                  </button>
                  <button
                    onClick={async () => {
                      setProfileOpen(false);
                      await logout();
                      navigate('/login');
                    }}
                    className="flex w-full items-center gap-2 rounded-lg px-2.5 py-1.5 text-xs text-rose-600 hover:bg-rose-50 dark:text-rose-400 dark:hover:bg-rose-950/40"
                  >
                    <LogOut className="h-3.5 w-3.5" />
                    Sign out
                  </button>
                </div>
              )}
            </div>
          </div>
        </header>

        {/* Page Body */}
        <main className="flex-1 p-4 sm:p-6">
          <div className="mx-auto max-w-[1440px]">
            <Outlet />
          </div>
        </main>
      </div>

      <ApplicationFormModal open={quickAddOpen} onOpenChange={setQuickAddOpen} resumes={resumes} />
    </div>
  );
}
