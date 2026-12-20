import React, { useState } from 'react';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { toast } from 'sonner';
import {
  FileText,
  Upload,
  Sparkles,
  Download,
  Trash2,
  Star,
  CheckCircle2,
} from 'lucide-react';
import { api, getErrorMessage } from '@/lib/api';
import { formatDate } from '@/lib/utils';
import { Button } from '@/components/ui/button';
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from '@/components/ui/card';
import { Input, SelectInput, Textarea } from '@/components/ui/input';
import { Badge } from '@/components/ui/badge';
import { EmptyState, Skeleton } from '@/components/ui/feedback';
import type { JobMatch, Resume, ResumeAnalysis } from '@/types';

export function ResumeLabPage() {
  const queryClient = useQueryClient();
  const [versionName, setVersionName] = useState('');
  const [category, setCategory] = useState('Backend Engineering');
  const [isPrimary, setIsPrimary] = useState(true);
  const [uploading, setUploading] = useState(false);

  const [analysis, setAnalysis] = useState<ResumeAnalysis | null>(null);
  const [analyzingId, setAnalyzingId] = useState<number | null>(null);

  // Job comparison form
  const [selectedResumeId, setSelectedResumeId] = useState('');
  const [compCompany, setCompCompany] = useState('');
  const [compTitle, setCompTitle] = useState('');
  const [compJd, setCompJd] = useState('');
  const [comparing, setComparing] = useState(false);

  const { data: resumes = [], isLoading } = useQuery({
    queryKey: ['resumes'],
    queryFn: async () => (await api.get<Resume[]>('/resumes')).data,
  });

  const { data: savedMatches = [] } = useQuery({
    queryKey: ['job-matches'],
    queryFn: async () => (await api.get<JobMatch[]>('/jobs/matches')).data,
  });

  const handleUpload = async (e: React.ChangeEvent<HTMLInputElement>) => {
    const file = e.target.files?.[0];
    if (!file) return;
    setUploading(true);
    try {
      const formData = new FormData();
      formData.append('file', file);
      formData.append('versionName', versionName.trim() || file.name.replace(/\.pdf$/i, ''));
      formData.append('category', category);
      formData.append('primaryResume', String(isPrimary));

      await api.post('/resumes', formData, { headers: { 'Content-Type': 'multipart/form-data' } });
      toast.success('Resume uploaded & text extracted');
      setVersionName('');
      queryClient.invalidateQueries({ queryKey: ['resumes'] });
    } catch (err) {
      toast.error(getErrorMessage(err));
    } finally {
      setUploading(false);
      e.target.value = '';
    }
  };

  const runAnalysis = async (id: number) => {
    setAnalyzingId(id);
    try {
      const res = await api.post<ResumeAnalysis>(`/resumes/${id}/analyze`);
      setAnalysis(res.data);
      queryClient.invalidateQueries({ queryKey: ['resumes'] });
      toast.success('Resume analyzed');
    } catch (err) {
      toast.error(getErrorMessage(err));
    } finally {
      setAnalyzingId(null);
    }
  };

  const downloadPdf = async (resume: Resume) => {
    try {
      const res = await api.get(`/resumes/${resume.id}/download`, { responseType: 'blob' });
      const url = window.URL.createObjectURL(new Blob([res.data], { type: 'application/pdf' }));
      const a = document.createElement('a');
      a.href = url;
      a.download = resume.originalFilename;
      a.click();
      window.URL.revokeObjectURL(url);
    } catch (err) {
      toast.error(getErrorMessage(err));
    }
  };

  const handleCompareJd = async (e: React.FormEvent) => {
    e.preventDefault();
    const rid = selectedResumeId || (resumes[0]?.id ? String(resumes[0].id) : '');
    if (!rid) {
      toast.error('Upload a resume first');
      return;
    }
    setComparing(true);
    try {
      await api.post<JobMatch>('/jobs/match', {
        resumeId: Number(rid),
        companyName: compCompany,
        jobTitle: compTitle,
        jobDescription: compJd,
      });
      toast.success('Job-specific comparison saved');
      setCompJd('');
      queryClient.invalidateQueries({ queryKey: ['job-matches'] });
    } catch (err) {
      toast.error(getErrorMessage(err));
    } finally {
      setComparing(false);
    }
  };

  return (
    <div className="space-y-6">
      <div>
        <h1 className="text-xl font-semibold tracking-tight">Resume Lab</h1>
        <p className="text-xs text-zinc-500 dark:text-zinc-400">
          Manage PDF resume versions, extract skills automatically, and run explainable job-description comparisons.
        </p>
      </div>

      {/* Upload Box */}
      <Card>
        <CardHeader>
          <CardTitle>Upload Resume Version (PDF)</CardTitle>
          <CardDescription>Files are validated (PDF up to 10MB) and stored securely per user account.</CardDescription>
        </CardHeader>
        <CardContent className="grid grid-cols-1 gap-3 sm:grid-cols-4">
          <Input
            value={versionName}
            onChange={(e) => setVersionName(e.target.value)}
            placeholder="Version name (e.g. Backend v5)"
          />
          <SelectInput value={category} onChange={(e) => setCategory(e.target.value)}>
            <option value="Backend Engineering">Backend Engineering</option>
            <option value="Full-Stack">Full-Stack</option>
            <option value="Frontend">Frontend</option>
            <option value="Data & AI">Data & AI</option>
            <option value="Product / Leadership">Product / Leadership</option>
            <option value="General">General</option>
          </SelectInput>
          <label className="flex items-center gap-2 text-xs text-zinc-700 dark:text-zinc-300">
            <input type="checkbox" checked={isPrimary} onChange={(e) => setIsPrimary(e.target.checked)} className="rounded" />
            Set as primary resume
          </label>
          <label className="inline-flex h-9 cursor-pointer items-center justify-center gap-2 rounded-lg bg-indigo-600 px-4 text-xs font-medium text-white hover:bg-indigo-700">
            <Upload className="h-3.5 w-3.5" />
            {uploading ? 'Uploading...' : 'Choose PDF & Upload'}
            <input type="file" accept=".pdf,application/pdf" className="hidden" onChange={handleUpload} disabled={uploading} />
          </label>
        </CardContent>
      </Card>

      <div className="grid grid-cols-1 gap-5 lg:grid-cols-3">
        {/* Resumes List */}
        <div className="space-y-4 lg:col-span-2">
          {isLoading ? (
            <Skeleton className="h-64" />
          ) : resumes.length === 0 ? (
            <EmptyState
              icon={FileText}
              title="No resumes uploaded yet"
              description="Upload a PDF resume above to extract skills and compare against target job descriptions."
            />
          ) : (
            resumes.map((r) => (
              <Card key={r.id}>
                <CardContent className="space-y-3 p-4 text-xs">
                  <div className="flex flex-wrap items-start justify-between gap-2">
                    <div>
                      <div className="flex items-center gap-2">
                        <h3 className="text-sm font-semibold">{r.versionName}</h3>
                        {r.primaryResume && (
                          <Badge variant="default">
                            <Star className="h-3 w-3" /> Primary
                          </Badge>
                        )}
                        <Badge variant="outline">{r.category}</Badge>
                      </div>
                      <p className="mt-0.5 text-[11px] text-zinc-500">
                        {r.originalFilename} · {Math.round(r.fileSizeBytes / 1024)} KB · Updated {formatDate(r.updatedAt)}
                      </p>
                    </div>
                    <div className="flex items-center gap-1.5">
                      <Button size="sm" variant="outline" onClick={() => runAnalysis(r.id)} disabled={analyzingId === r.id}>
                        <Sparkles className="h-3.5 w-3.5 text-indigo-600" />
                        {analyzingId === r.id ? 'Analyzing...' : 'Skill Audit'}
                      </Button>
                      <Button size="icon" variant="ghost" onClick={() => downloadPdf(r)} title="Download PDF">
                        <Download className="h-3.5 w-3.5" />
                      </Button>
                      <Button
                        size="icon"
                        variant="ghost"
                        onClick={async () => {
                          if (!window.confirm('Delete this resume version?')) return;
                          await api.delete(`/resumes/${r.id}`);
                          queryClient.invalidateQueries({ queryKey: ['resumes'] });
                        }}
                      >
                        <Trash2 className="h-3.5 w-3.5 text-rose-500" />
                      </Button>
                    </div>
                  </div>

                  {r.aiSummary && <p className="text-zinc-600 dark:text-zinc-400">{r.aiSummary}</p>}

                  {r.extractedSkills.length > 0 && (
                    <div className="flex flex-wrap gap-1">
                      {r.extractedSkills.map((s) => (
                        <Badge key={s} variant="secondary">
                          {s}
                        </Badge>
                      ))}
                    </div>
                  )}

                  {r.extractedTextPreview && (
                    <p className="rounded-lg bg-zinc-50 p-2.5 font-mono text-[11px] text-zinc-500 dark:bg-zinc-900/50">
                      {r.extractedTextPreview}
                    </p>
                  )}
                </CardContent>
              </Card>
            ))
          )}

          {analysis && (
            <Card className="border-indigo-200 dark:border-indigo-900">
              <CardHeader>
                <CardTitle>Skill Audit — {analysis.versionName}</CardTitle>
                <CardDescription>
                  {analysis.wordCount} words · {analysis.quantifiedBulletCount} quantified metrics · {analysis.providerUsed}
                </CardDescription>
              </CardHeader>
              <CardContent className="grid grid-cols-1 gap-4 text-xs sm:grid-cols-2">
                <div>
                  <p className="mb-1.5 font-semibold text-emerald-700 dark:text-emerald-400">Strengths</p>
                  <ul className="space-y-1 text-zinc-600 dark:text-zinc-300">
                    {analysis.strengths.map((s, i) => (
                      <li key={i} className="flex items-start gap-1.5">
                        <CheckCircle2 className="mt-0.5 h-3.5 w-3.5 shrink-0 text-emerald-600" />
                        <span>{s}</span>
                      </li>
                    ))}
                  </ul>
                </div>
                <div>
                  <p className="mb-1.5 font-semibold text-amber-700 dark:text-amber-400">Improvement Suggestions</p>
                  <ul className="list-disc space-y-1 pl-4 text-zinc-600 dark:text-zinc-300">
                    {analysis.improvementSuggestions.map((s, i) => (
                      <li key={i}>{s}</li>
                    ))}
                  </ul>
                </div>
              </CardContent>
            </Card>
          )}
        </div>

        {/* Right: Job-Specific Comparison + Saved Analyses */}
        <div className="space-y-5">
          <Card>
            <CardHeader>
              <CardTitle>Job-Specific Comparison</CardTitle>
              <CardDescription>Compare any resume against a target JD and save the match report.</CardDescription>
            </CardHeader>
            <CardContent>
              <form onSubmit={handleCompareJd} className="space-y-3">
                <SelectInput
                  value={selectedResumeId || (resumes[0]?.id ? String(resumes[0].id) : '')}
                  onChange={(e) => setSelectedResumeId(e.target.value)}
                >
                  <option value="">Select resume...</option>
                  {resumes.map((r) => (
                    <option key={r.id} value={r.id}>
                      {r.versionName}
                    </option>
                  ))}
                </SelectInput>
                <Input value={compCompany} onChange={(e) => setCompCompany(e.target.value)} placeholder="Company (optional)" />
                <Input value={compTitle} onChange={(e) => setCompTitle(e.target.value)} placeholder="Target Job Title *" required />
                <Textarea
                  value={compJd}
                  onChange={(e) => setCompJd(e.target.value)}
                  rows={4}
                  placeholder="Paste job description..."
                  required
                />
                <Button type="submit" className="w-full" disabled={comparing}>
                  <Sparkles className="h-3.5 w-3.5" />
                  {comparing ? 'Comparing...' : 'Analyze & Save Match'}
                </Button>
              </form>
            </CardContent>
          </Card>

          <Card>
            <CardHeader>
              <CardTitle>Saved Match Reports</CardTitle>
            </CardHeader>
            <CardContent className="space-y-3 text-xs">
              {savedMatches.length === 0 ? (
                <p className="text-zinc-400">No saved match reports yet.</p>
              ) : (
                savedMatches.slice(0, 6).map((m) => (
                  <div key={m.id} className="rounded-lg border border-zinc-100 p-3 dark:border-zinc-800">
                    <div className="flex items-center justify-between">
                      <span className="font-semibold">{m.companyName ? `${m.companyName} — ` : ''}{m.jobTitle}</span>
                      <Badge variant={m.matchScore >= 75 ? 'success' : 'warning'}>{m.matchScore}%</Badge>
                    </div>
                    <p className="mt-1 line-clamp-2 text-[11px] text-zinc-500">{m.explanation}</p>
                  </div>
                ))
              )}
            </CardContent>
          </Card>
        </div>
      </div>
    </div>
  );
}
