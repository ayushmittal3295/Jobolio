import React, { useEffect, useRef, useState } from 'react';
import { Link, useNavigate, useSearchParams } from 'react-router-dom';
import { useForm } from 'react-hook-form';
import { zodResolver } from '@hookform/resolvers/zod';
import { z } from 'zod';
import { toast } from 'sonner';
import { FlaskConical, ArrowRight, KeyRound, ShieldCheck } from 'lucide-react';
import { useAuth } from '@/context/AuthContext';
import { api, getErrorMessage, isTransientWakeError } from '@/lib/api';
import { Button } from '@/components/ui/button';
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from '@/components/ui/card';
import { Input } from '@/components/ui/input';

const loginSchema = z.object({
  email: z.string().email('Enter a valid email'),
  password: z.string().min(1, 'Password is required'),
});

const registerSchema = z.object({
  fullName: z.string().min(2, 'Full name is required'),
  email: z.string().email('Enter a valid email'),
  password: z.string().min(8, 'Password must be at least 8 characters'),
});

const forgotSchema = z.object({
  email: z.string().email('Enter a valid email'),
});

const resetSchema = z.object({
  token: z.string().min(6, 'Reset token is required'),
  newPassword: z.string().min(8, 'Password must be at least 8 characters'),
});

function AuthFrame({ title, subtitle, children }: { title: string; subtitle: string; children: React.ReactNode }) {
  return (
    <div className="flex min-h-screen flex-col items-center justify-center bg-[var(--bg-canvas)] px-4 py-10">
      <div className="mb-6 flex items-center gap-2.5">
        <div className="flex h-9 w-9 items-center justify-center rounded-xl bg-indigo-600 text-base font-bold text-white shadow-sm">
          J
        </div>
        <div>
          <h1 className="text-lg font-semibold tracking-tight text-zinc-900 dark:text-zinc-100">Jobolio</h1>
          <p className="text-xs text-zinc-500 dark:text-zinc-400">Your entire job hunt. One dashboard.</p>
        </div>
      </div>
      <Card className="w-full max-w-md shadow-sm">
        <CardHeader className="pb-3">
          <CardTitle className="text-lg">{title}</CardTitle>
          <CardDescription>{subtitle}</CardDescription>
        </CardHeader>
        <CardContent>{children}</CardContent>
      </Card>
      <p className="mt-5 flex items-center gap-1.5 text-[11px] text-zinc-500 dark:text-zinc-400">
        <ShieldCheck className="h-3.5 w-3.5 text-emerald-600" />
        BCrypt password hashing · JWT session isolation · Read-only OAuth
      </p>
    </div>
  );
}

function GoogleMark() {
  return (
    <svg className="h-4 w-4" viewBox="0 0 24 24" aria-hidden="true">
      <path
        fill="#EA4335"
        d="M12 10.2v3.9h5.5c-.2 1.3-1.5 3.9-5.5 3.9-3.3 0-6-2.7-6-6s2.7-6 6-6c1.9 0 3.1.8 3.9 1.5l2.7-2.6C16.9 3.3 14.7 2.4 12 2.4 6.7 2.4 2.4 6.7 2.4 12s4.3 9.6 9.6 9.6c5.5 0 9.2-3.9 9.2-9.4 0-.6-.1-1.1-.2-1.6H12z"
      />
      <path
        fill="#34A853"
        d="M3.5 7.4l3.2 2.3C7.6 7.9 9.6 6 12 6c1.9 0 3.1.8 3.9 1.5l2.7-2.6C16.9 3.3 14.7 2.4 12 2.4 8.3 2.4 5.1 4.5 3.5 7.4z"
      />
      <path
        fill="#FBBC05"
        d="M12 21.6c2.6 0 4.9-.9 6.5-2.4l-3-2.5c-.8.6-1.9 1-3.5 1-2.7 0-5-1.8-5.8-4.3l-3.3 2.5C4.5 19.3 8 21.6 12 21.6z"
      />
      <path
        fill="#4285F4"
        d="M21.2 12.2c0-.6-.1-1.1-.2-1.6H12v3.9h5.5c-.3 1.3-1.1 2.4-2.1 3.1l3 2.5c1.8-1.6 2.8-4.1 2.8-7.9z"
      />
    </svg>
  );
}

function FacebookMark() {
  return (
    <svg className="h-4 w-4 shrink-0" viewBox="0 0 24 24" aria-hidden="true">
      <circle cx="12" cy="12" r="10" fill="#1877F2" />
      <path
        fill="#ffffff"
        d="M13.5 19v-6.2h2.1l.3-2.4h-2.4V8.8c0-.7.2-1.2 1.2-1.2h1.3V5.4c-.2 0-1-.1-1.9-.1-1.9 0-3.2 1.2-3.2 3.3v1.8H8.8v2.4h2.1V19h2.6z"
      />
    </svg>
  );
}

function useSocialSignIn(
  busy: boolean,
  setBusy: React.Dispatch<React.SetStateAction<boolean>>
) {
  const [providers, setProviders] = useState({ googleEnabled: false, facebookEnabled: false });

  useEffect(() => {
    let active = true;
    let timer: number | undefined;
    const loadProviders = () => {
      api
        .get<{ googleEnabled: boolean; facebookEnabled?: boolean }>('/auth/providers')
        .then((res) => {
          if (active) {
            setProviders({
              googleEnabled: Boolean(res.data?.googleEnabled),
              facebookEnabled: Boolean(res.data?.facebookEnabled),
            });
          }
        })
        .catch((err) => {
          if (active && isTransientWakeError(err)) {
            timer = window.setTimeout(loadProviders, 5000);
          }
        });
    };
    loadProviders();
    return () => {
      active = false;
      if (timer !== undefined) window.clearTimeout(timer);
    };
  }, []);

  const startSocialLogin = async (provider: 'google' | 'facebook') => {
    if (busy) return;
    if (provider === 'google' && !providers.googleEnabled) {
      toast.info('Google Sign-In requires GOOGLE_CLIENT_ID and GOOGLE_CLIENT_SECRET on the backend.');
      return;
    }
    if (provider === 'facebook' && !providers.facebookEnabled) {
      toast.info('Facebook Login requires FACEBOOK_APP_ID and FACEBOOK_APP_SECRET on the backend.');
      return;
    }
    setBusy(true);
    try {
      const res = await api.get<{ authorizationUrl: string }>(`/auth/${provider}/url`);
      window.location.href = res.data.authorizationUrl;
    } catch (err) {
      toast.error(getErrorMessage(err));
      setBusy(false);
    }
  };

  return { providers, startSocialLogin };
}

function SocialAndDemoActions({
  busy,
  onSocial,
  onDemo,
  demoLabel,
}: {
  busy: boolean;
  onSocial: (provider: 'google' | 'facebook') => void;
  onDemo: () => void;
  demoLabel: string;
}) {
  return (
    <>
      <div className="my-4 flex items-center gap-3">
        <div className="h-px flex-1 bg-zinc-200 dark:bg-zinc-800" />
        <span className="text-[11px] uppercase tracking-wider text-zinc-400">or continue with</span>
        <div className="h-px flex-1 bg-zinc-200 dark:bg-zinc-800" />
      </div>

      <div className="space-y-2.5">
        <div className="grid grid-cols-2 gap-2.5">
          <Button
            type="button"
            variant="outline"
            className="h-9 w-full justify-center gap-2 text-xs font-medium"
            onClick={() => onSocial('google')}
            disabled={busy}
          >
            <GoogleMark />
            <span>Google</span>
          </Button>
          <Button
            type="button"
            variant="outline"
            className="h-9 w-full justify-center gap-2 text-xs font-medium"
            onClick={() => onSocial('facebook')}
            disabled={busy}
          >
            <FacebookMark />
            <span>Facebook</span>
          </Button>
        </div>
        <Button type="button" variant="outline" className="h-9 w-full justify-center gap-2 text-xs font-medium" onClick={onDemo} disabled={busy}>
          <FlaskConical className="h-4 w-4 text-amber-600" />
          <span>{demoLabel}</span>
        </Button>
      </div>
    </>
  );
}

export function LoginPage() {
  const { login, loginDemo, loginWithGoogleCode } = useAuth();
  const navigate = useNavigate();
  const [searchParams, setSearchParams] = useSearchParams();
  const [busy, setBusy] = useState(false);
  const handledGoogleRef = useRef<string | null>(null);
  const { startSocialLogin } = useSocialSignIn(busy, setBusy);

  useEffect(() => {
    const code = searchParams.get('google_code');
    const googleError = searchParams.get('google_error');
    if (googleError) {
      toast.error(googleError);
      setSearchParams({}, { replace: true });
      return;
    }
    if (code && handledGoogleRef.current !== code) {
      handledGoogleRef.current = code;
      setBusy(true);
      loginWithGoogleCode(code)
        .then(() => {
          toast.success('Signed in with Google');
          navigate('/', { replace: true });
        })
        .catch((err) => {
          toast.error(getErrorMessage(err));
          setSearchParams({}, { replace: true });
        })
        .finally(() => {
          setBusy(false);
        });
    }
  }, [searchParams, setSearchParams, loginWithGoogleCode, navigate]);

  const form = useForm<z.infer<typeof loginSchema>>({
    resolver: zodResolver(loginSchema),
    defaultValues: { email: '', password: '' },
  });

  const onSubmit = async (vals: z.infer<typeof loginSchema>) => {
    setBusy(true);
    try {
      await login(vals.email, vals.password);
      toast.success('Welcome back to Jobolio');
      navigate('/');
    } catch (err) {
      toast.error(getErrorMessage(err));
    } finally {
      setBusy(false);
    }
  };

  const handleDemo = async () => {
    setBusy(true);
    try {
      await loginDemo();
      toast.success('Signed into isolated Demo Mode workspace');
      navigate('/');
    } catch (err) {
      toast.error(getErrorMessage(err));
    } finally {
      setBusy(false);
    }
  };

  return (
    <AuthFrame title="Sign in to Jobolio" subtitle="Manage your applications, email intelligence, and interviews in one place.">
      <form onSubmit={form.handleSubmit(onSubmit)} className="space-y-3.5">
        <div>
          <label className="mb-1 block text-xs font-medium">Email</label>
          <Input type="email" placeholder="you@company.com" {...form.register('email')} />
          {form.formState.errors.email && <p className="mt-1 text-[11px] text-rose-500">{form.formState.errors.email.message}</p>}
        </div>
        <div>
          <div className="mb-1 flex items-center justify-between">
            <label className="text-xs font-medium">Password</label>
            <Link to="/forgot-password" className="text-xs text-indigo-600 hover:underline dark:text-indigo-400">
              Forgot password?
            </Link>
          </div>
          <Input type="password" placeholder="••••••••" {...form.register('password')} />
          {form.formState.errors.password && <p className="mt-1 text-[11px] text-rose-500">{form.formState.errors.password.message}</p>}
        </div>
        <Button type="submit" className="w-full" disabled={busy}>
          {busy ? 'Signing in...' : 'Sign in'}
          <ArrowRight className="h-4 w-4" />
        </Button>
      </form>

      <SocialAndDemoActions
        busy={busy}
        onSocial={startSocialLogin}
        onDemo={handleDemo}
        demoLabel="Launch Interactive Demo Workspace"
      />

      <p className="mt-4 text-center text-xs text-zinc-500">
        New to Jobolio?{' '}
        <Link to="/register" className="font-medium text-indigo-600 hover:underline dark:text-indigo-400">
          Create an account
        </Link>
      </p>
    </AuthFrame>
  );
}

export function RegisterPage() {
  const { register: registerUser, loginDemo } = useAuth();
  const navigate = useNavigate();
  const [busy, setBusy] = useState(false);
  const { startSocialLogin } = useSocialSignIn(busy, setBusy);

  const form = useForm<z.infer<typeof registerSchema>>({
    resolver: zodResolver(registerSchema),
    defaultValues: { fullName: '', email: '', password: '' },
  });

  const onSubmit = async (vals: z.infer<typeof registerSchema>) => {
    setBusy(true);
    try {
      await registerUser(vals.fullName, vals.email, vals.password);
      toast.success('Account created! Welcome to Jobolio.');
      navigate('/');
    } catch (err) {
      toast.error(getErrorMessage(err));
    } finally {
      setBusy(false);
    }
  };

  return (
    <AuthFrame title="Create your Jobolio account" subtitle="Start tracking every job application with AI email intelligence.">
      <form onSubmit={form.handleSubmit(onSubmit)} className="space-y-3.5">
        <div>
          <label className="mb-1 block text-xs font-medium">Full Name</label>
          <Input placeholder="Aarav Sharma" {...form.register('fullName')} />
          {form.formState.errors.fullName && <p className="mt-1 text-[11px] text-rose-500">{form.formState.errors.fullName.message}</p>}
        </div>
        <div>
          <label className="mb-1 block text-xs font-medium">Email</label>
          <Input type="email" placeholder="you@company.com" {...form.register('email')} />
          {form.formState.errors.email && <p className="mt-1 text-[11px] text-rose-500">{form.formState.errors.email.message}</p>}
        </div>
        <div>
          <label className="mb-1 block text-xs font-medium">Password (8+ characters)</label>
          <Input type="password" placeholder="At least 8 characters" {...form.register('password')} />
          {form.formState.errors.password && <p className="mt-1 text-[11px] text-rose-500">{form.formState.errors.password.message}</p>}
        </div>
        <Button type="submit" className="w-full" disabled={busy}>
          {busy ? 'Creating account...' : 'Create account'}
        </Button>
      </form>

      <SocialAndDemoActions
        busy={busy}
        onSocial={startSocialLogin}
        onDemo={async () => {
          setBusy(true);
          try {
            await loginDemo();
            navigate('/');
          } catch (err) {
            toast.error(getErrorMessage(err));
          } finally {
            setBusy(false);
          }
        }}
        demoLabel="Try Demo Mode First"
      />

      <p className="mt-4 text-center text-xs text-zinc-500">
        Already have an account?{' '}
        <Link to="/login" className="font-medium text-indigo-600 hover:underline dark:text-indigo-400">
          Sign in
        </Link>
      </p>
    </AuthFrame>
  );
}

export function ForgotPasswordPage() {
  const navigate = useNavigate();
  const [devToken, setDevToken] = useState<string | null>(null);
  const [step, setStep] = useState<'request' | 'reset'>('request');
  const [busy, setBusy] = useState(false);

  const forgotForm = useForm<z.infer<typeof forgotSchema>>({
    resolver: zodResolver(forgotSchema),
  });
  const resetForm = useForm<z.infer<typeof resetSchema>>({
    resolver: zodResolver(resetSchema),
  });

  const handleRequest = async (vals: z.infer<typeof forgotSchema>) => {
    setBusy(true);
    try {
      const res = await api.post<{ message: string; devResetToken?: string }>('/auth/forgot-password', vals);
      toast.success(res.data.message);
      if (res.data.devResetToken) {
        setDevToken(res.data.devResetToken);
        resetForm.setValue('token', res.data.devResetToken);
      }
      setStep('reset');
    } catch (err) {
      toast.error(getErrorMessage(err));
    } finally {
      setBusy(false);
    }
  };

  const handleReset = async (vals: z.infer<typeof resetSchema>) => {
    setBusy(true);
    try {
      await api.post('/auth/reset-password', vals);
      toast.success('Password reset successfully. Sign in with your new password.');
      navigate('/login');
    } catch (err) {
      toast.error(getErrorMessage(err));
    } finally {
      setBusy(false);
    }
  };

  return (
    <AuthFrame
      title={step === 'request' ? 'Reset your password' : 'Set a new password'}
      subtitle="Enter your email to generate a time-limited reset token."
    >
      {step === 'request' ? (
        <form onSubmit={forgotForm.handleSubmit(handleRequest)} className="space-y-3.5">
          <div>
            <label className="mb-1 block text-xs font-medium">Account Email</label>
            <Input type="email" placeholder="you@company.com" {...forgotForm.register('email')} />
          </div>
          <Button type="submit" className="w-full" disabled={busy}>
            <KeyRound className="h-4 w-4" />
            {busy ? 'Generating...' : 'Generate Reset Token'}
          </Button>
          <p className="text-center text-xs text-zinc-500">
            <Link to="/login" className="text-indigo-600 hover:underline">
              Back to Sign in
            </Link>
          </p>
        </form>
      ) : (
        <form onSubmit={resetForm.handleSubmit(handleReset)} className="space-y-3.5">
          {devToken && (
            <div className="rounded-lg border border-indigo-200 bg-indigo-50 p-3 text-xs text-indigo-900 dark:border-indigo-900 dark:bg-indigo-950/50 dark:text-indigo-200">
              <p className="font-semibold">Local Dev Mode (No SMTP configured)</p>
              <p className="mt-1 break-all font-mono text-[11px]">Token: {devToken}</p>
            </div>
          )}
          <div>
            <label className="mb-1 block text-xs font-medium">Reset Token</label>
            <Input {...resetForm.register('token')} />
          </div>
          <div>
            <label className="mb-1 block text-xs font-medium">New Password</label>
            <Input type="password" placeholder="At least 8 characters" {...resetForm.register('newPassword')} />
          </div>
          <Button type="submit" className="w-full" disabled={busy}>
            {busy ? 'Resetting...' : 'Reset Password'}
          </Button>
        </form>
      )}
    </AuthFrame>
  );
}
