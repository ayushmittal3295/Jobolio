import React, { useState } from 'react';
import { useQuery } from '@tanstack/react-query';
import {
  BarChart,
  Bar,
  LineChart,
  Line,
  XAxis,
  YAxis,
  CartesianGrid,
  Tooltip,
  ResponsiveContainer,
} from 'recharts';
import { Download, Info, BarChart3 } from 'lucide-react';
import { api } from '@/lib/api';
import { formatEnumLabel } from '@/lib/utils';
import { Button } from '@/components/ui/button';
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from '@/components/ui/card';
import { Input, SelectInput } from '@/components/ui/input';
import { Skeleton } from '@/components/ui/feedback';
import type { FullAnalytics } from '@/types';

export function AnalyticsPage() {
  const [range, setRange] = useState('all');
  const [customFrom, setCustomFrom] = useState('');
  const [customTo, setCustomTo] = useState('');

  const { data, isLoading } = useQuery({
    queryKey: ['analytics', range, customFrom, customTo],
    queryFn: async () =>
      (
        await api.get<FullAnalytics>('/analytics', {
          params: {
            range,
            from: range === 'custom' && customFrom ? customFrom : undefined,
            to: range === 'custom' && customTo ? customTo : undefined,
          },
        })
      ).data,
  });

  const exportCsv = async () => {
    const res = await api.get('/analytics/export-csv', { responseType: 'blob' });
    const url = window.URL.createObjectURL(new Blob([res.data]));
    const a = document.createElement('a');
    a.href = url;
    a.download = 'jobolio-applications.csv';
    a.click();
    window.URL.revokeObjectURL(url);
  };

  if (isLoading || !data) {
    return <Skeleton className="h-96" />;
  }

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <h1 className="text-xl font-semibold tracking-tight">Analytics</h1>
          <p className="text-xs text-zinc-500 dark:text-zinc-400">
            Conversion funnel, velocity metrics, source efficiency, and resume performance from live MySQL records.
          </p>
        </div>

        <div className="flex flex-wrap items-center gap-2">
          <SelectInput value={range} onChange={(e) => setRange(e.target.value)} className="w-40">
            <option value="all">All Time</option>
            <option value="7d">Last 7 days</option>
            <option value="30d">Last 30 days</option>
            <option value="90d">Last 90 days</option>
            <option value="6m">Last 6 months</option>
            <option value="1y">Last 1 year</option>
            <option value="custom">Custom range</option>
          </SelectInput>
          {range === 'custom' && (
            <>
              <Input type="date" value={customFrom} onChange={(e) => setCustomFrom(e.target.value)} className="w-36" />
              <Input type="date" value={customTo} onChange={(e) => setCustomTo(e.target.value)} className="w-36" />
            </>
          )}
          <Button size="sm" variant="outline" onClick={exportCsv}>
            <Download className="h-3.5 w-3.5" />
            Export CSV
          </Button>
        </div>
      </div>

      {/* Rate Cards */}
      <div className="grid grid-cols-2 gap-3 sm:grid-cols-4 lg:grid-cols-7">
        {[
          { label: 'Total Tracked', val: data.totalApplications, tip: 'All applications in selected range' },
          { label: 'Response Rate', val: `${data.responseRate}%`, tip: data.metricExplanations.responseRate },
          { label: 'Assessment Rate', val: `${data.assessmentRate}%`, tip: data.metricExplanations.assessmentRate },
          { label: 'Interview Rate', val: `${data.interviewRate}%`, tip: data.metricExplanations.interviewRate },
          { label: 'Offer Rate', val: `${data.offerRate}%`, tip: data.metricExplanations.offerRate },
          { label: 'Avg Days to Response', val: data.avgDaysToResponse != null ? `${data.avgDaysToResponse}d` : '—', tip: data.metricExplanations.avgDaysToResponse },
          { label: 'Avg Days to Interview', val: data.avgDaysToInterview != null ? `${data.avgDaysToInterview}d` : '—', tip: 'Calendar days from applied to interview' },
        ].map((m) => (
          <Card key={m.label} title={m.tip}>
            <CardContent className="p-3.5">
              <div className="flex items-center justify-between text-[11px] text-zinc-500">
                <span>{m.label}</span>
                <Info className="h-3 w-3 opacity-60" />
              </div>
              <p className="mt-1.5 text-xl font-semibold tabular-nums">{m.val}</p>
            </CardContent>
          </Card>
        ))}
      </div>

      {/* Funnel + Monthly Velocity */}
      <div className="grid grid-cols-1 gap-4 lg:grid-cols-2">
        <Card>
          <CardHeader>
            <CardTitle>Application Conversion Funnel</CardTitle>
            <CardDescription>Stage-by-stage progression across submitted applications</CardDescription>
          </CardHeader>
          <CardContent className="space-y-3">
            {data.conversionFunnel.map((stage) => (
              <div key={stage.stage} className="space-y-1">
                <div className="flex items-center justify-between text-xs">
                  <span className="font-medium">{stage.stage}</span>
                  <span className="font-mono text-zinc-500">
                    {stage.count} ({stage.percentage}%)
                  </span>
                </div>
                <div className="h-2.5 w-full overflow-hidden rounded-full bg-zinc-100 dark:bg-zinc-800">
                  <div
                    className="h-full rounded-full bg-indigo-600 transition-all dark:bg-indigo-500"
                    style={{ width: `${Math.max(3, stage.percentage)}%` }}
                  />
                </div>
              </div>
            ))}
          </CardContent>
        </Card>

        <Card>
          <CardHeader>
            <CardTitle>Monthly Application Volume</CardTitle>
            <CardDescription>Applications, interviews, and offers by month</CardDescription>
          </CardHeader>
          <CardContent className="h-64">
            <ResponsiveContainer width="100%" height="100%">
              <LineChart data={data.applicationsByMonth}>
                <CartesianGrid strokeDasharray="3 3" stroke="rgba(161,161,170,0.2)" />
                <XAxis dataKey="period" tick={{ fontSize: 11 }} stroke="#71717a" />
                <YAxis allowDecimals={false} tick={{ fontSize: 11 }} stroke="#71717a" />
                <Tooltip contentStyle={{ fontSize: 12, borderRadius: 8 }} />
                <Line type="monotone" dataKey="applications" name="Applications" stroke="#4f46e5" strokeWidth={2} />
                <Line type="monotone" dataKey="interviews" name="Interviews" stroke="#0ea5e9" strokeWidth={2} />
                <Line type="monotone" dataKey="offers" name="Offers" stroke="#10b981" strokeWidth={2} />
              </LineChart>
            </ResponsiveContainer>
          </CardContent>
        </Card>
      </div>

      {/* Breakdown Charts */}
      <div className="grid grid-cols-1 gap-4 lg:grid-cols-3">
        {[
          { title: 'By Job Source', items: data.applicationsBySource },
          { title: 'Top Companies', items: data.applicationsByCompany },
          { title: 'By Location', items: data.applicationsByLocation },
        ].map((chart) => (
          <Card key={chart.title}>
            <CardHeader>
              <CardTitle>{chart.title}</CardTitle>
            </CardHeader>
            <CardContent className="h-56">
              {chart.items.length === 0 ? (
                <div className="flex h-full items-center justify-center text-xs text-zinc-500">No data in range.</div>
              ) : (
                <ResponsiveContainer width="100%" height="100%">
                  <BarChart data={chart.items} layout="vertical" margin={{ left: 10 }}>
                    <CartesianGrid strokeDasharray="3 3" stroke="rgba(161,161,170,0.2)" />
                    <XAxis type="number" allowDecimals={false} tick={{ fontSize: 11 }} stroke="#71717a" />
                    <YAxis type="category" dataKey="label" width={110} tick={{ fontSize: 11 }} stroke="#71717a" />
                    <Tooltip contentStyle={{ fontSize: 12, borderRadius: 8 }} />
                    <Bar dataKey="count" fill="#4f46e5" radius={[0, 4, 4, 0]} />
                  </BarChart>
                </ResponsiveContainer>
              )}
            </CardContent>
          </Card>
        ))}
      </div>

      {/* Resume Performance Table + Status + Explanations */}
      <div className="grid grid-cols-1 gap-4 lg:grid-cols-2">
        <Card>
          <CardHeader>
            <CardTitle className="flex items-center gap-1.5">
              <BarChart3 className="h-4 w-4" /> Resume Version Performance
            </CardTitle>
            <CardDescription>Response and interview rates by linked resume version</CardDescription>
          </CardHeader>
          <CardContent>
            {data.resumePerformance.length === 0 ? (
              <p className="text-xs text-zinc-500">Upload and link resumes to applications to compare version performance.</p>
            ) : (
              <div className="overflow-x-auto">
                <table className="w-full text-left text-xs">
                  <thead className="border-b border-zinc-200 text-[11px] uppercase text-zinc-500 dark:border-zinc-800">
                    <tr>
                      <th className="py-2">Resume Version</th>
                      <th className="py-2">Apps</th>
                      <th className="py-2">Interviews</th>
                      <th className="py-2">Offers</th>
                      <th className="py-2 text-right">Response Rate</th>
                    </tr>
                  </thead>
                  <tbody className="divide-y divide-zinc-100 dark:divide-zinc-800">
                    {data.resumePerformance.map((r) => (
                      <tr key={r.resumeId}>
                        <td className="py-2.5 font-medium">{r.versionName}</td>
                        <td className="py-2.5 font-mono">{r.applicationsCount}</td>
                        <td className="py-2.5 font-mono">{r.interviewsCount}</td>
                        <td className="py-2.5 font-mono">{r.offersCount}</td>
                        <td className="py-2.5 text-right font-mono font-semibold text-indigo-600 dark:text-indigo-400">
                          {r.responseRate}%
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            )}
          </CardContent>
        </Card>

        <Card>
          <CardHeader>
            <CardTitle>Metric Definitions & Top Roles</CardTitle>
            <CardDescription>Transparent calculation formulas behind every KPI</CardDescription>
          </CardHeader>
          <CardContent className="space-y-3 text-xs">
            {Object.entries(data.metricExplanations).map(([k, desc]) => (
              <div key={k} className="rounded-lg border border-zinc-100 p-2.5 dark:border-zinc-800">
                <span className="font-semibold text-zinc-800 dark:text-zinc-200">{formatEnumLabel(k.replace(/([A-Z])/g, '_$1'))}</span>
                <p className="mt-0.5 text-zinc-500">{desc}</p>
              </div>
            ))}
          </CardContent>
        </Card>
      </div>
    </div>
  );
}
