import React, { useState } from 'react';
import { Link } from 'react-router-dom';
import { useQuery } from '@tanstack/react-query';
import {
  AreaChart,
  Area,
  BarChart,
  Bar,
  PieChart,
  Pie,
  Cell,
  XAxis,
  YAxis,
  CartesianGrid,
  Tooltip,
  ResponsiveContainer,
} from 'recharts';
import {
  Briefcase,
  Activity,
  CalendarClock,
  ClipboardCheck,
  Award,
  TrendingUp,
  Sparkles,
  ArrowUpRight,
  Plus,
  Mail,
} from 'lucide-react';
import { api } from '@/lib/api';
import { formatDate, formatEnumLabel, formatRelativeTime } from '@/lib/utils';
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from '@/components/ui/card';
import { Badge } from '@/components/ui/badge';
import { Button } from '@/components/ui/button';
import { EmptyState, Skeleton } from '@/components/ui/feedback';
import { ApplicationFormModal } from '@/components/applications/ApplicationFormModal';
import type { DashboardOverview, Resume } from '@/types';

const PIE_COLORS = ['#4f46e5', '#0ea5e9', '#8b5cf6', '#f59e0b', '#10b981', '#f43f5e', '#71717a'];

export function OverviewPage() {
  const [addOpen, setAddOpen] = useState(false);

  const { data, isLoading, error } = useQuery({
    queryKey: ['dashboard'],
    queryFn: async () => (await api.get<DashboardOverview>('/analytics/dashboard')).data,
  });

  const { data: resumes = [] } = useQuery({
    queryKey: ['resumes'],
    queryFn: async () => (await api.get<Resume[]>('/resumes')).data,
  });

  if (isLoading) {
    return (
      <div className="space-y-6">
        <div className="grid grid-cols-2 gap-4 lg:grid-cols-6">
          {Array.from({ length: 6 }).map((_, i) => (
            <Skeleton key={i} className="h-24" />
          ))}
        </div>
        <div className="grid grid-cols-1 gap-4 lg:grid-cols-3">
          <Skeleton className="h-72 lg:col-span-2" />
          <Skeleton className="h-72" />
        </div>
      </div>
    );
  }

  if (error || !data) {
    return (
      <EmptyState
        icon={Activity}
        title="Unable to load dashboard"
        description="Check your backend connection and try refreshing the page."
      />
    );
  }

  const kpis = [
    { label: 'Total Applications', value: data.kpis.totalApplications, icon: Briefcase, sub: 'Tracked across all sources' },
    { label: 'Active Pipeline', value: data.kpis.activeApplications, icon: Activity, sub: 'In progress right now' },
    { label: 'Interviews Scheduled', value: data.kpis.interviewsScheduled, icon: CalendarClock, sub: `${data.kpis.interviewConversionRate}% conversion` },
    { label: 'Assessments Pending', value: data.kpis.assessmentsPending, icon: ClipboardCheck, sub: 'Technical & coding screens' },
    { label: 'Offers Received', value: data.kpis.offersReceived, icon: Award, sub: 'Active or accepted offers' },
    { label: 'Response Rate', value: `${data.kpis.responseRate}%`, icon: TrendingUp, sub: 'Submitted -> response' },
  ];

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <h1 className="text-xl font-semibold tracking-tight">Overview</h1>
          <p className="text-xs text-zinc-500 dark:text-zinc-400">
            Real-time pipeline health, upcoming milestones, and AI-powered search insights.
          </p>
        </div>
        <div className="flex items-center gap-2">
          <Link to="/email-intelligence">
            <Button variant="outline" size="sm">
              <Mail className="h-3.5 w-3.5" />
              Email Intelligence
            </Button>
          </Link>
          <Button size="sm" onClick={() => setAddOpen(true)}>
            <Plus className="h-3.5 w-3.5" />
            Add Application
          </Button>
        </div>
      </div>

      {/* KPI Strip */}
      <div className="grid grid-cols-2 gap-3 sm:grid-cols-3 lg:grid-cols-6">
        {kpis.map((item) => {
          const Icon = item.icon;
          return (
            <Card key={item.label}>
              <CardContent className="p-4">
                <div className="flex items-center justify-between text-zinc-500 dark:text-zinc-400">
                  <span className="text-[11px] font-medium">{item.label}</span>
                  <Icon className="h-3.5 w-3.5" />
                </div>
                <div className="mt-2 text-2xl font-semibold tracking-tight tabular-nums">{item.value}</div>
                <p className="mt-0.5 truncate text-[11px] text-zinc-500 dark:text-zinc-400">{item.sub}</p>
              </CardContent>
            </Card>
          );
        })}
      </div>

      {/* Charts Row */}
      <div className="grid grid-cols-1 gap-4 lg:grid-cols-3">
        <Card className="lg:col-span-2">
          <CardHeader className="flex flex-row items-center justify-between">
            <div>
              <CardTitle>Applications & Interview Trends</CardTitle>
              <CardDescription>Monthly application volume vs. interviews reached (from database records)</CardDescription>
            </div>
            <Link to="/analytics" className="flex items-center gap-1 text-xs font-medium text-indigo-600 hover:underline dark:text-indigo-400">
              Deep Analytics <ArrowUpRight className="h-3.5 w-3.5" />
            </Link>
          </CardHeader>
          <CardContent className="h-64">
            <ResponsiveContainer width="100%" height="100%">
              <AreaChart data={data.applicationsOverTime}>
                <defs>
                  <linearGradient id="appsGrad" x1="0" y1="0" x2="0" y2="1">
                    <stop offset="5%" stopColor="#4f46e5" stopOpacity={0.25} />
                    <stop offset="95%" stopColor="#4f46e5" stopOpacity={0} />
                  </linearGradient>
                </defs>
                <CartesianGrid strokeDasharray="3 3" stroke="rgba(161,161,170,0.2)" />
                <XAxis dataKey="period" tick={{ fontSize: 11 }} stroke="#71717a" />
                <YAxis allowDecimals={false} tick={{ fontSize: 11 }} stroke="#71717a" />
                <Tooltip contentStyle={{ fontSize: 12, borderRadius: 8 }} />
                <Area type="monotone" dataKey="applications" name="Applications" stroke="#4f46e5" strokeWidth={2} fill="url(#appsGrad)" />
                <Area type="monotone" dataKey="interviews" name="Interviews" stroke="#10b981" strokeWidth={2} fill="transparent" />
              </AreaChart>
            </ResponsiveContainer>
          </CardContent>
        </Card>

        <Card>
          <CardHeader>
            <CardTitle>Status Breakdown</CardTitle>
            <CardDescription>Current distribution across pipeline stages</CardDescription>
          </CardHeader>
          <CardContent className="h-64">
            {data.statusBreakdown.length === 0 ? (
              <div className="flex h-full items-center justify-center text-xs text-zinc-500">No applications tracked yet.</div>
            ) : (
              <ResponsiveContainer width="100%" height="100%">
                <PieChart>
                  <Pie
                    data={data.statusBreakdown.map((s) => ({ ...s, name: formatEnumLabel(s.label) }))}
                    dataKey="count"
                    nameKey="name"
                    cx="50%"
                    cy="48%"
                    innerRadius={48}
                    outerRadius={76}
                    paddingAngle={2}
                  >
                    {data.statusBreakdown.map((_, idx) => (
                      <Cell key={idx} fill={PIE_COLORS[idx % PIE_COLORS.length]} />
                    ))}
                  </Pie>
                  <Tooltip contentStyle={{ fontSize: 12, borderRadius: 8 }} />
                </PieChart>
              </ResponsiveContainer>
            )}
          </CardContent>
        </Card>
      </div>

      {/* Sources + AI Insights */}
      <div className="grid grid-cols-1 gap-4 lg:grid-cols-3">
        <Card>
          <CardHeader>
            <CardTitle>Applications by Source</CardTitle>
            <CardDescription>Where your opportunities originate</CardDescription>
          </CardHeader>
          <CardContent className="h-56">
            {data.applicationsBySource.length === 0 ? (
              <div className="flex h-full items-center justify-center text-xs text-zinc-500">Add applications to see source analytics.</div>
            ) : (
              <ResponsiveContainer width="100%" height="100%">
                <BarChart data={data.applicationsBySource} layout="vertical" margin={{ left: 10 }}>
                  <CartesianGrid strokeDasharray="3 3" stroke="rgba(161,161,170,0.2)" />
                  <XAxis type="number" allowDecimals={false} tick={{ fontSize: 11 }} stroke="#71717a" />
                  <YAxis type="category" dataKey="label" width={105} tick={{ fontSize: 11 }} stroke="#71717a" />
                  <Tooltip contentStyle={{ fontSize: 12, borderRadius: 8 }} />
                  <Bar dataKey="count" name="Applications" fill="#6366f1" radius={[0, 4, 4, 0]} />
                </BarChart>
              </ResponsiveContainer>
            )}
          </CardContent>
        </Card>

        <Card className="lg:col-span-2">
          <CardHeader className="flex flex-row items-center justify-between">
            <div className="flex items-center gap-2">
              <div className="flex h-7 w-7 items-center justify-center rounded-lg bg-indigo-50 text-indigo-600 dark:bg-indigo-950/70 dark:text-indigo-400">
                <Sparkles className="h-4 w-4" />
              </div>
              <div>
                <CardTitle>AI Career Insights</CardTitle>
                <CardDescription>Personalized observations computed from your Jobolio records</CardDescription>
              </div>
            </div>
            <Badge>{data.aiInsights.mostResponsiveCategory}</Badge>
          </CardHeader>
          <CardContent className="grid grid-cols-1 gap-4 sm:grid-cols-2">
            <div className="space-y-2 rounded-lg border border-zinc-200/80 bg-zinc-50/70 p-3.5 dark:border-zinc-800 dark:bg-zinc-900/40">
              <p className="text-[11px] font-semibold uppercase tracking-wider text-zinc-500">Pipeline Performance</p>
              <p className="text-xs leading-relaxed text-zinc-700 dark:text-zinc-300">{data.aiInsights.responseRateInsight}</p>
              <p className="text-xs leading-relaxed text-zinc-600 dark:text-zinc-400">{data.aiInsights.interviewConversionInsight}</p>
            </div>
            <div className="space-y-2.5 rounded-lg border border-zinc-200/80 bg-zinc-50/70 p-3.5 dark:border-zinc-800 dark:bg-zinc-900/40">
              <div>
                <p className="text-[11px] font-semibold uppercase tracking-wider text-zinc-500">Target & Recommended Roles</p>
                <div className="mt-1.5 flex flex-wrap gap-1.5">
                  {data.aiInsights.recommendedRoles.map((r) => (
                    <Badge key={r} variant="secondary">
                      {r}
                    </Badge>
                  ))}
                </div>
              </div>
              <div>
                <p className="text-[11px] font-semibold uppercase tracking-wider text-zinc-500">Resume & Skill Focus</p>
                <ul className="mt-1 space-y-1 text-xs text-zinc-600 dark:text-zinc-400">
                  {data.aiInsights.resumeSuggestions.slice(0, 2).map((tip, i) => (
                    <li key={i}>• {tip}</li>
                  ))}
                </ul>
              </div>
            </div>
          </CardContent>
        </Card>
      </div>

      {/* Activity & Upcoming Events */}
      <div className="grid grid-cols-1 gap-4 lg:grid-cols-2">
        <Card>
          <CardHeader className="flex flex-row items-center justify-between">
            <div>
              <CardTitle>Recent Activity</CardTitle>
              <CardDescription>Application updates, timeline milestones, and detected emails</CardDescription>
            </div>
            <Link to="/applications" className="text-xs font-medium text-indigo-600 hover:underline dark:text-indigo-400">
              View all
            </Link>
          </CardHeader>
          <CardContent>
            {data.recentActivity.length === 0 ? (
              <p className="py-6 text-center text-xs text-zinc-500">No recent activity yet.</p>
            ) : (
              <div className="space-y-3">
                {data.recentActivity.slice(0, 7).map((act) => (
                  <Link
                    key={act.id}
                    to={act.linkUrl || '/applications'}
                    className="flex items-start justify-between gap-3 rounded-lg p-2 transition-colors hover:bg-zinc-50 dark:hover:bg-zinc-900/60"
                  >
                    <div className="min-w-0">
                      <p className="truncate text-xs font-medium text-zinc-900 dark:text-zinc-100">{act.title}</p>
                      <p className="truncate text-[11px] text-zinc-500 dark:text-zinc-400">{act.description}</p>
                    </div>
                    <span className="shrink-0 text-[10px] text-zinc-400">{formatRelativeTime(act.timestamp)}</span>
                  </Link>
                ))}
              </div>
            )}
          </CardContent>
        </Card>

        <Card>
          <CardHeader className="flex flex-row items-center justify-between">
            <div>
              <CardTitle>Upcoming Events</CardTitle>
              <CardDescription>Interviews, assessment deadlines, and follow-up reminders</CardDescription>
            </div>
            <Link to="/calendar" className="text-xs font-medium text-indigo-600 hover:underline dark:text-indigo-400">
              Open calendar
            </Link>
          </CardHeader>
          <CardContent>
            {data.upcomingEvents.length === 0 ? (
              <p className="py-6 text-center text-xs text-zinc-500">No upcoming interviews or deadlines.</p>
            ) : (
              <div className="space-y-2.5">
                {data.upcomingEvents.map((ev) => (
                  <Link
                    key={ev.id}
                    to={ev.linkUrl || '/calendar'}
                    className="flex items-center justify-between gap-3 rounded-lg border border-zinc-100 p-2.5 transition-colors hover:border-zinc-200 hover:bg-zinc-50 dark:border-zinc-800/80 dark:hover:bg-zinc-900/60"
                  >
                    <div className="min-w-0">
                      <div className="flex items-center gap-2">
                        <Badge variant={ev.kind === 'INTERVIEW' ? 'default' : 'warning'}>{formatEnumLabel(ev.kind)}</Badge>
                        <span className="truncate text-xs font-medium">{ev.title}</span>
                      </div>
                      <p className="mt-0.5 truncate text-[11px] text-zinc-500">{ev.subtitle}</p>
                    </div>
                    <div className="shrink-0 text-right font-mono text-[11px] text-zinc-600 dark:text-zinc-300">
                      <div>{formatDate(ev.date)}</div>
                      <div className="text-[10px] text-zinc-400">{ev.time}</div>
                    </div>
                  </Link>
                ))}
              </div>
            )}
          </CardContent>
        </Card>
      </div>

      <ApplicationFormModal open={addOpen} onOpenChange={setAddOpen} resumes={resumes} />
    </div>
  );
}
