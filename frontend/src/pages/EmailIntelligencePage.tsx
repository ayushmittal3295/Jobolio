import React, { useState } from 'react';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { toast } from 'sonner';
import {
  Mail,
  RefreshCw,
  Check,
  X,
  ShieldCheck,
  AlertCircle,
  FlaskConical,
  Trash2,
  Send,
  ExternalLink,
  Link2,
} from 'lucide-react';
import { api, getErrorMessage } from '@/lib/api';
import { cn, formatDate, formatEnumLabel } from '@/lib/utils';
import { Button } from '@/components/ui/button';
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from '@/components/ui/card';
import { Input, SelectInput, Textarea } from '@/components/ui/input';
import { Badge } from '@/components/ui/badge';
import { EmptyState, Skeleton } from '@/components/ui/feedback';
import type { Application, EmailIntelligenceDashboard, PageResponse } from '@/types';

function decodeSnippetEntities(text: string): string {
  return text
    .replace(/&#39;|&#x27;/g, "'")
    .replace(/&quot;/g, '"')
    .replace(/&amp;/g, '&')
    .replace(/&lt;/g, '<')
    .replace(/&gt;/g, '>');
}

function formatLinkLabel(rawUrl: string): string {
  try {
    const parsed = new URL(rawUrl);
    const shortPath = parsed.pathname.length > 26 ? `${parsed.pathname.slice(0, 26)}…` : parsed.pathname;
    return `${parsed.hostname}${shortPath === '/' ? '' : shortPath}`;
  } catch {
    return rawUrl.length > 48 ? `${rawUrl.slice(0, 48)}…` : rawUrl;
  }
}

export function EmailIntelligencePage() {
  const queryClient = useQueryClient();
  const [syncing, setSyncing] = useState(false);
  const [filterStatus, setFilterStatus] = useState<'ALL' | 'PENDING' | 'APPROVED' | 'REJECTED'>('ALL');
  const [sourceFilter, setSourceFilter] = useState<'ALL' | 'REAL' | 'DEMO'>('ALL');
  const [overrideApps, setOverrideApps] = useState<Record<number, string>>({});

  // Custom email analyzer form
  const [senderEmail, setSenderEmail] = useState('');
  const [senderName, setSenderName] = useState('');
  const [subject, setSubject] = useState('');
  const [body, setBody] = useState('');
  const [analyzingCustom, setAnalyzingCustom] = useState(false);

  const { data, isLoading } = useQuery({
    queryKey: ['email-intelligence'],
    queryFn: async () => (await api.get<EmailIntelligenceDashboard>('/email/dashboard')).data,
  });

  const { data: appsData } = useQuery({
    queryKey: ['applications', 'lookup'],
    queryFn: async () => (await api.get<PageResponse<Application>>('/applications', { params: { size: 100 } })).data,
  });

  const refreshAll = () => {
    queryClient.invalidateQueries({ queryKey: ['email-intelligence'] });
    queryClient.invalidateQueries({ queryKey: ['applications'] });
    queryClient.invalidateQueries({ queryKey: ['dashboard'] });
    queryClient.invalidateQueries({ queryKey: ['interviews'] });
    queryClient.invalidateQueries({ queryKey: ['notifications'] });
  };

  const connectGmail = async () => {
    try {
      const res = await api.get<{ authorizationUrl: string }>('/email/gmail/auth-url');
      window.location.href = res.data.authorizationUrl;
    } catch (err) {
      toast.error(getErrorMessage(err));
    }
  };

  const syncGmail = async () => {
    setSyncing(true);
    try {
      await api.post('/email/gmail/sync');
      toast.success('Gmail inbox synchronized');
      refreshAll();
    } catch (err) {
      toast.error(getErrorMessage(err));
    } finally {
      setSyncing(false);
    }
  };

  const runDemoScan = async () => {
    setSyncing(true);
    try {
      await api.post('/email/demo-scan');
      toast.success('Sample job emails scanned (Demo Data)');
      refreshAll();
    } catch (err) {
      toast.error(getErrorMessage(err));
    } finally {
      setSyncing(false);
    }
  };

  const disconnectGmail = async () => {
    await api.post('/email/gmail/disconnect');
    toast.success('Gmail disconnected');
    refreshAll();
  };

  const deleteEmailData = async () => {
    if (!window.confirm('Delete all stored email-derived records and suggestions?')) return;
    await api.delete('/email/data');
    toast.success('Email-derived data deleted');
    refreshAll();
  };

  const clearDemoData = async () => {
    await api.delete('/email/demo-data');
    toast.success('Demo sample emails cleared');
    refreshAll();
  };

  const handleApprove = async (suggestionId: number) => {
    try {
      const overrideId = overrideApps[suggestionId];
      await api.post(`/email/suggestions/${suggestionId}/approve`, {
        overrideApplicationId: overrideId ? Number(overrideId) : null,
      });
      toast.success('Confirmed and applied to your Jobolio pipeline');
      refreshAll();
    } catch (err) {
      toast.error(getErrorMessage(err));
    }
  };

  const handleReject = async (suggestionId: number) => {
    try {
      await api.post(`/email/suggestions/${suggestionId}/reject`);
      toast.success('Suggestion dismissed');
      refreshAll();
    } catch (err) {
      toast.error(getErrorMessage(err));
    }
  };

  const handleCustomAnalyze = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!senderEmail.trim() || !subject.trim() || !body.trim()) return;
    setAnalyzingCustom(true);
    try {
      await api.post('/email/analyze-manual', { senderEmail, senderName, subject, body });
      toast.success('Email analyzed & queued for review');
      setSenderEmail('');
      setSenderName('');
      setSubject('');
      setBody('');
      refreshAll();
    } catch (err) {
      toast.error(getErrorMessage(err));
    } finally {
      setAnalyzingCustom(false);
    }
  };

  if (isLoading || !data) {
    return <Skeleton className="h-96" />;
  }

  const { integration } = data;
  const hasDemoItems = data.items.some((i) => i.demo);
  const filteredItems = data.items.filter(
    (i) =>
      (filterStatus === 'ALL' || i.approvalStatus === filterStatus) &&
      (sourceFilter === 'ALL' || (sourceFilter === 'REAL' ? !i.demo : i.demo))
  );
  const allApps = appsData?.items || [];

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <h1 className="text-xl font-semibold tracking-tight">Email Intelligence</h1>
          <p className="text-xs text-zinc-500 dark:text-zinc-400">
            AI classification, structured recruiter extraction, and human-verified application status updates.
          </p>
        </div>
        <div className="flex flex-wrap items-center gap-2">
          {integration.syncStatus === 'CONNECTED' ? (
            <>
              <Button size="sm" onClick={syncGmail} disabled={syncing}>
                <RefreshCw className={cn('h-3.5 w-3.5', syncing && 'animate-spin')} />
                Sync Gmail Now
              </Button>
              <Button size="sm" variant="outline" onClick={disconnectGmail}>
                Disconnect
              </Button>
            </>
          ) : (
            <Button size="sm" onClick={connectGmail} disabled={!integration.gmailOAuthConfigured}>
              <Mail className="h-3.5 w-3.5" />
              Connect Gmail (OAuth 2.0)
            </Button>
          )}
          <Button size="sm" variant="outline" onClick={runDemoScan} disabled={syncing}>
            <FlaskConical className="h-3.5 w-3.5 text-amber-600" />
            Run Demo Email Scan
          </Button>
          {data.emailsProcessed > 0 && (
            <Button size="sm" variant="ghost" onClick={deleteEmailData} title="Delete stored email-derived data">
              <Trash2 className="h-3.5 w-3.5 text-rose-500" />
            </Button>
          )}
        </div>
      </div>

      {/* Gmail OAuth Status Banner */}
      <Card
        className={cn(
          'border',
          integration.syncStatus === 'CONNECTED'
            ? 'border-emerald-200 bg-emerald-50/40 dark:border-emerald-900 dark:bg-emerald-950/20'
            : 'border-zinc-200 dark:border-zinc-800'
        )}
      >
        <CardContent className="flex flex-wrap items-start justify-between gap-4 p-4">
          <div className="flex items-start gap-3">
            <div className="mt-0.5 rounded-lg bg-white p-2 shadow-xs dark:bg-zinc-900">
              {integration.syncStatus === 'CONNECTED' ? (
                <ShieldCheck className="h-5 w-5 text-emerald-600" />
              ) : (
                <AlertCircle className="h-5 w-5 text-amber-600" />
              )}
            </div>
            <div className="space-y-1 text-xs">
              <div className="flex flex-wrap items-center gap-2">
                <span className="font-semibold">Gmail Integration Status:</span>
                <Badge variant={integration.syncStatus === 'CONNECTED' ? 'success' : 'warning'}>
                  {formatEnumLabel(integration.syncStatus)}
                </Badge>
                {integration.connectedEmail && <span className="font-mono text-zinc-600 dark:text-zinc-300">{integration.connectedEmail}</span>}
              </div>
              <p className="max-w-3xl text-zinc-600 dark:text-zinc-400">{integration.setupInstructions}</p>
              <p className="text-[11px] text-zinc-500">
                Permissions: <span className="font-mono">{integration.scopes}</span> (read-only inbox processing; tokens encrypted at rest with AES-256-GCM; passwords never requested or stored).
              </p>
            </div>
          </div>
          {integration.lastSyncedAt && (
            <span className="font-mono text-[11px] text-zinc-500">Last sync: {formatDate(integration.lastSyncedAt)}</span>
          )}
        </CardContent>
      </Card>

      {/* Metrics Strip */}
      <div className="grid grid-cols-2 gap-3 sm:grid-cols-4 lg:grid-cols-7">
        {[
          { label: 'Emails Processed', val: data.emailsProcessed },
          { label: 'Job-Related', val: data.jobRelatedDetected },
          { label: 'Pending Review', val: data.pendingConfirmations },
          { label: 'Interviews', val: data.interviewsDetected },
          { label: 'Assessments', val: data.assessmentsDetected },
          { label: 'Offers', val: data.offersDetected },
          { label: 'Rejections', val: data.rejectionsDetected },
        ].map((m) => (
          <Card key={m.label}>
            <CardContent className="p-3.5">
              <p className="text-[11px] text-zinc-500">{m.label}</p>
              <p className="mt-1 text-xl font-semibold tabular-nums">{m.val}</p>
            </CardContent>
          </Card>
        ))}
      </div>

      <div className="grid grid-cols-1 gap-5 lg:grid-cols-3">
        {/* Review Queue */}
        <div className="space-y-4 lg:col-span-2">
          <div className="flex flex-wrap items-center justify-between gap-2">
            <h2 className="text-sm font-semibold">Detected Emails & Suggested Updates</h2>
            <div className="flex flex-wrap items-center gap-2">
              {hasDemoItems && (
                <Button size="sm" variant="outline" onClick={clearDemoData}>
                  Clear Demo Samples
                </Button>
              )}
              <div className="flex gap-1">
                {([
                  { id: 'ALL', label: 'All Sources' },
                  { id: 'REAL', label: 'Gmail Inbox' },
                  { id: 'DEMO', label: 'Demo' },
                ] as const).map((src) => (
                  <button
                    key={src.id}
                    onClick={() => setSourceFilter(src.id)}
                    className={cn(
                      'rounded-md px-2 py-1 text-xs font-medium',
                      sourceFilter === src.id
                        ? 'bg-zinc-900 text-white dark:bg-zinc-100 dark:text-zinc-900'
                        : 'bg-zinc-100 text-zinc-600 hover:bg-zinc-200 dark:bg-zinc-800 dark:text-zinc-300'
                    )}
                  >
                    {src.label}
                  </button>
                ))}
              </div>
              <div className="flex gap-1">
                {(['ALL', 'PENDING', 'APPROVED', 'REJECTED'] as const).map((st) => (
                  <button
                    key={st}
                    onClick={() => setFilterStatus(st)}
                    className={cn(
                      'rounded-md px-2.5 py-1 text-xs font-medium',
                      filterStatus === st
                        ? 'bg-indigo-600 text-white'
                        : 'bg-zinc-100 text-zinc-600 hover:bg-zinc-200 dark:bg-zinc-800 dark:text-zinc-300'
                    )}
                  >
                    {formatEnumLabel(st)}
                  </button>
                ))}
              </div>
            </div>
          </div>

          {filteredItems.length === 0 ? (
            <EmptyState
              icon={Mail}
              title="No emails in this view"
              description="Connect Gmail or run a Demo Sample Email Scan to inspect AI extraction and matching."
              action={
                <Button size="sm" variant="outline" onClick={runDemoScan}>
                  <FlaskConical className="h-3.5 w-3.5 text-amber-600" /> Load Demo Sample Emails
                </Button>
              }
            />
          ) : (
            <div className="space-y-3">
              {filteredItems.map((item) => (
                <Card key={item.suggestionId} className="overflow-hidden">
                  <CardContent className="min-w-0 space-y-3 p-4 text-xs">
                    <div className="flex flex-wrap items-start justify-between gap-2">
                      <div className="min-w-0 flex-1">
                        <div className="flex flex-wrap items-center gap-2">
                          <Badge>{formatEnumLabel(item.classification)}</Badge>
                          {item.demo && (
                            <Badge variant="warning">Demo Sample</Badge>
                          )}
                          <Badge
                            variant={
                              item.approvalStatus === 'PENDING'
                                ? 'outline'
                                : item.approvalStatus === 'REJECTED'
                                  ? 'danger'
                                  : 'success'
                            }
                          >
                            {formatEnumLabel(item.approvalStatus)}
                          </Badge>
                          <span className="font-mono text-[11px] text-zinc-500">
                            {Math.round(item.confidenceScore)}% AI confidence
                          </span>
                        </div>
                        <h3 className="mt-1.5 text-sm font-semibold text-zinc-900 dark:text-zinc-100">{item.subject}</h3>
                        <p className="text-[11px] text-zinc-500">
                          From {item.senderName ? `${item.senderName} <${item.senderEmail}>` : item.senderEmail} · {formatDate(item.receivedAt)}
                        </p>
                      </div>
                    </div>

                    <p className="break-words rounded-lg bg-zinc-50 p-2.5 text-zinc-600 dark:bg-zinc-900/60 dark:text-zinc-400">
                      {decodeSnippetEntities(item.snippet)}
                    </p>

                    {/* Extracted Fields */}
                    <div className="grid min-w-0 grid-cols-2 gap-2 rounded-lg border border-zinc-100 p-2.5 sm:grid-cols-4 dark:border-zinc-800">
                      <div>
                        <span className="text-[10px] text-zinc-400">Company</span>
                        <p className="font-medium">{item.extractedCompany || '—'}</p>
                      </div>
                      <div>
                        <span className="text-[10px] text-zinc-400">Job Title</span>
                        <p className="font-medium">{item.extractedJobTitle || '—'}</p>
                      </div>
                      <div>
                        <span className="text-[10px] text-zinc-400">Suggested Status</span>
                        <p className="font-medium">{item.suggestedStatus ? formatEnumLabel(item.suggestedStatus) : '—'}</p>
                      </div>
                      <div>
                        <span className="text-[10px] text-zinc-400">Key Date</span>
                        <p className="font-mono font-medium">
                          {item.extractedInterviewDate || item.extractedAssessmentDeadline || '—'}
                          {item.extractedInterviewTime ? ` ${item.extractedInterviewTime}` : ''}
                        </p>
                      </div>
                      {item.extractedLinks.length > 0 && (
                        <div className="col-span-full flex min-w-0 flex-wrap gap-1.5 pt-1">
                          {Array.from(new Set(item.extractedLinks)).map((lnk) => (
                            <a
                              key={lnk}
                              href={lnk}
                              target="_blank"
                              rel="noreferrer"
                              title={lnk}
                              className="inline-flex max-w-full items-center gap-1.5 overflow-hidden rounded-md border border-indigo-200 bg-indigo-50/70 px-2 py-1 text-[11px] text-indigo-700 hover:bg-indigo-100 dark:border-indigo-900/60 dark:bg-indigo-950/40 dark:text-indigo-300 dark:hover:bg-indigo-950/70"
                            >
                              <ExternalLink className="h-3 w-3 shrink-0" />
                              <span className="truncate">{formatLinkLabel(lnk)}</span>
                            </a>
                          ))}
                        </div>
                      )}
                    </div>

                    {/* Matching & Approval Controls */}
                    <div className="flex flex-wrap items-center justify-between gap-3 pt-1">
                      <div className="flex flex-1 flex-wrap items-center gap-2 text-[11px] text-zinc-500">
                        <Link2 className="h-3.5 w-3.5 text-indigo-500" />
                        <span>
                          {item.suggestedApplicationTitle
                            ? `Matched: ${item.suggestedApplicationTitle} (${Math.round(item.matchConfidence)}%)`
                            : `New Application Suggested (${Math.round(item.matchConfidence)}%)`}
                        </span>
                      </div>

                      {item.approvalStatus === 'PENDING' && (
                        <div className="flex flex-wrap items-center gap-2">
                          <SelectInput
                            value={overrideApps[item.suggestionId] ?? (item.suggestedApplicationId ? String(item.suggestedApplicationId) : '')}
                            onChange={(e) => setOverrideApps((prev) => ({ ...prev, [item.suggestionId]: e.target.value }))}
                            className="h-8 w-52 text-xs"
                          >
                            <option value="">Create new application</option>
                            {allApps.map((a) => (
                              <option key={a.id} value={a.id}>
                                Link: {a.companyName} — {a.jobTitle}
                              </option>
                            ))}
                          </SelectInput>
                          <Button size="sm" onClick={() => handleApprove(item.suggestionId)}>
                            <Check className="h-3.5 w-3.5" /> Confirm
                          </Button>
                          <Button size="sm" variant="outline" onClick={() => handleReject(item.suggestionId)}>
                            <X className="h-3.5 w-3.5" /> Reject
                          </Button>
                        </div>
                      )}
                    </div>
                  </CardContent>
                </Card>
              ))}
            </div>
          )}
        </div>

        {/* Right: Analyze Custom Email */}
        <Card className="h-fit">
          <CardHeader>
            <CardTitle>Test Email Classifier</CardTitle>
            <CardDescription>
              Paste any recruiter email to test structured extraction & application matching without connecting Gmail.
            </CardDescription>
          </CardHeader>
          <CardContent>
            <form onSubmit={handleCustomAnalyze} className="space-y-3">
              <div>
                <label className="mb-1 block text-xs font-medium">Sender Email *</label>
                <Input
                  type="email"
                  value={senderEmail}
                  onChange={(e) => setSenderEmail(e.target.value)}
                  placeholder="recruiter@stripe.com"
                  required
                />
              </div>
              <div>
                <label className="mb-1 block text-xs font-medium">Sender Name</label>
                <Input value={senderName} onChange={(e) => setSenderName(e.target.value)} placeholder="Alex Rivera" />
              </div>
              <div>
                <label className="mb-1 block text-xs font-medium">Subject *</label>
                <Input
                  value={subject}
                  onChange={(e) => setSubject(e.target.value)}
                  placeholder="Interview Invitation: Backend Engineer at Stripe"
                  required
                />
              </div>
              <div>
                <label className="mb-1 block text-xs font-medium">Email Body *</label>
                <Textarea
                  value={body}
                  onChange={(e) => setBody(e.target.value)}
                  rows={5}
                  placeholder="Paste email body with dates, links, or status updates..."
                  required
                />
              </div>
              <Button type="submit" className="w-full" disabled={analyzingCustom}>
                <Send className="h-3.5 w-3.5" />
                {analyzingCustom ? 'Extracting...' : 'Classify & Extract'}
              </Button>
            </form>
          </CardContent>
        </Card>
      </div>
    </div>
  );
}
