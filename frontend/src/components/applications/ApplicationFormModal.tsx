import React, { useEffect, useState } from 'react';
import { useForm } from 'react-hook-form';
import { zodResolver } from '@hookform/resolvers/zod';
import { z } from 'zod';
import { useQueryClient } from '@tanstack/react-query';
import { toast } from 'sonner';
import { AlertTriangle } from 'lucide-react';
import { Dialog, DialogContent, DialogDescription, DialogHeader, DialogTitle } from '@/components/ui/dialog';
import { Button } from '@/components/ui/button';
import { Input, SelectInput, Textarea } from '@/components/ui/input';
import { api, getErrorMessage } from '@/lib/api';
import { APPLICATION_STATUSES, STATUS_LABELS } from '@/lib/utils';
import type { Application, Resume } from '@/types';

const schema = z.object({
  companyName: z.string().min(1, 'Company name is required'),
  jobTitle: z.string().min(1, 'Job title is required'),
  jobSource: z.string(),
  status: z.string(),
  workMode: z.string(),
  employmentType: z.string(),
  priority: z.string(),
  location: z.string().optional(),
  salaryRange: z.string().optional(),
  companyWebsite: z.string().optional(),
  jobPostingUrl: z.string().optional(),
  dateApplied: z.string().optional(),
  nextFollowupDate: z.string().optional(),
  recruiterName: z.string().optional(),
  recruiterEmail: z.string().optional(),
  resumeId: z.string().optional(),
  tagsText: z.string().optional(),
  jobDescription: z.string().optional(),
  initialNote: z.string().optional(),
});

type FormValues = z.infer<typeof schema>;

export function ApplicationFormModal({
  open,
  onOpenChange,
  editing,
  resumes = [],
  onSaved,
}: {
  open: boolean;
  onOpenChange: (open: boolean) => void;
  editing?: Application | null;
  resumes?: Resume[];
  onSaved?: (app: Application) => void;
}) {
  const queryClient = useQueryClient();
  const [duplicateWarning, setDuplicateWarning] = useState<Application[]>([]);
  const [submitting, setSubmitting] = useState(false);

  const form = useForm<FormValues>({
    resolver: zodResolver(schema),
    defaultValues: {
      companyName: '',
      jobTitle: '',
      jobSource: 'LinkedIn',
      status: 'APPLIED',
      workMode: 'HYBRID',
      employmentType: 'FULL_TIME',
      priority: 'MEDIUM',
      location: '',
      salaryRange: '',
      companyWebsite: '',
      jobPostingUrl: '',
      dateApplied: new Date().toISOString().slice(0, 10),
      nextFollowupDate: '',
      recruiterName: '',
      recruiterEmail: '',
      resumeId: '',
      tagsText: '',
      jobDescription: '',
      initialNote: '',
    },
  });

  useEffect(() => {
    setDuplicateWarning([]);
    if (editing) {
      form.reset({
        companyName: editing.companyName,
        jobTitle: editing.jobTitle,
        jobSource: editing.jobSource || 'LinkedIn',
        status: editing.status || 'APPLIED',
        workMode: editing.workMode || 'HYBRID',
        employmentType: editing.employmentType || 'FULL_TIME',
        priority: editing.priority || 'MEDIUM',
        location: editing.location || '',
        salaryRange: editing.salaryRange || '',
        companyWebsite: editing.companyWebsite || '',
        jobPostingUrl: editing.jobPostingUrl || '',
        dateApplied: editing.dateApplied || '',
        nextFollowupDate: editing.nextFollowupDate || '',
        recruiterName: editing.recruiterName || '',
        recruiterEmail: editing.recruiterEmail || '',
        resumeId: editing.resumeId ? String(editing.resumeId) : '',
        tagsText: editing.tags?.map((t) => t.name).join(', ') || '',
        jobDescription: editing.jobDescription || '',
        initialNote: '',
      });
    } else {
      form.reset({
        companyName: '',
        jobTitle: '',
        jobSource: 'LinkedIn',
        status: 'APPLIED',
        workMode: 'HYBRID',
        employmentType: 'FULL_TIME',
        priority: 'MEDIUM',
        location: '',
        salaryRange: '',
        companyWebsite: '',
        jobPostingUrl: '',
        dateApplied: new Date().toISOString().slice(0, 10),
        nextFollowupDate: '',
        recruiterName: '',
        recruiterEmail: '',
        resumeId: resumes.find((r) => r.primaryResume)?.id ? String(resumes.find((r) => r.primaryResume)?.id) : '',
        tagsText: '',
        jobDescription: '',
        initialNote: '',
      });
    }
  }, [editing, open, form, resumes]);

  const checkDuplicates = async () => {
    if (editing) return;
    const companyName = form.getValues('companyName');
    const jobTitle = form.getValues('jobTitle');
    const jobPostingUrl = form.getValues('jobPostingUrl');
    if (!companyName || !jobTitle) return;
    try {
      const res = await api.get<{ duplicateFound: boolean; matches: Application[] }>('/applications/check-duplicate', {
        params: { companyName, jobTitle, jobPostingUrl },
      });
      setDuplicateWarning(res.data.matches || []);
    } catch {
      // ignore
    }
  };

  const submitForm = async (values: FormValues, forceCreate = false) => {
    setSubmitting(true);
    try {
      const payload = {
        companyName: values.companyName,
        jobTitle: values.jobTitle,
        jobSource: values.jobSource,
        status: values.status,
        workMode: values.workMode,
        employmentType: values.employmentType,
        priority: values.priority,
        location: values.location || null,
        salaryRange: values.salaryRange || null,
        companyWebsite: values.companyWebsite || null,
        jobPostingUrl: values.jobPostingUrl || null,
        dateApplied: values.dateApplied || null,
        nextFollowupDate: values.nextFollowupDate || null,
        recruiterName: values.recruiterName || null,
        recruiterEmail: values.recruiterEmail || null,
        resumeId: values.resumeId ? Number(values.resumeId) : null,
        tags: values.tagsText
          ? values.tagsText
              .split(',')
              .map((s) => s.trim())
              .filter(Boolean)
          : [],
        jobDescription: values.jobDescription || null,
        initialNote: values.initialNote || null,
        forceCreate,
      };

      const res = editing
        ? await api.put<Application>(`/applications/${editing.id}`, payload)
        : await api.post<Application>('/applications', payload);

      toast.success(editing ? 'Application updated' : 'Application added to Jobolio');
      queryClient.invalidateQueries({ queryKey: ['applications'] });
      queryClient.invalidateQueries({ queryKey: ['dashboard'] });
      queryClient.invalidateQueries({ queryKey: ['analytics'] });
      queryClient.invalidateQueries({ queryKey: ['calendar'] });
      onSaved?.(res.data);
      onOpenChange(false);
    } catch (err) {
      const msg = getErrorMessage(err);
      if (msg.toLowerCase().includes('duplicate')) {
        await checkDuplicates();
      }
      toast.error(msg);
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <Dialog open={open} onOpenChange={onOpenChange}>
      <DialogContent className="max-w-2xl">
        <DialogHeader>
          <DialogTitle>{editing ? 'Edit Application' : 'Add Job Application'}</DialogTitle>
          <DialogDescription>
            Track company details, recruiter contact, resume version, and follow-up schedule.
          </DialogDescription>
        </DialogHeader>

        {duplicateWarning.length > 0 && (
          <div className="mb-4 flex items-start gap-2.5 rounded-lg border border-amber-300 bg-amber-50 p-3 text-xs text-amber-900 dark:border-amber-800 dark:bg-amber-950/50 dark:text-amber-200">
            <AlertTriangle className="mt-0.5 h-4 w-4 shrink-0 text-amber-600" />
            <div className="flex-1">
              <p className="font-medium">Possible duplicate detected</p>
              <p className="mt-0.5 text-amber-800/90 dark:text-amber-300/90">
                You already track {duplicateWarning[0].companyName} — {duplicateWarning[0].jobTitle} (
                {STATUS_LABELS[duplicateWarning[0].status] || duplicateWarning[0].status}).
              </p>
              <Button
                type="button"
                size="sm"
                variant="outline"
                className="mt-2 h-7 border-amber-400 bg-white/80 text-xs"
                onClick={form.handleSubmit((vals) => submitForm(vals, true))}
              >
                Add Anyway
              </Button>
            </div>
          </div>
        )}

        <form onSubmit={form.handleSubmit((vals) => submitForm(vals, false))} className="space-y-4">
          <div className="grid grid-cols-1 gap-3 sm:grid-cols-2">
            <div>
              <label className="mb-1 block text-xs font-medium text-zinc-700 dark:text-zinc-300">Company *</label>
              <Input {...form.register('companyName')} onBlur={checkDuplicates} placeholder="e.g. Stripe" />
              {form.formState.errors.companyName && (
                <p className="mt-1 text-[11px] text-rose-500">{form.formState.errors.companyName.message}</p>
              )}
            </div>
            <div>
              <label className="mb-1 block text-xs font-medium text-zinc-700 dark:text-zinc-300">Job Title *</label>
              <Input {...form.register('jobTitle')} onBlur={checkDuplicates} placeholder="e.g. Senior Backend Engineer" />
              {form.formState.errors.jobTitle && (
                <p className="mt-1 text-[11px] text-rose-500">{form.formState.errors.jobTitle.message}</p>
              )}
            </div>
          </div>

          <div className="grid grid-cols-2 gap-3 sm:grid-cols-4">
            <div>
              <label className="mb-1 block text-xs font-medium text-zinc-700 dark:text-zinc-300">Status</label>
              <SelectInput {...form.register('status')}>
                {APPLICATION_STATUSES.map((s) => (
                  <option key={s} value={s}>
                    {STATUS_LABELS[s]}
                  </option>
                ))}
              </SelectInput>
            </div>
            <div>
              <label className="mb-1 block text-xs font-medium text-zinc-700 dark:text-zinc-300">Source</label>
              <SelectInput {...form.register('jobSource')}>
                <option value="LinkedIn">LinkedIn</option>
                <option value="Naukri">Naukri</option>
                <option value="Indeed">Indeed</option>
                <option value="Company Career Page">Company Career Page</option>
                <option value="Referral">Referral</option>
                <option value="Wellfound">Wellfound</option>
                <option value="Other">Other</option>
              </SelectInput>
            </div>
            <div>
              <label className="mb-1 block text-xs font-medium text-zinc-700 dark:text-zinc-300">Work Mode</label>
              <SelectInput {...form.register('workMode')}>
                <option value="REMOTE">Remote</option>
                <option value="HYBRID">Hybrid</option>
                <option value="ONSITE">Onsite</option>
              </SelectInput>
            </div>
            <div>
              <label className="mb-1 block text-xs font-medium text-zinc-700 dark:text-zinc-300">Priority</label>
              <SelectInput {...form.register('priority')}>
                <option value="LOW">Low</option>
                <option value="MEDIUM">Medium</option>
                <option value="HIGH">High</option>
                <option value="URGENT">Urgent</option>
              </SelectInput>
            </div>
          </div>

          <div className="grid grid-cols-1 gap-3 sm:grid-cols-3">
            <div>
              <label className="mb-1 block text-xs font-medium text-zinc-700 dark:text-zinc-300">Location</label>
              <Input {...form.register('location')} placeholder="Bengaluru / Remote" />
            </div>
            <div>
              <label className="mb-1 block text-xs font-medium text-zinc-700 dark:text-zinc-300">Salary Range</label>
              <Input {...form.register('salaryRange')} placeholder="$160k - $200k" />
            </div>
            <div>
              <label className="mb-1 block text-xs font-medium text-zinc-700 dark:text-zinc-300">Employment Type</label>
              <SelectInput {...form.register('employmentType')}>
                <option value="FULL_TIME">Full-Time</option>
                <option value="PART_TIME">Part-Time</option>
                <option value="CONTRACT">Contract</option>
                <option value="INTERNSHIP">Internship</option>
              </SelectInput>
            </div>
          </div>

          <div className="grid grid-cols-1 gap-3 sm:grid-cols-3">
            <div>
              <label className="mb-1 block text-xs font-medium text-zinc-700 dark:text-zinc-300">Date Applied</label>
              <Input type="date" {...form.register('dateApplied')} />
            </div>
            <div>
              <label className="mb-1 block text-xs font-medium text-zinc-700 dark:text-zinc-300">Next Follow-up</label>
              <Input type="date" {...form.register('nextFollowupDate')} />
            </div>
            <div>
              <label className="mb-1 block text-xs font-medium text-zinc-700 dark:text-zinc-300">Resume Version</label>
              <SelectInput {...form.register('resumeId')}>
                <option value="">None linked</option>
                {resumes.map((r) => (
                  <option key={r.id} value={r.id}>
                    {r.versionName}
                  </option>
                ))}
              </SelectInput>
            </div>
          </div>

          <div className="grid grid-cols-1 gap-3 sm:grid-cols-2">
            <div>
              <label className="mb-1 block text-xs font-medium text-zinc-700 dark:text-zinc-300">Job Posting URL</label>
              <Input {...form.register('jobPostingUrl')} placeholder="https://..." />
            </div>
            <div>
              <label className="mb-1 block text-xs font-medium text-zinc-700 dark:text-zinc-300">Company Website</label>
              <Input {...form.register('companyWebsite')} placeholder="https://..." />
            </div>
          </div>

          <div className="grid grid-cols-1 gap-3 sm:grid-cols-3">
            <div>
              <label className="mb-1 block text-xs font-medium text-zinc-700 dark:text-zinc-300">Recruiter Name</label>
              <Input {...form.register('recruiterName')} placeholder="Optional" />
            </div>
            <div>
              <label className="mb-1 block text-xs font-medium text-zinc-700 dark:text-zinc-300">Recruiter Email</label>
              <Input {...form.register('recruiterEmail')} placeholder="recruiter@company.com" />
            </div>
            <div>
              <label className="mb-1 block text-xs font-medium text-zinc-700 dark:text-zinc-300">Tags (comma-separated)</label>
              <Input {...form.register('tagsText')} placeholder="Referral, Remote, Dream Role" />
            </div>
          </div>

          <div>
            <label className="mb-1 block text-xs font-medium text-zinc-700 dark:text-zinc-300">Job Description</label>
            <Textarea {...form.register('jobDescription')} rows={3} placeholder="Paste key responsibilities and required skills for AI Job Match..." />
          </div>

          {!editing && (
            <div>
              <label className="mb-1 block text-xs font-medium text-zinc-700 dark:text-zinc-300">Initial Note</label>
              <Input {...form.register('initialNote')} placeholder="Optional context, referral contact, or key talking points..." />
            </div>
          )}

          <div className="flex justify-end gap-2 pt-2">
            <Button type="button" variant="outline" onClick={() => onOpenChange(false)}>
              Cancel
            </Button>
            <Button type="submit" disabled={submitting}>
              {submitting ? 'Saving...' : editing ? 'Save Changes' : 'Create Application'}
            </Button>
          </div>
        </form>
      </DialogContent>
    </Dialog>
  );
}
