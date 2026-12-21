import React, { useState } from 'react';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { toast } from 'sonner';
import {
  Compass,
  Bookmark,
  BookmarkCheck,
  ExternalLink,
  Plus,
  Upload,
  CheckCircle2,
  Search,
  Sparkles,
  ShieldCheck,
  ShieldAlert,
} from 'lucide-react';
import { api, getErrorMessage } from '@/lib/api';
import { cn, formatDate, formatEnumLabel } from '@/lib/utils';
import { Button } from '@/components/ui/button';
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from '@/components/ui/card';
import { Input, SelectInput, Textarea } from '@/components/ui/input';
import { Badge } from '@/components/ui/badge';
import { Dialog, DialogContent, DialogDescription, DialogHeader, DialogTitle } from '@/components/ui/dialog';
import { EmptyState, Skeleton } from '@/components/ui/feedback';
import type { Job, JobMatch, JobSecurityScan, Resume } from '@/types';

export function DiscoverJobsPage() {
  const queryClient = useQueryClient();
  const [q, setQ] = useState('');
  const [location, setLocation] = useState('');
  const [workMode, setWorkMode] = useState('ALL');
  const [employmentType, setEmploymentType] = useState('ALL');
  const [savedOnly, setSavedOnly] = useState(false);

  const [addOpen, setAddOpen] = useState(false);
  const [companyName, setCompanyName] = useState('');
  const [title, setTitle] = useState('');
  const [source, setSource] = useState('URL_CAPTURE');
  const [jobUrl, setJobUrl] = useState('');
  const [jobLocation, setJobLocation] = useState('');
  const [salaryRange, setSalaryRange] = useState('');
  const [jobWorkMode, setJobWorkMode] = useState('REMOTE');
  const [description, setDescription] = useState('');

  const [matchResult, setMatchResult] = useState<JobMatch | null>(null);
  const [matchOpen, setMatchOpen] = useState(false);

  const [guardOpen, setGuardOpen] = useState(false);
  const [guardTitle, setGuardTitle] = useState('');
  const [guardCompany, setGuardCompany] = useState('');
  const [guardDescription, setGuardDescription] = useState('');
  const [guardScanning, setGuardScanning] = useState(false);
  const [guardResult, setGuardResult] = useState<JobSecurityScan | null>(null);

  const { data: jobs = [], isLoading } = useQuery({
    queryKey: ['jobs', q, location, workMode, employmentType, savedOnly],
    queryFn: async () =>
      (
        await api.get<Job[]>('/jobs', {
          params: {
            q: q || undefined,
            location: location || undefined,
            workMode,
            employmentType,
            savedOnly,
          },
        })
      ).data,
  });

  const { data: resumes = [] } = useQuery({
    queryKey: ['resumes'],
    queryFn: async () => (await api.get<Resume[]>('/resumes')).data,
  });

  const toggleSave = async (jobId: number) => {
    try {
      await api.post(`/jobs/${jobId}/save`);
      queryClient.invalidateQueries({ queryKey: ['jobs'] });
    } catch (err) {
      toast.error(getErrorMessage(err));
    }
  };

  const applyToJob = async (job: Job) => {
    try {
      await api.post(`/jobs/${job.id}/apply`, null, { params: { status: 'APPLIED' } });
      toast.success(`Added ${job.companyName} — ${job.title} to Applications`);
      queryClient.invalidateQueries({ queryKey: ['jobs'] });
      queryClient.invalidateQueries({ queryKey: ['applications'] });
      queryClient.invalidateQueries({ queryKey: ['dashboard'] });
    } catch (err) {
      toast.error(getErrorMessage(err));
    }
  };

  const handleAddJob = async (e: React.FormEvent) => {
    e.preventDefault();
    try {
      await api.post('/jobs', {
        companyName,
        title,
        source,
        jobUrl: jobUrl || null,
        location: jobLocation || null,
        salaryRange: salaryRange || null,
        workMode: jobWorkMode,
        employmentType: 'FULL_TIME',
        description,
      });
      toast.success('Job captured into Discover Jobs');
      setAddOpen(false);
      setCompanyName('');
      setTitle('');
      setJobUrl('');
      setDescription('');
      queryClient.invalidateQueries({ queryKey: ['jobs'] });
    } catch (err) {
      toast.error(getErrorMessage(err));
    }
  };

  const handleCsvImport = async (e: React.ChangeEvent<HTMLInputElement>) => {
    const file = e.target.files?.[0];
    if (!file) return;
    const formData = new FormData();
    formData.append('file', file);
    try {
      const res = await api.post<Job[]>('/jobs/import-csv', formData, {
        headers: { 'Content-Type': 'multipart/form-data' },
      });
      toast.success(`Imported ${res.data.length} jobs from CSV`);
      queryClient.invalidateQueries({ queryKey: ['jobs'] });
    } catch (err) {
      toast.error(getErrorMessage(err));
    } finally {
      e.target.value = '';
    }
  };

  const runMatchForJob = async (job: Job) => {
    const primary = resumes.find((r) => r.primaryResume) || resumes[0];
    if (!primary) {
      toast.error('Upload a resume in Resume Lab first');
      return;
    }
    try {
      const res = await api.post<JobMatch>('/jobs/match', {
        resumeId: primary.id,
        jobId: job.id,
        jobTitle: job.title,
        companyName: job.companyName,
        jobDescription: job.description || job.title,
      });
      setMatchResult(res.data);
      setMatchOpen(true);
    } catch (err) {
      toast.error(getErrorMessage(err));
    }
  };

  const scanJobSecurity = async (titleInput: string, companyInput: string, descInput: string) => {
    if (!titleInput.trim()) {
      toast.error('Enter a job title to scan.');
      return;
    }
    setGuardScanning(true);
    try {
      const res = await api.post<JobSecurityScan>('/jobs/security-check', {
        title: titleInput.trim(),
        companyName: companyInput.trim(),
        description: descInput.trim(),
      });
      setGuardResult(res.data);
    } catch (err) {
      toast.error(getErrorMessage(err));
    } finally {
      setGuardScanning(false);
    }
  };

  const openGuardForJob = (job: Job) => {
    setGuardTitle(job.title);
    setGuardCompany(job.companyName);
    setGuardDescription(job.description || '');
    setGuardResult(null);
    setGuardOpen(true);
    scanJobSecurity(job.title, job.companyName, job.description || '');
  };

  const openManualGuard = () => {
    setGuardTitle('');
    setGuardCompany('');
    setGuardDescription('');
    setGuardResult(null);
    setGuardOpen(true);
  };

  return (
    <div className="space-y-5">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <h1 className="text-xl font-semibold tracking-tight">Discover Jobs</h1>
          <p className="text-xs text-zinc-500 dark:text-zinc-400">
            Capture job URLs, import CSV job feeds, filter opportunities, and convert listings into tracked applications.
          </p>
        </div>

        <div className="flex flex-wrap items-center gap-2">
          <Button size="sm" variant="outline" onClick={openManualGuard}>
            <ShieldCheck className="h-3.5 w-3.5 text-emerald-600" />
            Job Trust Guard
          </Button>
          <label className="inline-flex h-9 cursor-pointer items-center gap-2 rounded-lg border border-zinc-200 bg-white px-3 text-xs font-medium text-zinc-700 hover:bg-zinc-50 dark:border-zinc-800 dark:bg-zinc-900 dark:text-zinc-200">
            <Upload className="h-3.5 w-3.5" />
            Import CSV
            <input type="file" accept=".csv" className="hidden" onChange={handleCsvImport} />
          </label>
          <Button size="sm" onClick={() => setAddOpen(true)}>
            <Plus className="h-3.5 w-3.5" />
            Capture Job / URL
          </Button>
        </div>
      </div>

      {/* Filters */}
      <Card>
        <CardContent className="grid grid-cols-1 gap-2.5 p-3.5 sm:grid-cols-2 lg:grid-cols-5">
          <div className="relative lg:col-span-2">
            <Search className="absolute left-3 top-2.5 h-4 w-4 text-zinc-400" />
            <Input value={q} onChange={(e) => setQ(e.target.value)} placeholder="Search role, company, or skill..." className="pl-9" />
          </div>
          <Input value={location} onChange={(e) => setLocation(e.target.value)} placeholder="Filter location..." />
          <SelectInput value={workMode} onChange={(e) => setWorkMode(e.target.value)}>
            <option value="ALL">All Work Modes</option>
            <option value="REMOTE">Remote</option>
            <option value="HYBRID">Hybrid</option>
            <option value="ONSITE">Onsite</option>
          </SelectInput>
          <button
            onClick={() => setSavedOnly((s) => !s)}
            className={cn(
              'flex h-9 items-center justify-center gap-2 rounded-lg border text-xs font-medium transition-colors',
              savedOnly
                ? 'border-indigo-500 bg-indigo-50 text-indigo-700 dark:bg-indigo-950/60 dark:text-indigo-300'
                : 'border-zinc-200 bg-white text-zinc-700 dark:border-zinc-800 dark:bg-zinc-900 dark:text-zinc-300'
            )}
          >
            <Bookmark className="h-3.5 w-3.5" />
            Saved Only
          </button>
        </CardContent>
      </Card>

      {isLoading ? (
        <Skeleton className="h-72" />
      ) : jobs.length === 0 ? (
        <EmptyState
          icon={Compass}
          title="No jobs found"
          description="Capture a job posting link manually, import a CSV list, or connect via the browser capture API."
          action={
            <Button size="sm" onClick={() => setAddOpen(true)}>
              <Plus className="h-3.5 w-3.5" /> Add Job Listing
            </Button>
          }
        />
      ) : (
        <div className="grid grid-cols-1 gap-4 md:grid-cols-2">
          {jobs.map((job) => (
            <Card key={job.id}>
              <CardHeader className="pb-2">
                <div className="flex items-start justify-between gap-3">
                  <div>
                    <CardTitle className="text-base">{job.title}</CardTitle>
                    <CardDescription className="mt-0.5 font-medium text-zinc-700 dark:text-zinc-300">
                      {job.companyName} · {job.location || 'Flexible'}
                    </CardDescription>
                  </div>
                  <button
                    onClick={() => toggleSave(job.id)}
                    className="rounded-lg p-1.5 text-zinc-400 hover:bg-zinc-100 hover:text-indigo-600 dark:hover:bg-zinc-800"
                    title={job.saved ? 'Remove from saved' : 'Save job'}
                  >
                    {job.saved ? <BookmarkCheck className="h-4 w-4 text-indigo-600" /> : <Bookmark className="h-4 w-4" />}
                  </button>
                </div>
              </CardHeader>
              <CardContent className="space-y-3 text-xs">
                <div className="flex flex-wrap items-center gap-1.5">
                  <Badge variant="outline">{job.source}</Badge>
                  <Badge variant="secondary">{formatEnumLabel(job.workMode)}</Badge>
                  {job.salaryRange && <Badge variant="success">{job.salaryRange}</Badge>}
                  {typeof job.trustScore === 'number' && (
                    <button
                      type="button"
                      onClick={() => openGuardForJob(job)}
                      className="inline-flex items-center"
                      title="Click to inspect Pure-ML Job Trust Guard details"
                    >
                      <Badge
                        variant={
                          job.riskLevel === 'HIGH'
                            ? 'danger'
                            : job.riskLevel === 'MEDIUM'
                              ? 'warning'
                              : 'success'
                        }
                      >
                        {job.riskLevel === 'HIGH' ? (
                          <ShieldAlert className="h-3 w-3" />
                        ) : (
                          <ShieldCheck className="h-3 w-3" />
                        )}
                        Trust {job.trustScore}/100
                      </Badge>
                    </button>
                  )}
                  {job.postedAt && <span className="ml-auto text-[11px] text-zinc-400">Posted {formatDate(job.postedAt)}</span>}
                </div>

                {job.description && <p className="line-clamp-3 text-zinc-600 dark:text-zinc-400">{job.description}</p>}

                {job.skills.length > 0 && (
                  <div className="flex flex-wrap gap-1">
                    {job.skills.slice(0, 6).map((s) => (
                      <span key={s} className="rounded bg-zinc-100 px-1.5 py-0.5 text-[10px] text-zinc-700 dark:bg-zinc-800 dark:text-zinc-300">
                        {s}
                      </span>
                    ))}
                  </div>
                )}

                <div className="flex flex-wrap items-center justify-between gap-2 border-t border-zinc-100 pt-3 dark:border-zinc-800">
                  <div className="flex items-center gap-2">
                    <Button size="sm" variant="outline" onClick={() => runMatchForJob(job)}>
                      <Sparkles className="h-3.5 w-3.5 text-indigo-600" /> Match Score
                    </Button>
                    {job.jobUrl && (
                      <a
                        href={job.jobUrl}
                        target="_blank"
                        rel="noreferrer"
                        className="inline-flex items-center gap-1 text-zinc-500 hover:text-zinc-900 dark:hover:text-zinc-100"
                      >
                        Listing <ExternalLink className="h-3 w-3" />
                      </a>
                    )}
                  </div>

                  {job.appliedApplicationId ? (
                    <Badge variant="success">
                      <CheckCircle2 className="h-3 w-3" /> Tracked in Pipeline
                    </Badge>
                  ) : (
                    <Button size="sm" onClick={() => applyToJob(job)}>
                      Mark as Applied
                    </Button>
                  )}
                </div>
              </CardContent>
            </Card>
          ))}
        </div>
      )}

      {/* Browser extension / URL capture dialog */}
      <Dialog open={addOpen} onOpenChange={setAddOpen}>
        <DialogContent>
          <DialogHeader>
            <DialogTitle>Capture Job Listing</DialogTitle>
            <DialogDescription>
              Save a job manually or from a posting URL. Also exposed via <code className="font-mono">/api/v1/jobs/capture</code> for browser extensions.
            </DialogDescription>
          </DialogHeader>
          <form onSubmit={handleAddJob} className="space-y-3">
            <div className="grid grid-cols-2 gap-3">
              <div>
                <label className="mb-1 block text-xs font-medium">Company *</label>
                <Input value={companyName} onChange={(e) => setCompanyName(e.target.value)} required />
              </div>
              <div>
                <label className="mb-1 block text-xs font-medium">Job Title *</label>
                <Input value={title} onChange={(e) => setTitle(e.target.value)} required />
              </div>
            </div>
            <div>
              <label className="mb-1 block text-xs font-medium">Job Posting URL</label>
              <Input value={jobUrl} onChange={(e) => setJobUrl(e.target.value)} placeholder="https://..." />
            </div>
            <div className="grid grid-cols-3 gap-2">
              <Input value={jobLocation} onChange={(e) => setJobLocation(e.target.value)} placeholder="Location" />
              <Input value={salaryRange} onChange={(e) => setSalaryRange(e.target.value)} placeholder="Salary range" />
              <SelectInput value={jobWorkMode} onChange={(e) => setJobWorkMode(e.target.value)}>
                <option value="REMOTE">Remote</option>
                <option value="HYBRID">Hybrid</option>
                <option value="ONSITE">Onsite</option>
              </SelectInput>
            </div>
            <div>
              <label className="mb-1 block text-xs font-medium">Source</label>
              <SelectInput value={source} onChange={(e) => setSource(e.target.value)}>
                <option value="URL_CAPTURE">URL Capture</option>
                <option value="LinkedIn">LinkedIn</option>
                <option value="Naukri">Naukri</option>
                <option value="Indeed">Indeed</option>
                <option value="Company Career Page">Company Career Page</option>
              </SelectInput>
            </div>
            <Textarea
              value={description}
              onChange={(e) => setDescription(e.target.value)}
              rows={4}
              placeholder="Paste job description for skill extraction & AI matching..."
            />
            <div className="flex justify-end gap-2">
              <Button type="button" variant="outline" onClick={() => setAddOpen(false)}>
                Cancel
              </Button>
              <Button type="submit">Save Job</Button>
            </div>
          </form>
        </DialogContent>
      </Dialog>

      {/* Match Result Modal */}
      <Dialog open={matchOpen} onOpenChange={setMatchOpen}>
        <DialogContent>
          <DialogHeader>
            <DialogTitle>AI Job Match — {matchResult?.companyName}</DialogTitle>
            <DialogDescription>{matchResult?.jobTitle}</DialogDescription>
          </DialogHeader>
          {matchResult && (
            <div className="space-y-3 text-xs">
              <div className="flex items-baseline gap-2">
                <span className="text-3xl font-bold text-indigo-600">{matchResult.matchScore}%</span>
                <span className="text-zinc-500">Explainable alignment ({matchResult.providerUsed})</span>
              </div>
              <p className="text-zinc-600 dark:text-zinc-400">{matchResult.explanation}</p>
              <div>
                <p className="mb-1 font-semibold text-emerald-700 dark:text-emerald-400">Matched Skills</p>
                <div className="flex flex-wrap gap-1">
                  {matchResult.matchedSkills.map((s) => (
                    <Badge key={s} variant="success">{s}</Badge>
                  ))}
                </div>
              </div>
              <div>
                <p className="mb-1 font-semibold text-amber-700 dark:text-amber-400">Missing Skills</p>
                <div className="flex flex-wrap gap-1">
                  {matchResult.missingSkills.map((s) => (
                    <Badge key={s} variant="warning">{s}</Badge>
                  ))}
                </div>
              </div>
              <div>
                <p className="mb-1 font-semibold">Recommended Improvements</p>
                <ul className="list-disc space-y-1 pl-4 text-zinc-600 dark:text-zinc-400">
                  {matchResult.recommendations.map((r, i) => (
                    <li key={i}>{r}</li>
                  ))}
                </ul>
              </div>
            </div>
          )}
        </DialogContent>
      </Dialog>

      {/* Pure-ML Job Trust Guard Scanner Modal */}
      <Dialog open={guardOpen} onOpenChange={setGuardOpen}>
        <DialogContent className="sm:max-w-lg">
          <DialogHeader>
            <DialogTitle className="flex items-center gap-2">
              <ShieldCheck className="h-4 w-4 text-emerald-600" />
              Job Trust Guard (Pure ML)
            </DialogTitle>
            <DialogDescription>
              Paste any job post from LinkedIn, Naukri, WhatsApp, or email to run our TF-IDF + Logistic Regression classifier trained on 17,880 labeled jobs.
            </DialogDescription>
          </DialogHeader>
          <form
            onSubmit={(e) => {
              e.preventDefault();
              scanJobSecurity(guardTitle, guardCompany, guardDescription);
            }}
            className="space-y-3"
          >
            <div className="grid grid-cols-1 gap-3 sm:grid-cols-2">
              <div>
                <label className="mb-1 block text-xs font-medium">Job Title *</label>
                <Input
                  value={guardTitle}
                  onChange={(e) => setGuardTitle(e.target.value)}
                  placeholder="e.g. Backend Software Engineer"
                  required
                />
              </div>
              <div>
                <label className="mb-1 block text-xs font-medium">Company</label>
                <Input
                  value={guardCompany}
                  onChange={(e) => setGuardCompany(e.target.value)}
                  placeholder="e.g. Amazon"
                />
              </div>
            </div>
            <div>
              <label className="mb-1 block text-xs font-medium">Job Description / Message</label>
              <Textarea
                value={guardDescription}
                onChange={(e) => setGuardDescription(e.target.value)}
                rows={4}
                placeholder="Paste the full job text here..."
              />
            </div>
            <div className="flex justify-end">
              <Button type="submit" size="sm" disabled={guardScanning}>
                <ShieldCheck className="h-3.5 w-3.5" />
                {guardScanning ? 'Scanning...' : 'Scan with ML Model'}
              </Button>
            </div>
          </form>

          {guardResult && (
            <div className="space-y-2.5 rounded-lg border border-zinc-200 bg-zinc-50 p-3 text-xs dark:border-zinc-800 dark:bg-zinc-900/60">
              <div className="flex items-center justify-between gap-2">
                <div className="flex items-baseline gap-2">
                  <span className="text-2xl font-bold">{guardResult.trustScore}/100</span>
                  <span className="text-zinc-500">Fraud probability: {guardResult.fraudProbabilityPercent}%</span>
                </div>
                <Badge
                  variant={
                    guardResult.riskLevel === 'HIGH'
                      ? 'danger'
                      : guardResult.riskLevel === 'MEDIUM'
                        ? 'warning'
                        : 'success'
                  }
                >
                  {guardResult.riskLevel === 'HIGH'
                    ? 'High Risk'
                    : guardResult.riskLevel === 'MEDIUM'
                      ? 'Caution'
                      : 'Safe / Low Risk'}
                </Badge>
              </div>
              <p className="text-zinc-700 dark:text-zinc-300">{guardResult.summary}</p>
              {guardResult.riskyTerms.length > 0 && (
                <div>
                  <span className="font-semibold text-rose-600 dark:text-rose-400">ML Risk Clues: </span>
                  <span className="text-zinc-600 dark:text-zinc-400">{guardResult.riskyTerms.join(', ')}</span>
                </div>
              )}
              {guardResult.safeTerms.length > 0 && (
                <div>
                  <span className="font-semibold text-emerald-700 dark:text-emerald-400">ML Safe Clues: </span>
                  <span className="text-zinc-600 dark:text-zinc-400">{guardResult.safeTerms.join(', ')}</span>
                </div>
              )}
              <div className="text-[11px] text-zinc-400">
                Model: {guardResult.modelType} · Dataset: {guardResult.datasetRows.toLocaleString()} jobs · Test ROC-AUC: {guardResult.modelRocAuc}
              </div>
            </div>
          )}
        </DialogContent>
      </Dialog>
    </div>
  );
}
