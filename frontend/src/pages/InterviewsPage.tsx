import React, { useEffect, useRef, useState } from 'react';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { toast } from 'sonner';
import {
  CalendarClock,
  Plus,
  Video,
  Pencil,
  Trash2,
  List,
  Calendar as CalendarIcon,
  Brain,
  AlertTriangle,
  Sparkles,
  Star,
  BookOpenCheck,
  Mic,
  Square,
  Upload,
} from 'lucide-react';
import { api, getErrorMessage } from '@/lib/api';
import { cn, formatDate, formatEnumLabel } from '@/lib/utils';
import { Button } from '@/components/ui/button';
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from '@/components/ui/card';
import { Input, SelectInput, Textarea } from '@/components/ui/input';
import { Badge } from '@/components/ui/badge';
import { Dialog, DialogContent, DialogDescription, DialogHeader, DialogTitle } from '@/components/ui/dialog';
import { EmptyState, Skeleton } from '@/components/ui/feedback';
import type { Application, Interview, InterviewMemoryBank, PageResponse } from '@/types';

interface SpeechRecognitionResultItem {
  transcript: string;
}

interface SpeechRecognitionResultEntry {
  isFinal: boolean;
  0: SpeechRecognitionResultItem;
}

interface SpeechRecognitionEventLike {
  resultIndex: number;
  results: ArrayLike<SpeechRecognitionResultEntry>;
}

interface SpeechRecognitionLike {
  continuous: boolean;
  interimResults: boolean;
  lang: string;
  onresult: ((event: SpeechRecognitionEventLike) => void) | null;
  onerror: ((event: { error?: string }) => void) | null;
  onend: (() => void) | null;
  start: () => void;
  stop: () => void;
}

type SpeechRecognitionConstructor = new () => SpeechRecognitionLike;

interface ExtractDebriefResponse {
  questionsAsked: string;
  weakTopics: string[];
  selfRating: number;
  reflectionSummary: string;
  providerUsed: string;
}

export function InterviewsPage() {
  const queryClient = useQueryClient();
  const [view, setView] = useState<'list' | 'schedule' | 'memory'>('list');
  const [modalOpen, setModalOpen] = useState(false);
  const [editing, setEditing] = useState<Interview | null>(null);

  // Reflection / Memory Bank quick debrief modal
  const [debriefTarget, setDebriefTarget] = useState<Interview | null>(null);
  const [debriefQuestions, setDebriefQuestions] = useState('');
  const [debriefWeakTopics, setDebriefWeakTopics] = useState('');
  const [debriefRating, setDebriefRating] = useState('4');
  const [debriefSummary, setDebriefSummary] = useState('');
  const [debriefOutcome, setDebriefOutcome] = useState('COMPLETED');
  const [savingDebrief, setSavingDebrief] = useState(false);
  const [rawDebriefInput, setRawDebriefInput] = useState('');
  const [recording, setRecording] = useState(false);
  const [extractingDebrief, setExtractingDebrief] = useState(false);
  const [extractProvider, setExtractProvider] = useState<string | null>(null);
  const recognitionRef = useRef<SpeechRecognitionLike | null>(null);
  const baseSpeechTextRef = useRef('');
  const fileInputRef = useRef<HTMLInputElement | null>(null);

  const [applicationId, setApplicationId] = useState('');
  const [companyName, setCompanyName] = useState('');
  const [jobTitle, setJobTitle] = useState('');
  const [interviewType, setInterviewType] = useState('TECHNICAL');
  const [roundName, setRoundName] = useState('');
  const [interviewDate, setInterviewDate] = useState(new Date().toISOString().slice(0, 10));
  const [interviewTime, setInterviewTime] = useState('10:30');
  const [meetingLink, setMeetingLink] = useState('');
  const [recruiterName, setRecruiterName] = useState('');
  const [prepNotes, setPrepNotes] = useState('');
  const [interviewNotes, setInterviewNotes] = useState('');
  const [outcome, setOutcome] = useState('SCHEDULED');

  const { data: interviews = [], isLoading } = useQuery({
    queryKey: ['interviews'],
    queryFn: async () => (await api.get<Interview[]>('/interviews')).data,
  });

  const { data: memoryBank } = useQuery({
    queryKey: ['interview-memory-bank'],
    queryFn: async () => (await api.get<InterviewMemoryBank>('/interviews/memory-bank')).data,
  });

  const { data: appsData } = useQuery({
    queryKey: ['applications', 'lookup'],
    queryFn: async () => (await api.get<PageResponse<Application>>('/applications', { params: { size: 100 } })).data,
  });

  const refreshQueries = () => {
    queryClient.invalidateQueries({ queryKey: ['interviews'] });
    queryClient.invalidateQueries({ queryKey: ['interview-memory-bank'] });
    queryClient.invalidateQueries({ queryKey: ['calendar'] });
    queryClient.invalidateQueries({ queryKey: ['dashboard'] });
  };

  const openModal = (iv?: Interview) => {
    if (iv) {
      setEditing(iv);
      setApplicationId(iv.applicationId ? String(iv.applicationId) : '');
      setCompanyName(iv.companyName);
      setJobTitle(iv.jobTitle);
      setInterviewType(iv.interviewType);
      setRoundName(iv.roundName || '');
      setInterviewDate(iv.interviewDate);
      setInterviewTime(iv.interviewTime ? iv.interviewTime.slice(0, 5) : '10:30');
      setMeetingLink(iv.meetingLink || '');
      setRecruiterName(iv.recruiterName || '');
      setPrepNotes(iv.prepNotes || '');
      setInterviewNotes(iv.interviewNotes || '');
      setOutcome(iv.outcome);
    } else {
      setEditing(null);
      setApplicationId('');
      setCompanyName('');
      setJobTitle('');
      setInterviewType('TECHNICAL');
      setRoundName('');
      setInterviewDate(new Date().toISOString().slice(0, 10));
      setInterviewTime('10:30');
      setMeetingLink('');
      setRecruiterName('');
      setPrepNotes('');
      setInterviewNotes('');
      setOutcome('SCHEDULED');
    }
    setModalOpen(true);
  };

  const stopRecording = () => {
    if (recognitionRef.current) {
      try {
        recognitionRef.current.stop();
      } catch {
        // Ignore stop errors if recognition already ended.
      }
      recognitionRef.current = null;
    }
    setRecording(false);
  };

  useEffect(() => {
    return () => {
      if (recognitionRef.current) {
        try {
          recognitionRef.current.stop();
        } catch {
          // Ignore unmount cleanup errors.
        }
      }
    };
  }, []);

  const closeDebriefModal = () => {
    stopRecording();
    setDebriefTarget(null);
  };

  const openDebriefModal = (iv: Interview) => {
    stopRecording();
    setDebriefTarget(iv);
    setDebriefQuestions(iv.questionsAsked || '');
    setDebriefWeakTopics((iv.weakTopics || []).join(', '));
    setDebriefRating(iv.selfRating ? String(iv.selfRating) : '4');
    setDebriefSummary(iv.reflectionSummary || '');
    setDebriefOutcome(iv.outcome === 'SCHEDULED' ? 'COMPLETED' : iv.outcome);
    setRawDebriefInput('');
    setExtractProvider(null);
  };

  const toggleRecording = () => {
    if (recording) {
      stopRecording();
      toast.info('Voice capture stopped. Click "Auto-Extract with AI" to fill the fields.');
      return;
    }

    const win = window as Window & {
      SpeechRecognition?: SpeechRecognitionConstructor;
      webkitSpeechRecognition?: SpeechRecognitionConstructor;
    };
    const SpeechRec = win.SpeechRecognition || win.webkitSpeechRecognition;
    if (!SpeechRec) {
      toast.error('Voice capture needs Chrome or Edge. You can still type or paste a transcript below.');
      return;
    }

    const recognition = new SpeechRec();
    recognition.continuous = true;
    recognition.interimResults = true;
    recognition.lang = 'en-US';
    baseSpeechTextRef.current = rawDebriefInput.trim();

    recognition.onresult = (event) => {
      const finals: string[] = [];
      let interim = '';
      for (let i = 0; i < event.results.length; i++) {
        const res = event.results[i];
        const piece = res[0]?.transcript?.trim() ?? '';
        if (!piece) continue;
        if (res.isFinal) {
          finals.push(piece);
        } else {
          interim = `${interim} ${piece}`.trim();
        }
      }
      const spoken = [...finals, interim].filter(Boolean).join(' ').trim();
      const prefix = baseSpeechTextRef.current;
      setRawDebriefInput(prefix ? `${prefix} ${spoken}`.trim() : spoken);
    };

    recognition.onerror = (event) => {
      setRecording(false);
      recognitionRef.current = null;
      if (event.error === 'not-allowed') {
        toast.error('Microphone permission denied. Allow mic access or paste your notes below.');
      } else if (event.error !== 'aborted') {
        toast.error('Voice capture stopped unexpectedly. You can continue typing or paste notes.');
      }
    };

    recognition.onend = () => {
      setRecording(false);
      recognitionRef.current = null;
    };

    try {
      recognitionRef.current = recognition;
      recognition.start();
      setRecording(true);
      toast.info('Listening... Speak naturally for 20-30s about questions asked and tricky spots.');
    } catch {
      recognitionRef.current = null;
      setRecording(false);
      toast.error('Could not start microphone capture.');
    }
  };

  const handleTranscriptUpload = async (e: React.ChangeEvent<HTMLInputElement>) => {
    const file = e.target.files?.[0];
    e.target.value = '';
    if (!file) return;
    if (file.size > 200 * 1024) {
      toast.error('Transcript file must be under 200 KB.');
      return;
    }
    try {
      const text = await file.text();
      if (!text.trim()) {
        toast.error('The selected transcript file is empty.');
        return;
      }
      setRawDebriefInput(text.trim());
      toast.success(`Loaded ${file.name}. Click "Auto-Extract with AI" to fill the fields.`);
    } catch {
      toast.error('Failed to read transcript file.');
    }
  };

  const handleAutoExtract = async () => {
    if (!debriefTarget) return;
    const text = rawDebriefInput.trim();
    if (!text) {
      toast.error('Speak with the mic, paste notes, or upload a transcript first.');
      return;
    }
    stopRecording();
    setExtractingDebrief(true);
    try {
      const { data } = await api.post<ExtractDebriefResponse>('/interviews/extract-debrief', {
        companyName: debriefTarget.companyName,
        jobTitle: debriefTarget.jobTitle,
        interviewType: debriefTarget.interviewType,
        transcript: text,
      });
      if (data.questionsAsked) setDebriefQuestions(data.questionsAsked);
      if (data.weakTopics?.length) setDebriefWeakTopics(data.weakTopics.join(', '));
      if (data.selfRating) setDebriefRating(String(data.selfRating));
      if (data.reflectionSummary) setDebriefSummary(data.reflectionSummary);
      setExtractProvider(data.providerUsed);
      toast.success(
        data.providerUsed?.startsWith('gemini')
          ? 'Auto-filled from your debrief via Gemini AI. Review and save!'
          : 'Auto-filled using smart local extraction. Review and save!'
      );
    } catch (err) {
      toast.error(getErrorMessage(err));
    } finally {
      setExtractingDebrief(false);
    }
  };

  const handleSave = async (e: React.FormEvent) => {
    e.preventDefault();
    try {
      const payload = {
        applicationId: applicationId ? Number(applicationId) : null,
        companyName,
        jobTitle,
        interviewType,
        roundName: roundName || null,
        interviewDate,
        interviewTime: interviewTime || null,
        durationMinutes: 60,
        meetingLink: meetingLink || null,
        recruiterName: recruiterName || null,
        prepNotes: prepNotes || null,
        interviewNotes: interviewNotes || null,
        outcome,
        reminderMinutesBefore: 60,
      };
      if (editing) {
        await api.put(`/interviews/${editing.id}`, payload);
        toast.success('Interview updated');
      } else {
        await api.post('/interviews', payload);
        toast.success('Interview scheduled');
      }
      setModalOpen(false);
      refreshQueries();
    } catch (err) {
      toast.error(getErrorMessage(err));
    }
  };

  const handleSaveDebrief = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!debriefTarget) return;
    setSavingDebrief(true);
    try {
      await api.patch(`/interviews/${debriefTarget.id}/reflection`, {
        questionsAsked: debriefQuestions.trim() || null,
        weakTopics: debriefWeakTopics
          .split(',')
          .map((t) => t.trim())
          .filter(Boolean),
        selfRating: debriefRating ? Number(debriefRating) : null,
        reflectionSummary: debriefSummary.trim() || null,
        outcome: debriefOutcome,
      });
      toast.success('Saved to your Interview Memory Bank');
      setDebriefTarget(null);
      refreshQueries();
    } catch (err) {
      toast.error(getErrorMessage(err));
    } finally {
      setSavingDebrief(false);
    }
  };

  const handleDelete = async (id: number) => {
    if (!window.confirm('Delete this interview?')) return;
    await api.delete(`/interviews/${id}`);
    refreshQueries();
  };

  const groupedByDate = interviews.reduce<Record<string, Interview[]>>((acc, iv) => {
    acc[iv.interviewDate] = acc[iv.interviewDate] || [];
    acc[iv.interviewDate].push(iv);
    return acc;
  }, {});

  return (
    <div className="space-y-5">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <h1 className="text-xl font-semibold tracking-tight">Interviews & Memory Bank</h1>
          <p className="text-xs text-zinc-500 dark:text-zinc-400">
            Track scheduled rounds, log questions & mistakes right after interviews, and spot weak topics to revise next.
          </p>
        </div>
        <div className="flex flex-wrap items-center gap-2">
          <div className="flex rounded-lg border border-zinc-200 bg-white p-0.5 dark:border-zinc-800 dark:bg-zinc-900">
            <button
              onClick={() => setView('list')}
              className={cn(
                'flex items-center gap-1 rounded-md px-2.5 py-1 text-xs font-medium',
                view === 'list' ? 'bg-indigo-600 text-white' : 'text-zinc-600 dark:text-zinc-400'
              )}
            >
              <List className="h-3.5 w-3.5" /> Rounds
            </button>
            <button
              onClick={() => setView('schedule')}
              className={cn(
                'flex items-center gap-1 rounded-md px-2.5 py-1 text-xs font-medium',
                view === 'schedule' ? 'bg-indigo-600 text-white' : 'text-zinc-600 dark:text-zinc-400'
              )}
            >
              <CalendarIcon className="h-3.5 w-3.5" /> Schedule
            </button>
            <button
              onClick={() => setView('memory')}
              className={cn(
                'flex items-center gap-1 rounded-md px-2.5 py-1 text-xs font-medium',
                view === 'memory' ? 'bg-indigo-600 text-white' : 'text-zinc-600 dark:text-zinc-400'
              )}
            >
              <Brain className="h-3.5 w-3.5" /> Memory Bank
            </button>
          </div>
          <Button size="sm" onClick={() => openModal()}>
            <Plus className="h-3.5 w-3.5" /> Add Interview
          </Button>
        </div>
      </div>

      {/* Interview Memory Bank Revision Banner */}
      {memoryBank && (
        <Card className="border-indigo-200/80 bg-indigo-50/40 dark:border-indigo-900/70 dark:bg-indigo-950/20">
          <CardContent className="flex flex-col gap-3 p-4 sm:flex-row sm:items-center sm:justify-between">
            <div className="flex items-start gap-3">
              <div className="mt-0.5 flex h-9 w-9 shrink-0 items-center justify-center rounded-lg bg-indigo-600 text-white">
                <Brain className="h-4 w-4" />
              </div>
              <div className="space-y-1 text-xs">
                <div className="flex flex-wrap items-center gap-2">
                  <span className="font-semibold text-zinc-900 dark:text-zinc-100">Interview Memory Bank</span>
                  <Badge variant="default">{memoryBank.totalReflections} Debrief(s)</Badge>
                  {memoryBank.avgConfidenceRating != null && (
                    <Badge variant="secondary">Avg Confidence: {memoryBank.avgConfidenceRating} / 5</Badge>
                  )}
                </div>
                <p className="text-zinc-700 dark:text-zinc-300">{memoryBank.focusAlert}</p>
                {memoryBank.recurringWeakTopics.length > 0 && (
                  <div className="flex flex-wrap items-center gap-1.5 pt-1">
                    {memoryBank.recurringWeakTopics.slice(0, 6).map((wt) => (
                      <span
                        key={wt.topic}
                        className="inline-flex items-center gap-1 rounded-md border border-amber-300/80 bg-amber-50 px-2 py-0.5 text-[11px] font-medium text-amber-800 dark:border-amber-800 dark:bg-amber-950/60 dark:text-amber-300"
                      >
                        <AlertTriangle className="h-3 w-3" />
                        {wt.topic}
                        {wt.count > 1 && <span className="font-mono text-[10px]">×{wt.count}</span>}
                      </span>
                    ))}
                  </div>
                )}
              </div>
            </div>
            {view !== 'memory' && (
              <Button size="sm" variant="outline" onClick={() => setView('memory')} className="shrink-0">
                <BookOpenCheck className="h-3.5 w-3.5" /> View Cheat Sheet
              </Button>
            )}
          </CardContent>
        </Card>
      )}

      {isLoading ? (
        <Skeleton className="h-72" />
      ) : interviews.length === 0 ? (
        <EmptyState
          icon={CalendarClock}
          title="No interviews scheduled yet"
          description="Schedule technical, HR, behavioral, or coding rounds and log post-interview reflections."
          action={
            <Button size="sm" onClick={() => openModal()}>
              <Plus className="h-3.5 w-3.5" /> Schedule Interview
            </Button>
          }
        />
      ) : view === 'memory' ? (
        <div className="space-y-4">
          {!memoryBank || memoryBank.recentReflections.length === 0 ? (
            <EmptyState
              icon={Brain}
              title="No post-interview reflections logged yet"
              description="Click 'Log Debrief' on any interview round to record questions asked and topics to revise next time."
              action={
                <Button size="sm" variant="outline" onClick={() => setView('list')}>
                  Go to Interview Rounds
                </Button>
              }
            />
          ) : (
            <div className="grid grid-cols-1 gap-4 md:grid-cols-2">
              {memoryBank.recentReflections.map((ref) => {
                const fullIv = interviews.find((i) => i.id === ref.interviewId);
                return (
                  <Card key={ref.interviewId}>
                    <CardHeader className="pb-2">
                      <div className="flex items-start justify-between gap-2">
                        <div>
                          <div className="flex flex-wrap items-center gap-2">
                            <Badge>{formatEnumLabel(ref.interviewType)}</Badge>
                            {ref.selfRating != null && (
                              <Badge variant={ref.selfRating >= 4 ? 'success' : 'warning'}>
                                <Star className="h-3 w-3" /> {ref.selfRating}/5 Confidence
                              </Badge>
                            )}
                          </div>
                          <CardTitle className="mt-2 text-base">
                            {ref.companyName} — {ref.jobTitle}
                          </CardTitle>
                          <CardDescription>{formatDate(ref.interviewDate)}</CardDescription>
                        </div>
                        {fullIv && (
                          <Button size="sm" variant="outline" onClick={() => openDebriefModal(fullIv)}>
                            Edit Debrief
                          </Button>
                        )}
                      </div>
                    </CardHeader>
                    <CardContent className="space-y-2.5 text-xs">
                      {ref.questionsAsked && (
                        <div className="rounded-lg bg-zinc-50 p-2.5 dark:bg-zinc-900/50">
                          <p className="font-semibold text-zinc-700 dark:text-zinc-200">Questions Asked</p>
                          <p className="mt-0.5 text-zinc-600 dark:text-zinc-400">{ref.questionsAsked}</p>
                        </div>
                      )}
                      {ref.weakTopics.length > 0 && (
                        <div>
                          <p className="mb-1 font-semibold text-amber-700 dark:text-amber-400">Topics to Revise</p>
                          <div className="flex flex-wrap gap-1.5">
                            {ref.weakTopics.map((t) => (
                              <Badge key={t} variant="warning">
                                {t}
                              </Badge>
                            ))}
                          </div>
                        </div>
                      )}
                      {ref.reflectionSummary && (
                        <div className="rounded-lg border border-zinc-100 p-2.5 dark:border-zinc-800">
                          <p className="font-semibold text-zinc-700 dark:text-zinc-200">Key Takeaway</p>
                          <p className="mt-0.5 text-zinc-600 dark:text-zinc-400">{ref.reflectionSummary}</p>
                        </div>
                      )}
                    </CardContent>
                  </Card>
                );
              })}
            </div>
          )}
        </div>
      ) : view === 'list' ? (
        <div className="grid grid-cols-1 gap-4 md:grid-cols-2">
          {interviews.map((iv) => (
            <Card key={iv.id}>
              <CardHeader className="pb-2">
                <div className="flex items-start justify-between gap-2">
                  <div>
                    <div className="flex flex-wrap items-center gap-2">
                      <Badge>{formatEnumLabel(iv.interviewType)}</Badge>
                      <Badge variant={iv.outcome === 'COMPLETED' ? 'success' : iv.outcome === 'CANCELLED' ? 'danger' : 'outline'}>
                        {formatEnumLabel(iv.outcome)}
                      </Badge>
                      {iv.selfRating != null && (
                        <Badge variant="secondary">
                          <Star className="h-3 w-3 text-amber-500" /> {iv.selfRating}/5
                        </Badge>
                      )}
                    </div>
                    <CardTitle className="mt-2 text-base">
                      {iv.companyName} — {iv.jobTitle}
                    </CardTitle>
                    {iv.roundName && <CardDescription>{iv.roundName}</CardDescription>}
                  </div>
                  <div className="flex items-center gap-1">
                    <Button size="sm" variant="outline" onClick={() => openDebriefModal(iv)}>
                      <Sparkles className="h-3 w-3 text-indigo-600" />
                      {iv.questionsAsked || iv.weakTopics?.length ? 'Edit Debrief' : 'Log Debrief'}
                    </Button>
                    <Button size="icon" variant="ghost" onClick={() => openModal(iv)}>
                      <Pencil className="h-3.5 w-3.5" />
                    </Button>
                    <Button size="icon" variant="ghost" onClick={() => handleDelete(iv.id)}>
                      <Trash2 className="h-3.5 w-3.5 text-rose-500" />
                    </Button>
                  </div>
                </div>
              </CardHeader>
              <CardContent className="space-y-2.5 text-xs">
                <div className="flex flex-wrap items-center justify-between gap-2 font-mono text-zinc-600 dark:text-zinc-300">
                  <span>
                    {formatDate(iv.interviewDate)} {iv.interviewTime ? `· ${iv.interviewTime.slice(0, 5)}` : ''}
                  </span>
                  {iv.meetingLink && (
                    <a
                      href={iv.meetingLink}
                      target="_blank"
                      rel="noreferrer"
                      className="inline-flex items-center gap-1 font-sans font-medium text-indigo-600 hover:underline dark:text-indigo-400"
                    >
                      <Video className="h-3.5 w-3.5" /> Join Meeting
                    </a>
                  )}
                </div>
                {iv.prepNotes && (
                  <div className="rounded-lg bg-zinc-50 p-2.5 text-zinc-600 dark:bg-zinc-900/50 dark:text-zinc-400">
                    <span className="font-semibold text-zinc-700 dark:text-zinc-300">Prep:</span> {iv.prepNotes}
                  </div>
                )}
                {iv.questionsAsked && (
                  <div className="rounded-lg border border-indigo-100 bg-indigo-50/40 p-2.5 text-zinc-700 dark:border-indigo-900/60 dark:bg-indigo-950/20 dark:text-zinc-300">
                    <span className="font-semibold">Questions Asked:</span> {iv.questionsAsked}
                  </div>
                )}
                {iv.weakTopics && iv.weakTopics.length > 0 && (
                  <div className="flex flex-wrap items-center gap-1">
                    <span className="text-[11px] font-medium text-amber-700 dark:text-amber-400">Revise:</span>
                    {iv.weakTopics.map((t) => (
                      <Badge key={t} variant="warning">
                        {t}
                      </Badge>
                    ))}
                  </div>
                )}
                {iv.reflectionSummary && (
                  <div className="rounded-lg border border-zinc-100 p-2.5 text-zinc-600 dark:border-zinc-800 dark:text-zinc-400">
                    <span className="font-semibold text-zinc-700 dark:text-zinc-300">Takeaway:</span> {iv.reflectionSummary}
                  </div>
                )}
              </CardContent>
            </Card>
          ))}
        </div>
      ) : (
        <div className="space-y-4">
          {Object.entries(groupedByDate).map(([date, list]) => (
            <Card key={date}>
              <CardHeader className="pb-2">
                <CardTitle className="font-mono text-sm">{formatDate(date)}</CardTitle>
              </CardHeader>
              <CardContent className="space-y-2">
                {list.map((iv) => (
                  <div
                    key={iv.id}
                    className="flex flex-wrap items-center justify-between gap-3 rounded-lg border border-zinc-100 p-3 text-xs dark:border-zinc-800"
                  >
                    <div>
                      <span className="font-mono text-indigo-600 dark:text-indigo-400">
                        {iv.interviewTime ? iv.interviewTime.slice(0, 5) : 'TBD'}
                      </span>{' '}
                      <span className="font-semibold">{iv.companyName}</span> — {iv.jobTitle}{' '}
                      <span className="text-zinc-500">({iv.roundName || formatEnumLabel(iv.interviewType)})</span>
                    </div>
                    <Badge>{formatEnumLabel(iv.outcome)}</Badge>
                  </div>
                ))}
              </CardContent>
            </Card>
          ))}
        </div>
      )}

      {/* Schedule / Edit Interview Modal */}
      <Dialog open={modalOpen} onOpenChange={setModalOpen}>
        <DialogContent>
          <DialogHeader>
            <DialogTitle>{editing ? 'Edit Interview' : 'Schedule Interview'}</DialogTitle>
          </DialogHeader>
          <form onSubmit={handleSave} className="space-y-3">
            <div>
              <label className="mb-1 block text-xs font-medium">Link Application (Optional)</label>
              <SelectInput
                value={applicationId}
                onChange={(e) => {
                  const val = e.target.value;
                  setApplicationId(val);
                  const found = appsData?.items.find((a) => String(a.id) === val);
                  if (found) {
                    setCompanyName(found.companyName);
                    setJobTitle(found.jobTitle);
                    if (found.recruiterName) setRecruiterName(found.recruiterName);
                  }
                }}
              >
                <option value="">Standalone interview</option>
                {(appsData?.items || []).map((a) => (
                  <option key={a.id} value={a.id}>
                    {a.companyName} — {a.jobTitle}
                  </option>
                ))}
              </SelectInput>
            </div>
            <div className="grid grid-cols-2 gap-3">
              <Input value={companyName} onChange={(e) => setCompanyName(e.target.value)} placeholder="Company *" required />
              <Input value={jobTitle} onChange={(e) => setJobTitle(e.target.value)} placeholder="Job Title *" required />
            </div>
            <div className="grid grid-cols-3 gap-2">
              <SelectInput value={interviewType} onChange={(e) => setInterviewType(e.target.value)}>
                <option value="TECHNICAL">Technical</option>
                <option value="HR">HR</option>
                <option value="MANAGERIAL">Managerial</option>
                <option value="BEHAVIORAL">Behavioral</option>
                <option value="CODING">Coding</option>
                <option value="OTHER">Other</option>
              </SelectInput>
              <Input type="date" value={interviewDate} onChange={(e) => setInterviewDate(e.target.value)} required />
              <Input type="time" value={interviewTime} onChange={(e) => setInterviewTime(e.target.value)} />
            </div>
            <div className="grid grid-cols-2 gap-3">
              <Input value={roundName} onChange={(e) => setRoundName(e.target.value)} placeholder="Round (e.g. System Design)" />
              <SelectInput value={outcome} onChange={(e) => setOutcome(e.target.value)}>
                <option value="SCHEDULED">Scheduled</option>
                <option value="COMPLETED">Completed</option>
                <option value="PASSED">Passed</option>
                <option value="CANCELLED">Cancelled</option>
              </SelectInput>
            </div>
            <Input value={meetingLink} onChange={(e) => setMeetingLink(e.target.value)} placeholder="Meeting link (Zoom / Google Meet)" />
            <Textarea value={prepNotes} onChange={(e) => setPrepNotes(e.target.value)} rows={2} placeholder="Preparation notes..." />
            <Textarea value={interviewNotes} onChange={(e) => setInterviewNotes(e.target.value)} rows={2} placeholder="General interview notes..." />
            <div className="flex justify-end gap-2">
              <Button type="button" variant="outline" onClick={() => setModalOpen(false)}>
                Cancel
              </Button>
              <Button type="submit">{editing ? 'Save Changes' : 'Schedule'}</Button>
            </div>
          </form>
        </DialogContent>
      </Dialog>

      {/* Post-Interview Memory Bank Debrief Modal */}
      <Dialog open={debriefTarget != null} onOpenChange={(o) => !o && closeDebriefModal()}>
        <DialogContent className="max-h-[90vh] overflow-y-auto sm:max-w-xl">
          <DialogHeader>
            <DialogTitle className="flex items-center gap-2">
              <Brain className="h-4 w-4 text-indigo-600" />
              Post-Interview Debrief — {debriefTarget?.companyName}
            </DialogTitle>
            <DialogDescription>
              Speak a quick 30-second recap or paste/upload a transcript so AI auto-extracts your questions and mistakes.
            </DialogDescription>
          </DialogHeader>
          <form onSubmit={handleSaveDebrief} className="space-y-3">
            <div className="rounded-lg border border-indigo-200/80 bg-indigo-50/60 p-3 dark:border-indigo-900/60 dark:bg-indigo-950/30">
              <div className="mb-2 flex flex-wrap items-center justify-between gap-2">
                <div className="flex items-center gap-1.5 text-xs font-semibold text-indigo-950 dark:text-indigo-200">
                  <Sparkles className="h-3.5 w-3.5 text-indigo-600 dark:text-indigo-400" />
                  Voice Brain-Dump or Transcript Auto-Fill
                </div>
                <div className="flex flex-wrap items-center gap-1.5">
                  <Button
                    type="button"
                    size="sm"
                    variant={recording ? 'destructive' : 'outline'}
                    onClick={toggleRecording}
                    className="h-7 gap-1 px-2 text-xs"
                  >
                    {recording ? <Square className="h-3 w-3" /> : <Mic className="h-3 w-3" />}
                    {recording ? 'Stop Mic' : 'Speak Debrief'}
                  </Button>
                  <Button
                    type="button"
                    size="sm"
                    variant="outline"
                    onClick={() => fileInputRef.current?.click()}
                    className="h-7 gap-1 px-2 text-xs"
                  >
                    <Upload className="h-3 w-3" />
                    Upload .txt/.vtt
                  </Button>
                  <input
                    ref={fileInputRef}
                    type="file"
                    accept=".txt,.vtt,.md,text/plain"
                    className="hidden"
                    onChange={handleTranscriptUpload}
                  />
                </div>
              </div>
              <Textarea
                value={rawDebriefInput}
                onChange={(e) => setRawDebriefInput(e.target.value)}
                rows={3}
                placeholder='Speak or paste here, e.g.: "They asked about Spring Boot transaction isolation and SQL composite indexes. I blanked on repeatable read vs serializable..."'
                className="bg-white/90 text-xs dark:bg-slate-950/70"
              />
              <div className="mt-2 flex items-center justify-between gap-2">
                <span className="text-[11px] text-slate-600 dark:text-slate-400">
                  {recording
                    ? 'Listening via mic... speak naturally, then stop & extract.'
                    : extractProvider
                      ? `Filled via ${extractProvider.startsWith('gemini') ? 'Gemini AI' : 'local heuristic fallback'} — review fields below.`
                      : 'AI fills Questions, Weak Topics, Rating & Takeaway below.'}
                </span>
                <Button
                  type="button"
                  size="sm"
                  onClick={handleAutoExtract}
                  disabled={extractingDebrief || !rawDebriefInput.trim()}
                  className="h-7 gap-1 px-2.5 text-xs"
                >
                  <Sparkles className="h-3 w-3" />
                  {extractingDebrief ? 'Extracting...' : 'Auto-Extract with AI'}
                </Button>
              </div>
            </div>

            <div>
              <label className="mb-1 block text-xs font-medium">Questions Asked</label>
              <Textarea
                value={debriefQuestions}
                onChange={(e) => setDebriefQuestions(e.target.value)}
                rows={3}
                placeholder="e.g. How do B-Tree indexes work in MySQL? Design a rate limiter."
              />
            </div>
            <div>
              <label className="mb-1 block text-xs font-medium">Weak / Tricky Topics (comma-separated)</label>
              <Input
                value={debriefWeakTopics}
                onChange={(e) => setDebriefWeakTopics(e.target.value)}
                placeholder="e.g. SQL Indexing, Java Concurrency, System Design Caching"
              />
            </div>
            <div className="grid grid-cols-1 gap-3 sm:grid-cols-2">
              <div>
                <label className="mb-1 block text-xs font-medium">Confidence Rating (1–5)</label>
                <SelectInput value={debriefRating} onChange={(e) => setDebriefRating(e.target.value)}>
                  <option value="5">5 — Nailed it</option>
                  <option value="4">4 — Strong</option>
                  <option value="3">3 — Okay / Mixed</option>
                  <option value="2">2 — Struggled</option>
                  <option value="1">1 — Need major prep</option>
                </SelectInput>
              </div>
              <div>
                <label className="mb-1 block text-xs font-medium">Round Outcome</label>
                <SelectInput value={debriefOutcome} onChange={(e) => setDebriefOutcome(e.target.value)}>
                  <option value="COMPLETED">Completed</option>
                  <option value="PASSED">Passed</option>
                  <option value="SCHEDULED">Scheduled</option>
                  <option value="CANCELLED">Cancelled</option>
                </SelectInput>
              </div>
            </div>
            <div>
              <label className="mb-1 block text-xs font-medium">Key Takeaway / Mistake to Avoid Next Time</label>
              <Textarea
                value={debriefSummary}
                onChange={(e) => setDebriefSummary(e.target.value)}
                rows={2}
                placeholder="e.g. Revise composite index column order before next backend round."
              />
            </div>
            <div className="flex justify-end gap-2">
              <Button type="button" variant="outline" onClick={closeDebriefModal}>
                Cancel
              </Button>
              <Button type="submit" disabled={savingDebrief}>
                {savingDebrief ? 'Saving...' : 'Save to Memory Bank'}
              </Button>
            </div>
          </form>
        </DialogContent>
      </Dialog>
    </div>
  );
}
