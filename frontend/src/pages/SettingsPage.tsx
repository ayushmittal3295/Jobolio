import React, { useEffect, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { toast } from 'sonner';
import {
  User as UserIcon,
  Shield,
  Mail,
  Sparkles,
  Bell,
  Palette,
  Database,
  Download,
  Trash2,
  KeyRound,
} from 'lucide-react';
import { api, getErrorMessage } from '@/lib/api';
import { cn } from '@/lib/utils';
import { useAuth } from '@/context/AuthContext';
import { useTheme } from '@/context/ThemeContext';
import { Button } from '@/components/ui/button';
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from '@/components/ui/card';
import { Input, SelectInput, Textarea } from '@/components/ui/input';
import { Badge } from '@/components/ui/badge';
import type { EmailIntegrationStatus, User } from '@/types';

type TabId = 'profile' | 'security' | 'email' | 'ai' | 'notifications' | 'appearance' | 'data';

export function SettingsPage() {
  const { user, setUser, logout } = useAuth();
  const { theme, setTheme } = useTheme();
  const navigate = useNavigate();
  const queryClient = useQueryClient();

  const [tab, setTab] = useState<TabId>('profile');
  const [saving, setSaving] = useState(false);

  // Profile fields
  const [fullName, setFullName] = useState('');
  const [headline, setHeadline] = useState('');
  const [location, setLocation] = useState('');
  const [currentTitle, setCurrentTitle] = useState('');
  const [targetRoles, setTargetRoles] = useState('');
  const [experienceYears, setExperienceYears] = useState('');
  const [linkedinUrl, setLinkedinUrl] = useState('');
  const [githubUrl, setGithubUrl] = useState('');
  const [portfolioUrl, setPortfolioUrl] = useState('');
  const [summary, setSummary] = useState('');

  // Password
  const [currentPassword, setCurrentPassword] = useState('');
  const [newPassword, setNewPassword] = useState('');

  // Preferences
  const [autoApplyEmailStatus, setAutoApplyEmailStatus] = useState(false);
  const [emailNotifications, setEmailNotifications] = useState(true);
  const [interviewReminders, setInterviewReminders] = useState(true);
  const [assessmentReminders, setAssessmentReminders] = useState(true);
  const [followupReminders, setFollowupReminders] = useState(true);
  const [dailyDigest, setDailyDigest] = useState(false);
  const [aiProvider, setAiProvider] = useState('gemini');
  const [timezone, setTimezone] = useState('UTC');

  useEffect(() => {
    if (!user) return;
    setFullName(user.fullName || '');
    setHeadline(user.profile?.headline || '');
    setLocation(user.profile?.location || '');
    setCurrentTitle(user.profile?.currentTitle || '');
    setTargetRoles(user.profile?.targetRoles || '');
    setExperienceYears(user.profile?.experienceYears != null ? String(user.profile.experienceYears) : '');
    setLinkedinUrl(user.profile?.linkedinUrl || '');
    setGithubUrl(user.profile?.githubUrl || '');
    setPortfolioUrl(user.profile?.portfolioUrl || '');
    setSummary(user.profile?.summary || '');

    if (user.preferences) {
      setAutoApplyEmailStatus(user.preferences.autoApplyEmailStatus);
      setEmailNotifications(user.preferences.emailNotifications);
      setInterviewReminders(user.preferences.interviewReminders);
      setAssessmentReminders(user.preferences.assessmentReminders);
      setFollowupReminders(user.preferences.followupReminders);
      setDailyDigest(user.preferences.dailyDigest);
      setAiProvider(user.preferences.aiProvider || 'gemini');
      setTimezone(user.preferences.timezone || 'UTC');
    }
  }, [user]);

  const { data: intSummary } = useQuery({
    queryKey: ['settings-integrations'],
    queryFn: async () =>
      (
        await api.get<{
          geminiConfigured: boolean;
          geminiModel: string;
          gmail: EmailIntegrationStatus;
          googleCalendarEnabled: boolean;
        }>('/settings/integrations')
      ).data,
  });

  const saveProfile = async (e: React.FormEvent) => {
    e.preventDefault();
    setSaving(true);
    try {
      const res = await api.put<User>('/users/me/profile', {
        fullName,
        headline,
        location,
        currentTitle,
        targetRoles,
        experienceYears: experienceYears ? Number(experienceYears) : null,
        linkedinUrl,
        githubUrl,
        portfolioUrl,
        summary,
      });
      setUser(res.data);
      toast.success('Profile updated');
    } catch (err) {
      toast.error(getErrorMessage(err));
    } finally {
      setSaving(false);
    }
  };

  const savePreferences = async (nextTheme = theme) => {
    setSaving(true);
    try {
      const res = await api.put('/users/me/preferences', {
        theme: nextTheme,
        autoApplyEmailStatus,
        emailNotifications,
        interviewReminders,
        assessmentReminders,
        followupReminders,
        dailyDigest,
        aiProvider,
        timezone,
      });
      if (user) {
        setUser({ ...user, preferences: res.data });
      }
      queryClient.invalidateQueries({ queryKey: ['email-intelligence'] });
      toast.success('Preferences saved');
    } catch (err) {
      toast.error(getErrorMessage(err));
    } finally {
      setSaving(false);
    }
  };

  const changePassword = async (e: React.FormEvent) => {
    e.preventDefault();
    setSaving(true);
    try {
      await api.post('/users/me/password', { currentPassword, newPassword });
      setCurrentPassword('');
      setNewPassword('');
      toast.success('Password updated');
    } catch (err) {
      toast.error(getErrorMessage(err));
    } finally {
      setSaving(false);
    }
  };

  const exportJson = async () => {
    const res = await api.get('/settings/export-data', { responseType: 'blob' });
    const url = window.URL.createObjectURL(new Blob([res.data], { type: 'application/json' }));
    const a = document.createElement('a');
    a.href = url;
    a.download = 'jobolio-data-export.json';
    a.click();
    window.URL.revokeObjectURL(url);
  };

  const deleteAccount = async () => {
    if (!window.confirm('Permanently delete your Jobolio account and all associated records? This cannot be undone.')) return;
    try {
      await api.delete('/users/me');
      await logout();
      navigate('/register');
      toast.success('Account deleted');
    } catch (err) {
      toast.error(getErrorMessage(err));
    }
  };

  const tabs: { id: TabId; label: string; icon: React.ComponentType<{ className?: string }> }[] = [
    { id: 'profile', label: 'Profile & Account', icon: UserIcon },
    { id: 'security', label: 'Security & Password', icon: Shield },
    { id: 'email', label: 'Email Integration', icon: Mail },
    { id: 'ai', label: 'AI Preferences', icon: Sparkles },
    { id: 'notifications', label: 'Notifications', icon: Bell },
    { id: 'appearance', label: 'Appearance', icon: Palette },
    { id: 'data', label: 'Data Management', icon: Database },
  ];

  return (
    <div className="space-y-5">
      <div>
        <h1 className="text-xl font-semibold tracking-tight">Settings</h1>
        <p className="text-xs text-zinc-500 dark:text-zinc-400">
          Manage your profile, security, Gmail integration, AI provider settings, and workspace data.
        </p>
      </div>

      <div className="grid grid-cols-1 gap-5 lg:grid-cols-4">
        <Card className="h-fit p-2">
          <nav className="space-y-0.5">
            {tabs.map((t) => {
              const Icon = t.icon;
              return (
                <button
                  key={t.id}
                  onClick={() => setTab(t.id)}
                  className={cn(
                    'flex w-full items-center gap-2.5 rounded-lg px-3 py-2 text-xs font-medium transition-colors',
                    tab === t.id
                      ? 'bg-indigo-50 text-indigo-700 dark:bg-indigo-950/60 dark:text-indigo-300'
                      : 'text-zinc-600 hover:bg-zinc-100 dark:text-zinc-400 dark:hover:bg-zinc-800/60'
                  )}
                >
                  <Icon className="h-4 w-4" />
                  {t.label}
                </button>
              );
            })}
          </nav>
        </Card>

        <div className="lg:col-span-3">
          {tab === 'profile' && (
            <Card>
              <CardHeader>
                <CardTitle>Profile Information</CardTitle>
                <CardDescription>Used to personalize AI career insights and recommendations.</CardDescription>
              </CardHeader>
              <CardContent>
                <form onSubmit={saveProfile} className="space-y-3.5">
                  <div className="grid grid-cols-1 gap-3 sm:grid-cols-2">
                    <div>
                      <label className="mb-1 block text-xs font-medium">Full Name</label>
                      <Input value={fullName} onChange={(e) => setFullName(e.target.value)} required />
                    </div>
                    <div>
                      <label className="mb-1 block text-xs font-medium">Account Email</label>
                      <Input value={user?.email || ''} disabled />
                    </div>
                  </div>
                  <div className="grid grid-cols-1 gap-3 sm:grid-cols-2">
                    <div>
                      <label className="mb-1 block text-xs font-medium">Headline</label>
                      <Input value={headline} onChange={(e) => setHeadline(e.target.value)} placeholder="Senior Full-Stack Engineer" />
                    </div>
                    <div>
                      <label className="mb-1 block text-xs font-medium">Location</label>
                      <Input value={location} onChange={(e) => setLocation(e.target.value)} placeholder="Bengaluru / Remote" />
                    </div>
                  </div>
                  <div className="grid grid-cols-1 gap-3 sm:grid-cols-3">
                    <div>
                      <label className="mb-1 block text-xs font-medium">Current Title</label>
                      <Input value={currentTitle} onChange={(e) => setCurrentTitle(e.target.value)} />
                    </div>
                    <div>
                      <label className="mb-1 block text-xs font-medium">Target Roles</label>
                      <Input value={targetRoles} onChange={(e) => setTargetRoles(e.target.value)} placeholder="Staff Engineer, Tech Lead" />
                    </div>
                    <div>
                      <label className="mb-1 block text-xs font-medium">Experience (Years)</label>
                      <Input type="number" min={0} max={60} value={experienceYears} onChange={(e) => setExperienceYears(e.target.value)} />
                    </div>
                  </div>
                  <div className="grid grid-cols-1 gap-3 sm:grid-cols-3">
                    <Input value={linkedinUrl} onChange={(e) => setLinkedinUrl(e.target.value)} placeholder="LinkedIn URL" />
                    <Input value={githubUrl} onChange={(e) => setGithubUrl(e.target.value)} placeholder="GitHub URL" />
                    <Input value={portfolioUrl} onChange={(e) => setPortfolioUrl(e.target.value)} placeholder="Portfolio URL" />
                  </div>
                  <Textarea value={summary} onChange={(e) => setSummary(e.target.value)} rows={3} placeholder="Career summary..." />
                  <Button type="submit" disabled={saving}>
                    {saving ? 'Saving...' : 'Save Profile'}
                  </Button>
                </form>
              </CardContent>
            </Card>
          )}

          {tab === 'security' && (
            <Card>
              <CardHeader>
                <CardTitle>Security & Password</CardTitle>
                <CardDescription>Passwords are hashed with BCrypt (strength 12); sessions use signed JWTs.</CardDescription>
              </CardHeader>
              <CardContent className="space-y-4">
                <form onSubmit={changePassword} className="max-w-md space-y-3">
                  <div>
                    <label className="mb-1 block text-xs font-medium">Current Password</label>
                    <Input type="password" value={currentPassword} onChange={(e) => setCurrentPassword(e.target.value)} required />
                  </div>
                  <div>
                    <label className="mb-1 block text-xs font-medium">New Password (8+ characters)</label>
                    <Input type="password" value={newPassword} onChange={(e) => setNewPassword(e.target.value)} minLength={8} required />
                  </div>
                  <Button type="submit" disabled={saving || user?.demoUser}>
                    <KeyRound className="h-3.5 w-3.5" /> Update Password
                  </Button>
                  {user?.demoUser && <p className="text-[11px] text-amber-600">Demo account password cannot be changed.</p>}
                </form>
              </CardContent>
            </Card>
          )}

          {tab === 'email' && (
            <Card>
              <CardHeader>
                <CardTitle>Email Integration & Automation</CardTitle>
                <CardDescription>Configure Gmail OAuth behavior and automatic status application rules.</CardDescription>
              </CardHeader>
              <CardContent className="space-y-4 text-xs">
                <div className="flex items-center justify-between rounded-lg border border-zinc-200 p-3 dark:border-zinc-800">
                  <div>
                    <p className="font-semibold">Gmail OAuth 2.0 Status</p>
                    <p className="text-zinc-500">{intSummary?.gmail.setupInstructions}</p>
                  </div>
                  <Badge variant={intSummary?.gmail.syncStatus === 'CONNECTED' ? 'success' : 'warning'}>
                    {intSummary?.gmail.syncStatus || 'DISCONNECTED'}
                  </Badge>
                </div>

                <label className="flex items-center justify-between rounded-lg border border-zinc-200 p-3 dark:border-zinc-800">
                  <div>
                    <p className="font-semibold">Auto-apply high-confidence email updates</p>
                    <p className="text-zinc-500">
                      Automatically update existing application status when AI match confidence is &ge; 85% (otherwise requires manual review).
                    </p>
                  </div>
                  <input
                    type="checkbox"
                    checked={autoApplyEmailStatus}
                    onChange={(e) => setAutoApplyEmailStatus(e.target.checked)}
                    className="h-4 w-4 rounded"
                  />
                </label>

                <div className="flex flex-wrap gap-2">
                  <Button onClick={() => savePreferences()} disabled={saving}>
                    Save Email Preferences
                  </Button>
                  <Button
                    variant="outline"
                    onClick={async () => {
                      await api.post('/email/gmail/disconnect');
                      toast.success('Gmail disconnected');
                      queryClient.invalidateQueries({ queryKey: ['settings-integrations'] });
                    }}
                  >
                    Disconnect Gmail
                  </Button>
                </div>
              </CardContent>
            </Card>
          )}

          {tab === 'ai' && (
            <Card>
              <CardHeader>
                <CardTitle>AI Preferences</CardTitle>
                <CardDescription>Gemini API configuration status and provider selection.</CardDescription>
              </CardHeader>
              <CardContent className="space-y-4 text-xs">
                <div className="flex items-center justify-between rounded-lg border border-zinc-200 p-3 dark:border-zinc-800">
                  <div>
                    <p className="font-semibold">Gemini API Status</p>
                    <p className="text-zinc-500">Model: {intSummary?.geminiModel || 'gemini-3.8-flash'}</p>
                  </div>
                  <Badge variant={intSummary?.geminiConfigured ? 'success' : 'warning'}>
                    {intSummary?.geminiConfigured ? 'Configured via GEMINI_API_KEY' : 'Not Configured (Heuristic Fallback Active)'}
                  </Badge>
                </div>
                <div className="max-w-xs">
                  <label className="mb-1 block font-medium">Preferred AI Provider</label>
                  <SelectInput value={aiProvider} onChange={(e) => setAiProvider(e.target.value)}>
                    <option value="gemini">Google Gemini API</option>
                    <option value="heuristic">Local Heuristic Analyzer Only</option>
                  </SelectInput>
                </div>
                <Button onClick={() => savePreferences()} disabled={saving}>
                  Save AI Preferences
                </Button>
              </CardContent>
            </Card>
          )}

          {tab === 'notifications' && (
            <Card>
              <CardHeader>
                <CardTitle>Notification Preferences</CardTitle>
                <CardDescription>Choose which reminders and alerts appear in your Notification Center.</CardDescription>
              </CardHeader>
              <CardContent className="space-y-3 text-xs">
                {[
                  { label: 'New job emails detected', val: emailNotifications, set: setEmailNotifications },
                  { label: 'Upcoming interview reminders', val: interviewReminders, set: setInterviewReminders },
                  { label: 'Assessment deadline reminders', val: assessmentReminders, set: setAssessmentReminders },
                  { label: 'Follow-up date reminders', val: followupReminders, set: setFollowupReminders },
                  { label: 'Daily search digest', val: dailyDigest, set: setDailyDigest },
                ].map((opt) => (
                  <label
                    key={opt.label}
                    className="flex items-center justify-between rounded-lg border border-zinc-200 p-3 dark:border-zinc-800"
                  >
                    <span className="font-medium">{opt.label}</span>
                    <input type="checkbox" checked={opt.val} onChange={(e) => opt.set(e.target.checked)} className="h-4 w-4 rounded" />
                  </label>
                ))}
                <Button onClick={() => savePreferences()} disabled={saving}>
                  Save Notification Preferences
                </Button>
              </CardContent>
            </Card>
          )}

          {tab === 'appearance' && (
            <Card>
              <CardHeader>
                <CardTitle>Appearance</CardTitle>
                <CardDescription>Switch between crisp Light, Obsidian Dark, or System theme.</CardDescription>
              </CardHeader>
              <CardContent className="space-y-4">
                <div className="grid grid-cols-3 gap-3 max-w-md">
                  {(['light', 'dark', 'system'] as const).map((t) => (
                    <button
                      key={t}
                      onClick={() => {
                        setTheme(t);
                        savePreferences(t);
                      }}
                      className={cn(
                        'rounded-xl border p-3 text-xs font-medium capitalize transition-colors',
                        theme === t
                          ? 'border-indigo-600 bg-indigo-50 text-indigo-700 dark:bg-indigo-950/60 dark:text-indigo-300'
                          : 'border-zinc-200 hover:bg-zinc-50 dark:border-zinc-800 dark:hover:bg-zinc-900'
                      )}
                    >
                      {t}
                    </button>
                  ))}
                </div>
              </CardContent>
            </Card>
          )}

          {tab === 'data' && (
            <Card>
              <CardHeader>
                <CardTitle>Data Management</CardTitle>
                <CardDescription>Export your entire Jobolio workspace or permanently delete your account.</CardDescription>
              </CardHeader>
              <CardContent className="space-y-4 text-xs">
                <div className="flex flex-wrap items-center justify-between gap-3 rounded-lg border border-zinc-200 p-4 dark:border-zinc-800">
                  <div>
                    <p className="font-semibold">Export All Workspace Data (JSON)</p>
                    <p className="text-zinc-500">Includes applications, resumes metadata, interviews, reminders, and match analyses.</p>
                  </div>
                  <Button variant="outline" onClick={exportJson}>
                    <Download className="h-3.5 w-3.5" /> Export JSON
                  </Button>
                </div>

                <div className="flex flex-wrap items-center justify-between gap-3 rounded-lg border border-rose-200 bg-rose-50/40 p-4 dark:border-rose-900 dark:bg-rose-950/20">
                  <div>
                    <p className="font-semibold text-rose-700 dark:text-rose-400">Delete Account</p>
                    <p className="text-rose-600/80 dark:text-rose-300/80">Permanently removes your user account and all owned records.</p>
                  </div>
                  <Button variant="destructive" onClick={deleteAccount} disabled={user?.demoUser}>
                    <Trash2 className="h-3.5 w-3.5" /> Delete Account
                  </Button>
                </div>
              </CardContent>
            </Card>
          )}
        </div>
      </div>
    </div>
  );
}
