import React, { useMemo, useState } from 'react';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { toast } from 'sonner';
import {
  ChevronLeft,
  ChevronRight,
  Plus,
  CheckCircle2,
  Circle,
  CalendarDays,
} from 'lucide-react';
import { api, getErrorMessage } from '@/lib/api';
import { cn, formatDate, formatEnumLabel } from '@/lib/utils';
import { Button } from '@/components/ui/button';
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from '@/components/ui/card';
import { Input, SelectInput } from '@/components/ui/input';
import { Badge } from '@/components/ui/badge';
import { Dialog, DialogContent, DialogHeader, DialogTitle } from '@/components/ui/dialog';
import { Skeleton } from '@/components/ui/feedback';
import type { CalendarEvent, ReminderItem } from '@/types';

export function CalendarPage() {
  const queryClient = useQueryClient();
  const [viewMode, setViewMode] = useState<'month' | 'week'>('month');
  const [cursorDate, setCursorDate] = useState(() => new Date());
  const [selectedDay, setSelectedDay] = useState<string>(() => new Date().toISOString().slice(0, 10));

  const [remOpen, setRemOpen] = useState(false);
  const [remTitle, setRemTitle] = useState('');
  const [remType, setRemType] = useState('FOLLOW_UP');
  const [remDate, setRemDate] = useState(() => new Date().toISOString().slice(0, 10));

  const { data, isLoading } = useQuery({
    queryKey: ['calendar'],
    queryFn: async () =>
      (await api.get<{ googleCalendarEnabled: boolean; events: CalendarEvent[] }>('/calendar/events')).data,
  });

  const { data: reminders = [] } = useQuery({
    queryKey: ['reminders'],
    queryFn: async () => (await api.get<ReminderItem[]>('/notifications/reminders')).data,
  });

  const monthDays = useMemo(() => {
    const year = cursorDate.getFullYear();
    const month = cursorDate.getMonth();
    const firstDay = new Date(year, month, 1);
    const startOffset = firstDay.getDay();
    const daysInMonth = new Date(year, month + 1, 0).getDate();
    const cells: (Date | null)[] = [];
    for (let i = 0; i < startOffset; i++) cells.push(null);
    for (let d = 1; d <= daysInMonth; d++) cells.push(new Date(year, month, d));
    return cells;
  }, [cursorDate]);

  const weekDays = useMemo(() => {
    const start = new Date(cursorDate);
    start.setDate(start.getDate() - start.getDay());
    return Array.from({ length: 7 }, (_, i) => {
      const d = new Date(start);
      d.setDate(start.getDate() + i);
      return d;
    });
  }, [cursorDate]);

  const eventsByDate = useMemo(() => {
    const map: Record<string, CalendarEvent[]> = {};
    for (const ev of data?.events || []) {
      map[ev.date] = map[ev.date] || [];
      map[ev.date].push(ev);
    }
    return map;
  }, [data]);

  const createReminder = async (e: React.FormEvent) => {
    e.preventDefault();
    try {
      await api.post('/notifications/reminders', {
        title: remTitle,
        reminderType: remType,
        dueAt: new Date(`${remDate}T09:00:00Z`).toISOString(),
      });
      toast.success('Reminder added');
      setRemTitle('');
      setRemOpen(false);
      queryClient.invalidateQueries({ queryKey: ['calendar'] });
      queryClient.invalidateQueries({ queryKey: ['reminders'] });
      queryClient.invalidateQueries({ queryKey: ['dashboard'] });
    } catch (err) {
      toast.error(getErrorMessage(err));
    }
  };

  const toggleReminder = async (id: number) => {
    await api.patch(`/notifications/reminders/${id}/toggle`);
    queryClient.invalidateQueries({ queryKey: ['calendar'] });
    queryClient.invalidateQueries({ queryKey: ['reminders'] });
  };

  if (isLoading) return <Skeleton className="h-96" />;

  const monthTitle = cursorDate.toLocaleDateString(undefined, { month: 'long', year: 'numeric' });
  const selectedEvents = eventsByDate[selectedDay] || [];

  return (
    <div className="space-y-5">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <h1 className="text-xl font-semibold tracking-tight">Calendar</h1>
          <p className="text-xs text-zinc-500 dark:text-zinc-400">
            Unified Jobolio schedule for interviews, assessments, follow-ups, and deadlines.
          </p>
        </div>

        <div className="flex flex-wrap items-center gap-2">
          <Badge variant="outline">
            <CalendarDays className="h-3 w-3" />
            Google Calendar Sync: {data?.googleCalendarEnabled ? 'Enabled' : 'Modular (Optional)'}
          </Badge>
          <div className="flex rounded-lg border border-zinc-200 bg-white p-0.5 dark:border-zinc-800 dark:bg-zinc-900">
            <button
              onClick={() => setViewMode('month')}
              className={cn('rounded-md px-2.5 py-1 text-xs font-medium', viewMode === 'month' ? 'bg-indigo-600 text-white' : 'text-zinc-500')}
            >
              Month
            </button>
            <button
              onClick={() => setViewMode('week')}
              className={cn('rounded-md px-2.5 py-1 text-xs font-medium', viewMode === 'week' ? 'bg-indigo-600 text-white' : 'text-zinc-500')}
            >
              Week
            </button>
          </div>
          <Button size="sm" onClick={() => setRemOpen(true)}>
            <Plus className="h-3.5 w-3.5" /> Add Reminder
          </Button>
        </div>
      </div>

      <div className="grid grid-cols-1 gap-5 lg:grid-cols-3">
        <Card className="lg:col-span-2">
          <CardHeader className="flex flex-row items-center justify-between">
            <CardTitle>{monthTitle}</CardTitle>
            <div className="flex items-center gap-1">
              <Button
                size="icon"
                variant="outline"
                onClick={() => {
                  const d = new Date(cursorDate);
                  if (viewMode === 'month') d.setMonth(d.getMonth() - 1);
                  else d.setDate(d.getDate() - 7);
                  setCursorDate(d);
                }}
              >
                <ChevronLeft className="h-4 w-4" />
              </Button>
              <Button size="sm" variant="outline" onClick={() => setCursorDate(new Date())}>
                Today
              </Button>
              <Button
                size="icon"
                variant="outline"
                onClick={() => {
                  const d = new Date(cursorDate);
                  if (viewMode === 'month') d.setMonth(d.getMonth() + 1);
                  else d.setDate(d.getDate() + 7);
                  setCursorDate(d);
                }}
              >
                <ChevronRight className="h-4 w-4" />
              </Button>
            </div>
          </CardHeader>
          <CardContent>
            <div className="grid grid-cols-7 gap-1 text-center text-[11px] font-semibold text-zinc-400">
              {['Sun', 'Mon', 'Tue', 'Wed', 'Thu', 'Fri', 'Sat'].map((d) => (
                <div key={d} className="py-1">
                  {d}
                </div>
              ))}
            </div>
            <div className="grid grid-cols-7 gap-1">
              {(viewMode === 'month' ? monthDays : weekDays).map((day, idx) => {
                if (!day) {
                  return <div key={`empty-${idx}`} className="h-24 rounded-lg bg-zinc-50/40 dark:bg-zinc-900/20" />;
                }
                const iso = `${day.getFullYear()}-${String(day.getMonth() + 1).padStart(2, '0')}-${String(day.getDate()).padStart(2, '0')}`;
                const dayEvents = eventsByDate[iso] || [];
                const isSelected = selectedDay === iso;
                return (
                  <button
                    key={iso}
                    onClick={() => setSelectedDay(iso)}
                    className={cn(
                      'flex h-24 flex-col items-start overflow-hidden rounded-lg border p-1.5 text-left transition-colors',
                      isSelected
                        ? 'border-indigo-500 bg-indigo-50/40 dark:bg-indigo-950/30'
                        : 'border-zinc-200/70 hover:bg-zinc-50 dark:border-zinc-800/80 dark:hover:bg-zinc-900/40'
                    )}
                  >
                    <span className="font-mono text-[11px] font-semibold text-zinc-700 dark:text-zinc-300">{day.getDate()}</span>
                    <div className="mt-1 w-full space-y-1">
                      {dayEvents.slice(0, 2).map((ev) => (
                        <div
                          key={ev.id}
                          className={cn(
                            'truncate rounded px-1 py-0.5 text-[10px] font-medium',
                            ev.category === 'INTERVIEW'
                              ? 'bg-indigo-100 text-indigo-800 dark:bg-indigo-950 dark:text-indigo-200'
                              : 'bg-amber-100 text-amber-800 dark:bg-amber-950 dark:text-amber-200'
                          )}
                        >
                          {ev.title}
                        </div>
                      ))}
                      {dayEvents.length > 2 && <span className="text-[10px] text-zinc-400">+{dayEvents.length - 2} more</span>}
                    </div>
                  </button>
                );
              })}
            </div>
          </CardContent>
        </Card>

        {/* Day Details & Reminders */}
        <div className="space-y-4">
          <Card>
            <CardHeader>
              <CardTitle>Events on {formatDate(selectedDay)}</CardTitle>
              <CardDescription>{selectedEvents.length} scheduled item(s)</CardDescription>
            </CardHeader>
            <CardContent className="space-y-2.5 text-xs">
              {selectedEvents.length === 0 ? (
                <p className="text-zinc-400">No events on this date.</p>
              ) : (
                selectedEvents.map((ev) => (
                  <div key={ev.id} className="rounded-lg border border-zinc-100 p-2.5 dark:border-zinc-800">
                    <div className="flex items-center justify-between gap-2">
                      <Badge variant={ev.category === 'INTERVIEW' ? 'default' : 'warning'}>{formatEnumLabel(ev.category)}</Badge>
                      <span className="font-mono text-[10px] text-zinc-400">{ev.time || 'All day'}</span>
                    </div>
                    <p className="mt-1 font-semibold">{ev.title}</p>
                    {ev.subtitle && <p className="text-zinc-500">{ev.subtitle}</p>}
                  </div>
                ))
              )}
            </CardContent>
          </Card>

          <Card>
            <CardHeader>
              <CardTitle>Reminders & Deadlines</CardTitle>
            </CardHeader>
            <CardContent className="space-y-2 text-xs">
              {reminders.length === 0 ? (
                <p className="text-zinc-400">No reminders set.</p>
              ) : (
                reminders.map((r) => (
                  <button
                    key={r.id}
                    onClick={() => toggleReminder(r.id)}
                    className="flex w-full items-start gap-2 rounded-lg p-2 text-left hover:bg-zinc-50 dark:hover:bg-zinc-900/50"
                  >
                    {r.completed ? (
                      <CheckCircle2 className="mt-0.5 h-4 w-4 shrink-0 text-emerald-600" />
                    ) : (
                      <Circle className="mt-0.5 h-4 w-4 shrink-0 text-zinc-400" />
                    )}
                    <div className="min-w-0 flex-1">
                      <p className={cn('font-medium', r.completed && 'line-through text-zinc-400')}>{r.title}</p>
                      <span className="text-[10px] text-zinc-400">
                        {formatEnumLabel(r.reminderType)} · {formatDate(r.dueAt)}
                      </span>
                    </div>
                  </button>
                ))
              )}
            </CardContent>
          </Card>
        </div>
      </div>

      <Dialog open={remOpen} onOpenChange={setRemOpen}>
        <DialogContent>
          <DialogHeader>
            <DialogTitle>New Reminder</DialogTitle>
          </DialogHeader>
          <form onSubmit={createReminder} className="space-y-3">
            <Input value={remTitle} onChange={(e) => setRemTitle(e.target.value)} placeholder="Reminder title *" required />
            <div className="grid grid-cols-2 gap-3">
              <SelectInput value={remType} onChange={(e) => setRemType(e.target.value)}>
                <option value="FOLLOW_UP">Follow-up</option>
                <option value="ASSESSMENT">Assessment Deadline</option>
                <option value="DEADLINE">Application Deadline</option>
                <option value="INTERVIEW">Interview Prep</option>
              </SelectInput>
              <Input type="date" value={remDate} onChange={(e) => setRemDate(e.target.value)} required />
            </div>
            <div className="flex justify-end gap-2">
              <Button type="button" variant="outline" onClick={() => setRemOpen(false)}>
                Cancel
              </Button>
              <Button type="submit">Save Reminder</Button>
            </div>
          </form>
        </DialogContent>
      </Dialog>
    </div>
  );
}
