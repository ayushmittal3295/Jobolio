import React, { useState } from 'react';
import { Link } from 'react-router-dom';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import {
  DndContext,
  PointerSensor,
  useDraggable,
  useDroppable,
  useSensor,
  useSensors,
  type DragEndEvent,
} from '@dnd-kit/core';
import { toast } from 'sonner';
import {
  Plus,
  Search,
  Table2,
  Kanban,
  List,
  ExternalLink,
  Pencil,
  Trash2,
  ChevronLeft,
  ChevronRight,
  Briefcase,
  GripVertical,
} from 'lucide-react';
import { api, getErrorMessage } from '@/lib/api';
import {
  APPLICATION_STATUSES,
  PRIORITY_COLORS,
  STATUS_COLORS,
  STATUS_LABELS,
  cn,
  formatDate,
  formatEnumLabel,
} from '@/lib/utils';
import { Button } from '@/components/ui/button';
import { Card, CardContent } from '@/components/ui/card';
import { Input, SelectInput } from '@/components/ui/input';
import { Badge } from '@/components/ui/badge';
import { EmptyState, Skeleton } from '@/components/ui/feedback';
import { ApplicationFormModal } from '@/components/applications/ApplicationFormModal';
import type { Application, PageResponse, Resume } from '@/types';

function KanbanCard({ app, onEdit }: { app: Application; onEdit: (a: Application) => void }) {
  const { attributes, listeners, setNodeRef, transform, isDragging } = useDraggable({
    id: `app-${app.id}`,
    data: { app },
  });

  const style = transform
    ? { transform: `translate3d(${transform.x}px, ${transform.y}px, 0)` }
    : undefined;

  return (
    <div
      ref={setNodeRef}
      style={style}
      className={cn(
        'group rounded-lg border border-zinc-200/90 bg-white p-3 shadow-xs transition-shadow hover:shadow-sm dark:border-zinc-800 dark:bg-zinc-900',
        isDragging && 'opacity-70 shadow-lg ring-2 ring-indigo-500/40 z-30'
      )}
    >
      <div className="flex items-start justify-between gap-2">
        <Link to={`/applications/${app.id}`} className="min-w-0 flex-1">
          <p className="truncate text-xs font-semibold text-zinc-900 hover:text-indigo-600 dark:text-zinc-100 dark:hover:text-indigo-400">
            {app.companyName}
          </p>
          <p className="mt-0.5 truncate text-xs text-zinc-600 dark:text-zinc-400">{app.jobTitle}</p>
        </Link>
        <button
          {...listeners}
          {...attributes}
          className="cursor-grab rounded p-1 text-zinc-400 hover:bg-zinc-100 hover:text-zinc-600 active:cursor-grabbing dark:hover:bg-zinc-800"
          title="Drag to change status"
        >
          <GripVertical className="h-3.5 w-3.5" />
        </button>
      </div>

      <div className="mt-2.5 flex flex-wrap items-center gap-1.5">
        <span className={cn('rounded px-1.5 py-0.5 text-[10px] font-medium', PRIORITY_COLORS[app.priority] || PRIORITY_COLORS.MEDIUM)}>
          {formatEnumLabel(app.priority)}
        </span>
        <Badge variant="outline" className="text-[10px]">
          {app.jobSource}
        </Badge>
      </div>

      <div className="mt-2.5 flex items-center justify-between text-[11px] text-zinc-400">
        <span>{app.dateApplied ? formatDate(app.dateApplied) : 'Draft'}</span>
        <button
          onClick={() => onEdit(app)}
          className="opacity-0 transition-opacity group-hover:opacity-100 hover:text-zinc-700 dark:hover:text-zinc-200"
          title="Edit"
        >
          <Pencil className="h-3 w-3" />
        </button>
      </div>
    </div>
  );
}

function KanbanColumn({
  status,
  apps,
  onEdit,
}: {
  status: string;
  apps: Application[];
  onEdit: (a: Application) => void;
}) {
  const { setNodeRef, isOver } = useDroppable({ id: status });

  return (
    <div
      ref={setNodeRef}
      className={cn(
        'flex w-68 shrink-0 flex-col rounded-xl border border-zinc-200/80 bg-zinc-50/80 p-2.5 transition-colors dark:border-zinc-800/80 dark:bg-zinc-900/40',
        isOver && 'border-indigo-400 bg-indigo-50/40 dark:border-indigo-700 dark:bg-indigo-950/20'
      )}
    >
      <div className="mb-2.5 flex items-center justify-between px-1">
        <span className="text-xs font-semibold text-zinc-800 dark:text-zinc-200">{STATUS_LABELS[status]}</span>
        <span className="rounded-full bg-zinc-200/80 px-2 py-0.5 font-mono text-[10px] font-semibold text-zinc-700 dark:bg-zinc-800 dark:text-zinc-300">
          {apps.length}
        </span>
      </div>
      <div className="space-y-2 min-h-[120px]">
        {apps.map((app) => (
          <KanbanCard key={app.id} app={app} onEdit={onEdit} />
        ))}
      </div>
    </div>
  );
}

export function ApplicationsPage() {
  const queryClient = useQueryClient();
  const [view, setView] = useState<'table' | 'kanban' | 'list'>('table');
  const [q, setQ] = useState('');
  const [status, setStatus] = useState('ALL');
  const [jobSource, setJobSource] = useState('ALL');
  const [workMode, setWorkMode] = useState('ALL');
  const [priority, setPriority] = useState('ALL');
  const [sortBy, setSortBy] = useState('updatedAt');
  const [sortDir, setSortDir] = useState('desc');
  const [page, setPage] = useState(0);

  const [modalOpen, setModalOpen] = useState(false);
  const [editing, setEditing] = useState<Application | null>(null);

  const sensors = useSensors(useSensor(PointerSensor, { activationConstraint: { distance: 6 } }));

  const { data, isLoading } = useQuery({
    queryKey: ['applications', view, q, status, jobSource, workMode, priority, sortBy, sortDir, page],
    queryFn: async () =>
      (
        await api.get<PageResponse<Application>>('/applications', {
          params: {
            q: q || undefined,
            status: view === 'kanban' ? 'ALL' : status,
            jobSource,
            workMode,
            priority,
            sortBy,
            sortDir,
            page: view === 'kanban' ? 0 : page,
            size: view === 'kanban' ? 100 : 12,
          },
        })
      ).data,
  });

  const { data: resumes = [] } = useQuery({
    queryKey: ['resumes'],
    queryFn: async () => (await api.get<Resume[]>('/resumes')).data,
  });

  const handleStatusChange = async (appId: number, nextStatus: string) => {
    try {
      await api.patch(`/applications/${appId}/status`, { status: nextStatus });
      toast.success(`Moved to ${STATUS_LABELS[nextStatus]}`);
      queryClient.invalidateQueries({ queryKey: ['applications'] });
      queryClient.invalidateQueries({ queryKey: ['dashboard'] });
      queryClient.invalidateQueries({ queryKey: ['analytics'] });
    } catch (err) {
      toast.error(getErrorMessage(err));
    }
  };

  const handleDelete = async (app: Application) => {
    if (!window.confirm(`Delete application for ${app.companyName} — ${app.jobTitle}?`)) return;
    try {
      await api.delete(`/applications/${app.id}`);
      toast.success('Application deleted');
      queryClient.invalidateQueries({ queryKey: ['applications'] });
      queryClient.invalidateQueries({ queryKey: ['dashboard'] });
      queryClient.invalidateQueries({ queryKey: ['analytics'] });
    } catch (err) {
      toast.error(getErrorMessage(err));
    }
  };

  const handleDragEnd = (event: DragEndEvent) => {
    const { active, over } = event;
    if (!over) return;
    const app = active.data.current?.app as Application | undefined;
    const nextStatus = String(over.id);
    if (app && APPLICATION_STATUSES.includes(nextStatus as never) && app.status !== nextStatus) {
      handleStatusChange(app.id, nextStatus);
    }
  };

  const items = data?.items || [];

  return (
    <div className="space-y-5">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <h1 className="text-xl font-semibold tracking-tight">Applications</h1>
          <p className="text-xs text-zinc-500 dark:text-zinc-400">
            Track, filter, and drag-and-drop applications across every hiring stage.
          </p>
        </div>

        <div className="flex items-center gap-2">
          <div className="flex rounded-lg border border-zinc-200 bg-white p-0.5 dark:border-zinc-800 dark:bg-zinc-900">
            {[
              { id: 'table', icon: Table2, label: 'Table' },
              { id: 'kanban', icon: Kanban, label: 'Kanban' },
              { id: 'list', icon: List, label: 'List' },
            ].map((tab) => {
              const Icon = tab.icon;
              return (
                <button
                  key={tab.id}
                  onClick={() => setView(tab.id as 'table' | 'kanban' | 'list')}
                  className={cn(
                    'flex items-center gap-1.5 rounded-md px-2.5 py-1 text-xs font-medium transition-colors',
                    view === tab.id
                      ? 'bg-indigo-600 text-white'
                      : 'text-zinc-600 hover:text-zinc-900 dark:text-zinc-400 dark:hover:text-zinc-100'
                  )}
                >
                  <Icon className="h-3.5 w-3.5" />
                  <span className="hidden sm:inline">{tab.label}</span>
                </button>
              );
            })}
          </div>

          <Button
            size="sm"
            onClick={() => {
              setEditing(null);
              setModalOpen(true);
            }}
          >
            <Plus className="h-3.5 w-3.5" />
            Add Application
          </Button>
        </div>
      </div>

      {/* Filters Bar */}
      <Card>
        <CardContent className="grid grid-cols-1 gap-2.5 p-3.5 sm:grid-cols-2 lg:grid-cols-6">
          <div className="relative lg:col-span-2">
            <Search className="absolute left-3 top-2.5 h-4 w-4 text-zinc-400" />
            <Input
              value={q}
              onChange={(e) => {
                setQ(e.target.value);
                setPage(0);
              }}
              placeholder="Search company, title, location, recruiter..."
              className="pl-9"
            />
          </div>
          {view !== 'kanban' && (
            <SelectInput
              value={status}
              onChange={(e) => {
                setStatus(e.target.value);
                setPage(0);
              }}
            >
              <option value="ALL">All Statuses</option>
              {APPLICATION_STATUSES.map((s) => (
                <option key={s} value={s}>
                  {STATUS_LABELS[s]}
                </option>
              ))}
            </SelectInput>
          )}
          <SelectInput
            value={jobSource}
            onChange={(e) => {
              setJobSource(e.target.value);
              setPage(0);
            }}
          >
            <option value="ALL">All Sources</option>
            <option value="LinkedIn">LinkedIn</option>
            <option value="Naukri">Naukri</option>
            <option value="Indeed">Indeed</option>
            <option value="Company Career Page">Company Career Page</option>
            <option value="Referral">Referral</option>
          </SelectInput>
          <SelectInput
            value={priority}
            onChange={(e) => {
              setPriority(e.target.value);
              setPage(0);
            }}
          >
            <option value="ALL">All Priorities</option>
            <option value="URGENT">Urgent</option>
            <option value="HIGH">High</option>
            <option value="MEDIUM">Medium</option>
            <option value="LOW">Low</option>
          </SelectInput>
          <SelectInput
            value={`${sortBy}:${sortDir}`}
            onChange={(e) => {
              const [sb, sd] = e.target.value.split(':');
              setSortBy(sb);
              setSortDir(sd);
            }}
          >
            <option value="updatedAt:desc">Recently Updated</option>
            <option value="dateApplied:desc">Date Applied (Newest)</option>
            <option value="dateApplied:asc">Date Applied (Oldest)</option>
            <option value="companyName:asc">Company (A–Z)</option>
          </SelectInput>
        </CardContent>
      </Card>

      {isLoading ? (
        <Skeleton className="h-80" />
      ) : items.length === 0 ? (
        <EmptyState
          icon={Briefcase}
          title="No matching applications"
          description="Add your first job application or adjust your active filters."
          action={
            <Button
              size="sm"
              onClick={() => {
                setEditing(null);
                setModalOpen(true);
              }}
            >
              <Plus className="h-3.5 w-3.5" />
              Add Application
            </Button>
          }
        />
      ) : view === 'kanban' ? (
        <DndContext sensors={sensors} onDragEnd={handleDragEnd}>
          <div className="flex gap-3 overflow-x-auto pb-4">
            {APPLICATION_STATUSES.map((colStatus) => (
              <KanbanColumn
                key={colStatus}
                status={colStatus}
                apps={items.filter((a) => a.status === colStatus)}
                onEdit={(a) => {
                  setEditing(a);
                  setModalOpen(true);
                }}
              />
            ))}
          </div>
        </DndContext>
      ) : view === 'list' ? (
        <div className="space-y-2.5">
          {items.map((app) => (
            <Card key={app.id} className="transition-colors hover:border-zinc-300 dark:hover:border-zinc-700">
              <CardContent className="flex flex-wrap items-center justify-between gap-4 p-4">
                <div className="min-w-0 flex-1">
                  <div className="flex flex-wrap items-center gap-2">
                    <Link
                      to={`/applications/${app.id}`}
                      className="text-sm font-semibold text-zinc-900 hover:text-indigo-600 dark:text-zinc-100 dark:hover:text-indigo-400"
                    >
                      {app.companyName}
                    </Link>
                    <span className="text-zinc-300 dark:text-zinc-700">·</span>
                    <span className="text-sm text-zinc-700 dark:text-zinc-300">{app.jobTitle}</span>
                    {app.tags?.map((t) => (
                      <Badge key={t.id} variant="outline">
                        {t.name}
                      </Badge>
                    ))}
                  </div>
                  <div className="mt-1 flex flex-wrap items-center gap-3 text-xs text-zinc-500">
                    <span>{app.jobSource}</span>
                    {app.location && <span>{app.location}</span>}
                    <span>{formatEnumLabel(app.workMode)}</span>
                    {app.salaryRange && <span className="font-mono">{app.salaryRange}</span>}
                    <span>Applied: {formatDate(app.dateApplied)}</span>
                  </div>
                </div>
                <div className="flex items-center gap-2">
                  <SelectInput
                    value={app.status}
                    onChange={(e) => handleStatusChange(app.id, e.target.value)}
                    className="h-8 w-44 text-xs"
                  >
                    {APPLICATION_STATUSES.map((s) => (
                      <option key={s} value={s}>
                        {STATUS_LABELS[s]}
                      </option>
                    ))}
                  </SelectInput>
                  <Button
                    size="icon"
                    variant="ghost"
                    onClick={() => {
                      setEditing(app);
                      setModalOpen(true);
                    }}
                  >
                    <Pencil className="h-3.5 w-3.5" />
                  </Button>
                  <Button size="icon" variant="ghost" onClick={() => handleDelete(app)}>
                    <Trash2 className="h-3.5 w-3.5 text-rose-500" />
                  </Button>
                </div>
              </CardContent>
            </Card>
          ))}
        </div>
      ) : (
        <Card>
          <div className="overflow-x-auto">
            <table className="w-full text-left text-xs">
              <thead className="border-b border-zinc-200 bg-zinc-50/70 text-[11px] font-semibold uppercase tracking-wider text-zinc-500 dark:border-zinc-800 dark:bg-zinc-900/50">
                <tr>
                  <th className="px-4 py-3">Company & Role</th>
                  <th className="px-4 py-3">Status</th>
                  <th className="px-4 py-3">Source</th>
                  <th className="px-4 py-3">Location / Mode</th>
                  <th className="px-4 py-3">Priority</th>
                  <th className="px-4 py-3">Applied</th>
                  <th className="px-4 py-3 text-right">Actions</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-zinc-100 dark:divide-zinc-800/70">
                {items.map((app) => (
                  <tr key={app.id} className="hover:bg-zinc-50/70 dark:hover:bg-zinc-900/40">
                    <td className="px-4 py-3">
                      <Link to={`/applications/${app.id}`} className="group block">
                        <span className="font-semibold text-zinc-900 group-hover:text-indigo-600 dark:text-zinc-100 dark:group-hover:text-indigo-400">
                          {app.companyName}
                        </span>
                        <p className="text-zinc-500">{app.jobTitle}</p>
                      </Link>
                    </td>
                    <td className="px-4 py-3">
                      <select
                        value={app.status}
                        onChange={(e) => handleStatusChange(app.id, e.target.value)}
                        className={cn(
                          'rounded-md border px-2 py-1 text-[11px] font-medium outline-none',
                          STATUS_COLORS[app.status] || STATUS_COLORS.APPLIED
                        )}
                      >
                        {APPLICATION_STATUSES.map((s) => (
                          <option key={s} value={s} className="bg-white text-zinc-900 dark:bg-zinc-900 dark:text-zinc-100">
                            {STATUS_LABELS[s]}
                          </option>
                        ))}
                      </select>
                    </td>
                    <td className="px-4 py-3 text-zinc-600 dark:text-zinc-400">{app.jobSource}</td>
                    <td className="px-4 py-3">
                      <div className="text-zinc-700 dark:text-zinc-300">{app.location || '—'}</div>
                      <div className="text-[11px] text-zinc-400">{formatEnumLabel(app.workMode)}</div>
                    </td>
                    <td className="px-4 py-3">
                      <span className={cn('rounded px-2 py-0.5 text-[11px] font-medium', PRIORITY_COLORS[app.priority])}>
                        {formatEnumLabel(app.priority)}
                      </span>
                    </td>
                    <td className="px-4 py-3 font-mono text-zinc-500">{formatDate(app.dateApplied)}</td>
                    <td className="px-4 py-3 text-right">
                      <div className="inline-flex items-center gap-1">
                        {app.jobPostingUrl && (
                          <a
                            href={app.jobPostingUrl}
                            target="_blank"
                            rel="noreferrer"
                            className="rounded p-1.5 text-zinc-400 hover:bg-zinc-100 hover:text-zinc-700 dark:hover:bg-zinc-800"
                            title="Open posting"
                          >
                            <ExternalLink className="h-3.5 w-3.5" />
                          </a>
                        )}
                        <button
                          onClick={() => {
                            setEditing(app);
                            setModalOpen(true);
                          }}
                          className="rounded p-1.5 text-zinc-400 hover:bg-zinc-100 hover:text-zinc-700 dark:hover:bg-zinc-800"
                          title="Edit"
                        >
                          <Pencil className="h-3.5 w-3.5" />
                        </button>
                        <button
                          onClick={() => handleDelete(app)}
                          className="rounded p-1.5 text-zinc-400 hover:bg-rose-50 hover:text-rose-600 dark:hover:bg-rose-950/40"
                          title="Delete"
                        >
                          <Trash2 className="h-3.5 w-3.5" />
                        </button>
                      </div>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </Card>
      )}

      {/* Pagination */}
      {view !== 'kanban' && data && data.totalPages > 1 && (
        <div className="flex items-center justify-between text-xs text-zinc-500">
          <span>
            Showing page {data.page + 1} of {data.totalPages} ({data.totalElements} total)
          </span>
          <div className="flex items-center gap-1.5">
            <Button size="sm" variant="outline" disabled={page === 0} onClick={() => setPage((p) => p - 1)}>
              <ChevronLeft className="h-3.5 w-3.5" /> Prev
            </Button>
            <Button size="sm" variant="outline" disabled={data.last} onClick={() => setPage((p) => p + 1)}>
              Next <ChevronRight className="h-3.5 w-3.5" />
            </Button>
          </div>
        </div>
      )}

      <ApplicationFormModal open={modalOpen} onOpenChange={setModalOpen} editing={editing} resumes={resumes} />
    </div>
  );
}
