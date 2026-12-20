import React, { useState } from 'react';
import { Link, useNavigate, useParams } from 'react-router-dom';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { toast } from 'sonner';
import {
  ArrowLeft,
  ExternalLink,
  Plus,
  Trash2,
  Sparkles,
  Clock,
  MessageSquare,
  Pencil,
} from 'lucide-react';
import { api, getErrorMessage } from '@/lib/api';
import { APPLICATION_STATUSES, STATUS_COLORS, STATUS_LABELS, cn, formatDate, formatEnumLabel } from '@/lib/utils';
import { Button } from '@/components/ui/button';
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from '@/components/ui/card';
import { Input, SelectInput, Textarea } from '@/components/ui/input';
import { Badge } from '@/components/ui/badge';
import { Skeleton } from '@/components/ui/feedback';
import { ApplicationFormModal } from '@/components/applications/ApplicationFormModal';
import type { ApplicationDetail, JobMatch, Resume } from '@/types';

export function ApplicationDetailPage() {
  const { id } = useParams();
  const navigate = useNavigate();
  const queryClient = useQueryClient();

  const [editOpen, setEditOpen] = useState(false);
  const [noteText, setNoteText] = useState('');
  const [eventTitle, setEventTitle] = useState('');
  const [eventType, setEventType] = useState('RECRUITER_COMMUNICATION');
  const [eventDesc, setEventDesc] = useState('');
  const [selectedResumeId, setSelectedResumeId] = useState('');
  const [matchResult, setMatchResult] = useState<JobMatch | null>(null);
  const [matching, setMatching] = useState(false);

  const { data, isLoading } = useQuery({
    queryKey: ['application', id],
    queryFn: async () => (await api.get<ApplicationDetail>(`/applications/${id}`)).data,
  });

  const { data: resumes = [] } = useQuery({
    queryKey: ['resumes'],
    queryFn: async () => (await api.get<Resume[]>('/resumes')).data,
  });

  if (isLoading || !data) {
    return <Skeleton className="h-96" />;
  }

  const { application: app, timeline, notes } = data;

  const updateStatus = async (nextStatus: string) => {
    try {
      await api.patch(`/applications/${app.id}/status`, { status: nextStatus });
      toast.success(`Status updated to ${STATUS_LABELS[nextStatus]}`);
      queryClient.invalidateQueries({ queryKey: ['application', id] });
      queryClient.invalidateQueries({ queryKey: ['applications'] });
      queryClient.invalidateQueries({ queryKey: ['dashboard'] });
    } catch (err) {
      toast.error(getErrorMessage(err));
    }
  };

  const addNote = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!noteText.trim()) return;
    try {
      await api.post(`/applications/${app.id}/notes`, { content: noteText });
      setNoteText('');
      toast.success('Note saved');
      queryClient.invalidateQueries({ queryKey: ['application', id] });
    } catch (err) {
      toast.error(getErrorMessage(err));
    }
  };

  const deleteNote = async (noteId: number) => {
    await api.delete(`/applications/${app.id}/notes/${noteId}`);
    queryClient.invalidateQueries({ queryKey: ['application', id] });
  };

  const addTimelineEvent = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!eventTitle.trim()) return;
    try {
      await api.post(`/applications/${app.id}/events`, {
        eventType,
        title: eventTitle,
        description: eventDesc,
      });
      setEventTitle('');
      setEventDesc('');
      toast.success('Timeline event added');
      queryClient.invalidateQueries({ queryKey: ['application', id] });
    } catch (err) {
      toast.error(getErrorMessage(err));
    }
  };

  const runJobMatch = async () => {
    const rid = selectedResumeId || (app.resumeId ? String(app.resumeId) : resumes[0]?.id ? String(resumes[0].id) : '');
    if (!rid) {
      toast.error('Upload a resume in Resume Lab first');
      return;
    }
    if (!app.jobDescription) {
      toast.error('Add a job description to this application first');
      return;
    }
    setMatching(true);
    try {
      const res = await api.post<JobMatch>('/jobs/match', {
        resumeId: Number(rid),
        applicationId: app.id,
        jobTitle: app.jobTitle,
        companyName: app.companyName,
        jobDescription: app.jobDescription,
      });
      setMatchResult(res.data);
      toast.success('Job match analysis complete');
    } catch (err) {
      toast.error(getErrorMessage(err));
    } finally {
      setMatching(false);
    }
  };

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div className="flex items-center gap-3">
          <Link to="/applications">
            <Button variant="outline" size="icon">
              <ArrowLeft className="h-4 w-4" />
            </Button>
          </Link>
          <div>
            <div className="flex flex-wrap items-center gap-2">
              <h1 className="text-xl font-semibold tracking-tight">{app.companyName}</h1>
              <span className={cn('rounded-md border px-2 py-0.5 text-xs font-medium', STATUS_COLORS[app.status])}>
                {STATUS_LABELS[app.status]}
              </span>
            </div>
            <p className="text-sm text-zinc-500 dark:text-zinc-400">{app.jobTitle}</p>
          </div>
        </div>

        <div className="flex flex-wrap items-center gap-2">
          <SelectInput value={app.status} onChange={(e) => updateStatus(e.target.value)} className="w-44">
            {APPLICATION_STATUSES.map((s) => (
              <option key={s} value={s}>
                {STATUS_LABELS[s]}
              </option>
            ))}
          </SelectInput>
          <Button variant="outline" size="sm" onClick={() => setEditOpen(true)}>
            <Pencil className="h-3.5 w-3.5" /> Edit
          </Button>
          <Button
            variant="destructive"
            size="sm"
            onClick={async () => {
              if (!window.confirm('Delete this application?')) return;
              await api.delete(`/applications/${app.id}`);
              navigate('/applications');
            }}
          >
            <Trash2 className="h-3.5 w-3.5" />
          </Button>
        </div>
      </div>

      <div className="grid grid-cols-1 gap-5 lg:grid-cols-3">
        {/* Left: Details + AI Match + Notes */}
        <div className="space-y-5 lg:col-span-2">
          <Card>
            <CardHeader>
              <CardTitle>Application Details</CardTitle>
            </CardHeader>
            <CardContent className="grid grid-cols-2 gap-4 text-xs sm:grid-cols-3">
              <div>
                <span className="text-zinc-400">Source</span>
                <p className="mt-0.5 font-medium">{app.jobSource}</p>
              </div>
              <div>
                <span className="text-zinc-400">Location & Mode</span>
                <p className="mt-0.5 font-medium">
                  {app.location || '—'} ({formatEnumLabel(app.workMode)})
                </p>
              </div>
              <div>
                <span className="text-zinc-400">Salary Range</span>
                <p className="mt-0.5 font-mono font-medium">{app.salaryRange || '—'}</p>
              </div>
              <div>
                <span className="text-zinc-400">Date Applied</span>
                <p className="mt-0.5 font-medium">{formatDate(app.dateApplied)}</p>
              </div>
              <div>
                <span className="text-zinc-400">Next Follow-up</span>
                <p className="mt-0.5 font-medium">{formatDate(app.nextFollowupDate)}</p>
              </div>
              <div>
                <span className="text-zinc-400">Recruiter</span>
                <p className="mt-0.5 font-medium">{app.recruiterName || app.recruiterEmail || '—'}</p>
              </div>
              {app.jobPostingUrl && (
                <div className="col-span-full">
                  <a
                    href={app.jobPostingUrl}
                    target="_blank"
                    rel="noreferrer"
                    className="inline-flex items-center gap-1 font-medium text-indigo-600 hover:underline dark:text-indigo-400"
                  >
                    Open Original Posting <ExternalLink className="h-3 w-3" />
                  </a>
                </div>
              )}
              {app.jobDescription && (
                <div className="col-span-full border-t border-zinc-100 pt-3 dark:border-zinc-800">
                  <span className="text-zinc-400">Job Description</span>
                  <p className="mt-1 whitespace-pre-wrap leading-relaxed text-zinc-700 dark:text-zinc-300">
                    {app.jobDescription}
                  </p>
                </div>
              )}
            </CardContent>
          </Card>

          {/* AI Job Match Intelligence */}
          <Card>
            <CardHeader className="flex flex-row flex-wrap items-center justify-between gap-2">
              <div>
                <CardTitle className="flex items-center gap-1.5">
                  <Sparkles className="h-4 w-4 text-indigo-600" />
                  AI Job Match Intelligence
                </CardTitle>
                <CardDescription>Explainable skill & experience alignment against your resume</CardDescription>
              </div>
              <div className="flex items-center gap-2">
                <SelectInput
                  value={selectedResumeId || (app.resumeId ? String(app.resumeId) : '')}
                  onChange={(e) => setSelectedResumeId(e.target.value)}
                  className="h-8 w-48 text-xs"
                >
                  <option value="">Select resume...</option>
                  {resumes.map((r) => (
                    <option key={r.id} value={r.id}>
                      {r.versionName}
                    </option>
                  ))}
                </SelectInput>
                <Button size="sm" onClick={runJobMatch} disabled={matching}>
                  {matching ? 'Analyzing...' : 'Analyze Match'}
                </Button>
              </div>
            </CardHeader>
            {matchResult && (
              <CardContent className="space-y-3 border-t border-zinc-100 pt-4 text-xs dark:border-zinc-800">
                <div className="flex items-center justify-between">
                  <div>
                    <span className="text-2xl font-bold tabular-nums text-indigo-600 dark:text-indigo-400">
                      {matchResult.matchScore}%
                    </span>
                    <span className="ml-2 text-zinc-500">Alignment Score ({matchResult.providerUsed})</span>
                  </div>
                </div>
                <p className="text-zinc-600 dark:text-zinc-400">{matchResult.explanation}</p>
                <div className="grid grid-cols-1 gap-3 sm:grid-cols-2">
                  <div>
                    <p className="mb-1.5 font-semibold text-emerald-700 dark:text-emerald-400">Matched Skills</p>
                    <div className="flex flex-wrap gap-1">
                      {matchResult.matchedSkills.map((s) => (
                        <Badge key={s} variant="success">
                          {s}
                        </Badge>
                      ))}
                    </div>
                  </div>
                  <div>
                    <p className="mb-1.5 font-semibold text-amber-700 dark:text-amber-400">Missing / Gaps</p>
                    <div className="flex flex-wrap gap-1">
                      {matchResult.missingSkills.length > 0 ? (
                        matchResult.missingSkills.map((s) => (
                          <Badge key={s} variant="warning">
                            {s}
                          </Badge>
                        ))
                      ) : (
                        <span className="text-zinc-400">No major keyword gaps detected</span>
                      )}
                    </div>
                  </div>
                </div>
                <div>
                  <p className="mb-1 font-semibold">Interview Preparation Topics</p>
                  <ul className="list-disc space-y-0.5 pl-4 text-zinc-600 dark:text-zinc-400">
                    {matchResult.interviewTopics.map((t, i) => (
                      <li key={i}>{t}</li>
                    ))}
                  </ul>
                </div>
              </CardContent>
            )}
          </Card>

          {/* Notes */}
          <Card>
            <CardHeader>
              <CardTitle className="flex items-center gap-1.5">
                <MessageSquare className="h-4 w-4" /> Notes
              </CardTitle>
            </CardHeader>
            <CardContent className="space-y-4">
              <form onSubmit={addNote} className="flex gap-2">
                <Input
                  value={noteText}
                  onChange={(e) => setNoteText(e.target.value)}
                  placeholder="Add interview prep, compensation notes, or recruiter context..."
                />
                <Button type="submit" size="sm">
                  Add Note
                </Button>
              </form>
              <div className="space-y-2.5">
                {notes.length === 0 ? (
                  <p className="text-xs text-zinc-400">No notes yet.</p>
                ) : (
                  notes.map((n) => (
                    <div
                      key={n.id}
                      className="flex items-start justify-between gap-3 rounded-lg border border-zinc-100 bg-zinc-50/70 p-3 text-xs dark:border-zinc-800 dark:bg-zinc-900/40"
                    >
                      <div>
                        <p className="whitespace-pre-wrap text-zinc-800 dark:text-zinc-200">{n.content}</p>
                        <span className="mt-1 block text-[10px] text-zinc-400">{formatDate(n.createdAt)}</span>
                      </div>
                      <button onClick={() => deleteNote(n.id)} className="text-zinc-400 hover:text-rose-500">
                        <Trash2 className="h-3.5 w-3.5" />
                      </button>
                    </div>
                  ))
                )}
              </div>
            </CardContent>
          </Card>
        </div>

        {/* Right: Application Timeline */}
        <Card className="h-fit">
          <CardHeader>
            <CardTitle className="flex items-center gap-1.5">
              <Clock className="h-4 w-4" /> Application Timeline
            </CardTitle>
            <CardDescription>Auto-tracked status transitions and manual milestones</CardDescription>
          </CardHeader>
          <CardContent className="space-y-5">
            <form onSubmit={addTimelineEvent} className="space-y-2 rounded-lg border border-zinc-200/80 p-3 dark:border-zinc-800">
              <SelectInput value={eventType} onChange={(e) => setEventType(e.target.value)} className="h-8 text-xs">
                <option value="RECRUITER_COMMUNICATION">Recruiter Communication</option>
                <option value="CONFIRMATION_EMAIL">Confirmation Email Received</option>
                <option value="ASSESSMENT_INVITATION">Assessment Invitation</option>
                <option value="ASSESSMENT_COMPLETED">Assessment Completed</option>
                <option value="INTERVIEW_SCHEDULED">Interview Scheduled</option>
                <option value="INTERVIEW_COMPLETED">Interview Completed</option>
                <option value="OFFER_RECEIVED">Offer Received</option>
                <option value="REJECTION">Rejection</option>
              </SelectInput>
              <Input
                value={eventTitle}
                onChange={(e) => setEventTitle(e.target.value)}
                placeholder="Event title..."
                className="h-8 text-xs"
              />
              <Textarea
                value={eventDesc}
                onChange={(e) => setEventDesc(e.target.value)}
                placeholder="Details (optional)..."
                rows={2}
                className="min-h-[56px] text-xs"
              />
              <Button type="submit" size="sm" className="w-full">
                <Plus className="h-3.5 w-3.5" /> Log Timeline Event
              </Button>
            </form>

            <div className="relative space-y-4 pl-5 before:absolute before:bottom-2 before:left-[7px] before:top-2 before:w-px before:bg-zinc-200 dark:before:bg-zinc-800">
              {timeline.map((ev) => (
                <div key={ev.id} className="relative">
                  <span
                    className={cn(
                      'absolute -left-5 top-1 h-3.5 w-3.5 rounded-full border-2 border-white dark:border-[#111114]',
                      ev.autoGenerated ? 'bg-indigo-600' : 'bg-emerald-500'
                    )}
                  />
                  <div className="text-xs">
                    <div className="flex items-center justify-between gap-2">
                      <span className="font-semibold text-zinc-900 dark:text-zinc-100">{ev.title}</span>
                      <span className="font-mono text-[10px] text-zinc-400">{formatDate(ev.eventTimestamp)}</span>
                    </div>
                    {ev.description && <p className="mt-0.5 text-zinc-500 dark:text-zinc-400">{ev.description}</p>}
                  </div>
                </div>
              ))}
            </div>
          </CardContent>
        </Card>
      </div>

      <ApplicationFormModal open={editOpen} onOpenChange={setEditOpen} editing={app} resumes={resumes} />
    </div>
  );
}
