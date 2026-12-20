import React, { useEffect, useState } from 'react';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { toast } from 'sonner';
import { Sparkles, Send, Plus, Trash2, MessageSquare } from 'lucide-react';
import { api, getErrorMessage } from '@/lib/api';
import { cn, formatRelativeTime } from '@/lib/utils';
import { Button } from '@/components/ui/button';
import { Card } from '@/components/ui/card';
import { Input } from '@/components/ui/input';
import { Badge } from '@/components/ui/badge';

interface Conversation {
  id: number;
  title: string;
  updatedAt: string;
}

interface Message {
  id: number;
  conversationId: number;
  role: 'user' | 'assistant';
  content: string;
  createdAt: string;
}

function renderInlineMarkdown(text: string): React.ReactNode[] {
  const tokens = text.split(/(\*\*[^*]+\*\*|`[^`]+`|_[^_]+_)/g);
  return tokens.map((tok, i) => {
    if (tok.startsWith('**') && tok.endsWith('**')) {
      return <strong key={i} className="font-semibold text-zinc-900 dark:text-zinc-50">{tok.slice(2, -2)}</strong>;
    }
    if (tok.startsWith('`') && tok.endsWith('`')) {
      return <code key={i} className="rounded bg-zinc-200/70 px-1 py-0.5 font-mono text-[11px] dark:bg-zinc-800">{tok.slice(1, -1)}</code>;
    }
    if (tok.startsWith('_') && tok.endsWith('_') && tok.length > 2) {
      return <em key={i} className="italic text-zinc-500 dark:text-zinc-400">{tok.slice(1, -1)}</em>;
    }
    return <React.Fragment key={i}>{tok}</React.Fragment>;
  });
}

function MarkdownBlock({ content }: { content: string }) {
  const lines = content.split(/\r?\n/);
  return (
    <div className="space-y-1.5">
      {lines.map((line, idx) => {
        const trimmed = line.trim();
        if (!trimmed) return <div key={idx} className="h-1" />;
        if (trimmed.startsWith('### ')) {
          return <h4 key={idx} className="pt-1 text-sm font-semibold text-zinc-900 dark:text-zinc-100">{renderInlineMarkdown(trimmed.slice(4))}</h4>;
        }
        if (trimmed.startsWith('## ')) {
          return <h3 key={idx} className="pt-1 text-sm font-bold text-zinc-900 dark:text-zinc-100">{renderInlineMarkdown(trimmed.slice(3))}</h3>;
        }
        if (trimmed.startsWith('> ')) {
          return <blockquote key={idx} className="border-l-2 border-indigo-400 pl-3 text-zinc-600 dark:text-zinc-300">{renderInlineMarkdown(trimmed.slice(2))}</blockquote>;
        }
        if (/^[-*]\s+/.test(trimmed)) {
          return (
            <div key={idx} className="flex gap-2 pl-1">
              <span className="text-indigo-500">•</span>
              <span>{renderInlineMarkdown(trimmed.replace(/^[-*]\s+/, ''))}</span>
            </div>
          );
        }
        if (/^\d+\.\s+/.test(trimmed)) {
          const num = trimmed.match(/^(\d+\.)\s+/)?.[1];
          return (
            <div key={idx} className="flex gap-2 pl-1">
              <span className="font-mono font-semibold text-indigo-600 dark:text-indigo-400">{num}</span>
              <span>{renderInlineMarkdown(trimmed.replace(/^\d+\.\s+/, ''))}</span>
            </div>
          );
        }
        return <p key={idx}>{renderInlineMarkdown(line)}</p>;
      })}
    </div>
  );
}

export function CareerAssistantPage() {
  const queryClient = useQueryClient();
  const [activeConvId, setActiveConvId] = useState<number | null>(null);
  const [input, setInput] = useState('');
  const [includeContext, setIncludeContext] = useState(true);
  const [sending, setSending] = useState(false);

  const { data: status } = useQuery({
    queryKey: ['assistant-status'],
    queryFn: async () =>
      (await api.get<{ geminiConfigured: boolean; model: string; suggestedPrompts: string[] }>('/assistant/status')).data,
  });

  const { data: conversations = [] } = useQuery({
    queryKey: ['assistant-convs'],
    queryFn: async () => (await api.get<Conversation[]>('/assistant/conversations')).data,
  });

  useEffect(() => {
    if (!activeConvId && conversations.length > 0) {
      setActiveConvId(conversations[0].id);
    }
  }, [conversations, activeConvId]);

  const { data: messages = [] } = useQuery({
    queryKey: ['assistant-msgs', activeConvId],
    queryFn: async () => (await api.get<Message[]>(`/assistant/conversations/${activeConvId}/messages`)).data,
    enabled: activeConvId != null,
  });

  const sendMessage = async (textToSend?: string) => {
    const content = (textToSend ?? input).trim();
    if (!content || sending) return;
    setSending(true);
    if (!textToSend) setInput('');
    try {
      const res = await api.post<{ conversation: Conversation }>('/assistant/chat', {
        conversationId: activeConvId,
        message: content,
        includeWorkspaceContext: includeContext,
      });
      setActiveConvId(res.data.conversation.id);
      queryClient.invalidateQueries({ queryKey: ['assistant-convs'] });
      queryClient.invalidateQueries({ queryKey: ['assistant-msgs', res.data.conversation.id] });
    } catch (err) {
      toast.error(getErrorMessage(err));
    } finally {
      setSending(false);
    }
  };

  return (
    <div className="space-y-4">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <h1 className="text-xl font-semibold tracking-tight">Career Assistant</h1>
          <p className="text-xs text-zinc-500 dark:text-zinc-400">
            Context-aware job search coaching, interview prep, and recruiter communication drafting.
          </p>
        </div>
        <div className="flex items-center gap-3">
          <label className="flex items-center gap-2 text-xs text-zinc-600 dark:text-zinc-300">
            <input
              type="checkbox"
              checked={includeContext}
              onChange={(e) => setIncludeContext(e.target.checked)}
              className="rounded"
            />
            Share my Jobolio pipeline context
          </label>
          <Badge variant={status?.geminiConfigured ? 'success' : 'secondary'}>
            {status?.geminiConfigured ? `Gemini (${status.model})` : 'Local Jobolio Coach'}
          </Badge>
        </div>
      </div>

      <div className="grid grid-cols-1 gap-4 lg:grid-cols-4">
        {/* Conversation Sidebar */}
        <Card className="flex flex-col p-3 lg:h-[calc(100vh-12rem)]">
          <Button
            size="sm"
            variant="outline"
            className="mb-3 w-full"
            onClick={() => setActiveConvId(null)}
          >
            <Plus className="h-3.5 w-3.5" /> New Conversation
          </Button>
          <div className="flex-1 space-y-1 overflow-y-auto">
            {conversations.map((c) => (
              <div
                key={c.id}
                className={cn(
                  'group flex items-center justify-between rounded-lg px-2.5 py-2 text-xs transition-colors',
                  activeConvId === c.id
                    ? 'bg-indigo-50 text-indigo-700 dark:bg-indigo-950/60 dark:text-indigo-300'
                    : 'text-zinc-600 hover:bg-zinc-100 dark:text-zinc-400 dark:hover:bg-zinc-800/60'
                )}
              >
                <button
                  onClick={() => setActiveConvId(c.id)}
                  className="flex min-w-0 flex-1 items-center gap-2 text-left"
                >
                  <MessageSquare className="h-3.5 w-3.5 shrink-0" />
                  <div className="min-w-0">
                    <p className="truncate font-medium">{c.title}</p>
                    <span className="text-[10px] opacity-70">{formatRelativeTime(c.updatedAt)}</span>
                  </div>
                </button>
                <button
                  onClick={async () => {
                    await api.delete(`/assistant/conversations/${c.id}`);
                    if (activeConvId === c.id) setActiveConvId(null);
                    queryClient.invalidateQueries({ queryKey: ['assistant-convs'] });
                  }}
                  className="opacity-0 group-hover:opacity-100 hover:text-rose-500"
                >
                  <Trash2 className="h-3.5 w-3.5" />
                </button>
              </div>
            ))}
          </div>
        </Card>

        {/* Chat Area */}
        <Card className="flex flex-col lg:col-span-3 lg:h-[calc(100vh-12rem)]">
          <div className="flex-1 space-y-4 overflow-y-auto p-5">
            {messages.length === 0 ? (
              <div className="flex h-full flex-col items-center justify-center text-center">
                <div className="mb-3 flex h-11 w-11 items-center justify-center rounded-xl bg-indigo-50 text-indigo-600 dark:bg-indigo-950/60 dark:text-indigo-400">
                  <Sparkles className="h-5 w-5" />
                </div>
                <h3 className="text-sm font-semibold">Ask Jobolio Career Assistant</h3>
                <p className="mt-1 max-w-md text-xs text-zinc-500">
                  Get tailored interview prep, follow-up templates, and pipeline prioritization grounded in your tracked applications.
                </p>
                <div className="mt-5 grid max-w-xl grid-cols-1 gap-2 sm:grid-cols-2">
                  {(status?.suggestedPrompts || []).map((prompt) => (
                    <button
                      key={prompt}
                      onClick={() => sendMessage(prompt)}
                      className="rounded-lg border border-zinc-200 bg-zinc-50/70 p-3 text-left text-xs text-zinc-700 transition-colors hover:border-indigo-300 hover:bg-indigo-50/40 dark:border-zinc-800 dark:bg-zinc-900/50 dark:text-zinc-300"
                    >
                      {prompt}
                    </button>
                  ))}
                </div>
              </div>
            ) : (
              messages.map((m) => (
                <div key={m.id} className={cn('flex', m.role === 'user' ? 'justify-end' : 'justify-start')}>
                  <div
                    className={cn(
                      'max-w-[85%] rounded-xl px-4 py-3 text-xs leading-relaxed',
                      m.role === 'user'
                        ? 'bg-indigo-600 text-white whitespace-pre-wrap'
                        : 'border border-zinc-200 bg-zinc-50 text-zinc-800 dark:border-zinc-800 dark:bg-zinc-900/70 dark:text-zinc-200'
                    )}
                  >
                    {m.role === 'user' ? m.content : <MarkdownBlock content={m.content} />}
                  </div>
                </div>
              ))
            )}
            {sending && (
              <div className="flex justify-start">
                <div className="rounded-xl border border-zinc-200 bg-zinc-50 px-4 py-2.5 text-xs text-zinc-500 dark:border-zinc-800 dark:bg-zinc-900">
                  Thinking...
                </div>
              </div>
            )}
          </div>

          <form
            onSubmit={(e) => {
              e.preventDefault();
              sendMessage();
            }}
            className="flex items-center gap-2 border-t border-zinc-200 p-3.5 dark:border-zinc-800"
          >
            <Input
              value={input}
              onChange={(e) => setInput(e.target.value)}
              placeholder="Ask about interview prep, follow-ups, resume bullets, or strategy..."
              disabled={sending}
            />
            <Button type="submit" disabled={sending || !input.trim()}>
              <Send className="h-3.5 w-3.5" /> Send
            </Button>
          </form>
        </Card>
      </div>
    </div>
  );
}
