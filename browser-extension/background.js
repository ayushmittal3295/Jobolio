const DEFAULT_API_BASE = 'http://localhost:8080/api/v1';
const QUEUE_KEY = 'offlineCaptureQueue';
const HISTORY_KEY = 'recentSyncResults';
const QUEUE_ALARM = 'jobolio-sync-queue';
const BASE_BACKOFF_MS = 10_000;
const MAX_BACKOFF_MS = 300_000;
const TOKEN_REGEX = /[a-z0-9_]{2,}/g;

let activeFlushPromise = null;
let cachedMlModel = null;
let mlModelPromise = null;

async function getMlModel() {
  if (cachedMlModel) return cachedMlModel;
  if (!mlModelPromise) {
    mlModelPromise = fetch(chrome.runtime.getURL('job_security_model.json'))
      .then((res) => res.json())
      .then((data) => {
        cachedMlModel = data;
        return data;
      })
      .catch(() => null);
  }
  return mlModelPromise;
}

function sigmoid(z) {
  if (z > 30) return 1.0;
  if (z < -30) return 0.0;
  return 1.0 / (1.0 + Math.exp(-z));
}

async function scoreJobWithMl(payload) {
  const model = await getMlModel();
  if (!model || !model.features) {
    return {
      trustScore: 50,
      fraudProbabilityPercent: 50,
      riskLevel: 'MEDIUM',
      riskyTerms: [],
      safeTerms: [],
      summary: 'ML model not loaded yet; review carefully.',
    };
  }

  const text = `${payload?.title || ''} ${payload?.companyName || ''} ${payload?.description || ''}`
    .toLowerCase()
    .trim();
  const tokens = text.match(TOKEN_REGEX) || [];
  const vocab = model.features;
  const tf = new Map();

  for (let i = 0; i < tokens.length; i++) {
    const tok = tokens[i];
    if (vocab[tok]) {
      tf.set(tok, (tf.get(tok) || 0) + 1);
    }
    if (i + 1 < tokens.length) {
      const bg = `${tok} ${tokens[i + 1]}`;
      if (vocab[bg]) {
        tf.set(bg, (tf.get(bg) || 0) + 1);
      }
    }
  }

  let logit = model.intercept || 0;
  const positive = [];
  const negative = [];

  if (tf.size > 0) {
    let normSq = 0;
    const tfidfEntries = [];
    for (const [term, count] of tf.entries()) {
      const spec = vocab[term];
      const val = (1.0 + Math.log(count)) * spec.idf;
      normSq += val * val;
      tfidfEntries.push([term, val, spec.weight]);
    }
    const norm = normSq > 0 ? Math.sqrt(normSq) : 1.0;
    for (const [term, val, weight] of tfidfEntries) {
      const contrib = (val / norm) * weight;
      logit += contrib;
      if (contrib > 0.01) positive.push({ term, contrib });
      else if (contrib < -0.01) negative.push({ term, contrib });
    }
  }

  positive.sort((a, b) => b.contrib - a.contrib);
  negative.sort((a, b) => a.contrib - b.contrib);

  const fraudPercent = Math.max(0, Math.min(100, Math.round(sigmoid(logit) * 100)));
  const trustScore = 100 - fraudPercent;
  const riskLevel = trustScore >= 65 ? 'LOW' : trustScore >= 30 ? 'MEDIUM' : 'HIGH';
  const summary =
    riskLevel === 'LOW'
      ? `Pure-ML predicts standard legitimate job language (${trustScore}/100 trust).`
      : riskLevel === 'MEDIUM'
        ? tokens.length < 15
          ? 'Short snippet — open full job description for sharper ML prediction.'
          : `Mixed ML signals (${fraudPercent}% fraud probability); verify company details.`
        : `High fraud-language probability (${fraudPercent}%) predicted by Pure ML — blocked unless verified.`;

  return {
    trustScore,
    fraudProbabilityPercent: fraudPercent,
    riskLevel,
    riskyTerms: positive.slice(0, 5).map((x) => x.term),
    safeTerms: negative.slice(0, 4).map((x) => x.term),
    summary,
  };
}

function normalizeUrlForKey(rawUrl) {
  if (!rawUrl) return '';
  const trimmed = String(rawUrl).trim();
  try {
    const parsed = new URL(trimmed);
    const scheme = parsed.protocol.replace(/:$/, '').toLowerCase();
    const host = parsed.hostname.toLowerCase();
    const port = parsed.port ? `:${parsed.port}` : '';
    const path = parsed.pathname.replace(/\/+$/, '');
    const query = parsed.search || '';
    return `${scheme}://${host}${port}${path}${query}`;
  } catch {
    return trimmed.toLowerCase().replace(/\/+$/, '');
  }
}

async function sha256Hex(text) {
  const bytes = new TextEncoder().encode(text);
  const digest = await crypto.subtle.digest('SHA-256', bytes);
  return Array.from(new Uint8Array(digest))
    .map((b) => b.toString(16).padStart(2, '0'))
    .join('');
}

async function buildCaptureKey(jobUrl) {
  const normalized = normalizeUrlForKey(jobUrl);
  const hash = await sha256Hex(normalized);
  return `url:${hash}`;
}

function computeBackoffMs(attempts) {
  const exp = Math.min(5, Math.max(0, attempts - 1));
  return Math.min(MAX_BACKOFF_MS, BASE_BACKOFF_MS * Math.pow(2, exp));
}

async function getQueue() {
  const data = await chrome.storage.local.get([QUEUE_KEY]);
  return Array.isArray(data[QUEUE_KEY]) ? data[QUEUE_KEY] : [];
}

async function saveQueue(queue, authRequired = false) {
  await chrome.storage.local.set({ [QUEUE_KEY]: queue });
  await updateBadge(queue, authRequired);
  await scheduleNextAlarm(queue, authRequired);
}

async function recordSyncResult(entry) {
  const data = await chrome.storage.local.get([HISTORY_KEY]);
  const existing = Array.isArray(data[HISTORY_KEY]) ? data[HISTORY_KEY] : [];
  const next = [entry, ...existing.filter((item) => item.id !== entry.id)].slice(0, 5);
  await chrome.storage.local.set({ [HISTORY_KEY]: next });
}

async function updateBadge(queue, authRequired = false) {
  const pendingCount = queue.filter((item) => item.status !== 'FAILED').length;
  if (authRequired && pendingCount > 0) {
    await chrome.action.setBadgeText({ text: '!' });
    await chrome.action.setBadgeBackgroundColor({ color: '#dc2626' });
    return;
  }
  if (pendingCount > 0) {
    await chrome.action.setBadgeText({ text: String(pendingCount) });
    await chrome.action.setBadgeBackgroundColor({ color: '#d97706' });
    return;
  }
  await chrome.action.setBadgeText({ text: '' });
}

async function scheduleNextAlarm(queue, authRequired = false) {
  await chrome.alarms.clear(QUEUE_ALARM);
  if (authRequired) return;
  const retryable = queue.filter((item) => item.status !== 'FAILED');
  if (retryable.length === 0) return;

  const earliest = retryable.reduce(
    (min, item) => Math.min(min, item.nextRetryAt || Date.now() + BASE_BACKOFF_MS),
    Date.now() + BASE_BACKOFF_MS
  );
  const when = Math.max(Date.now() + 5_000, earliest);
  chrome.alarms.create(QUEUE_ALARM, { when });
}

async function sendCaptureRequest(idempotencyKey, payload, accessToken, apiBase) {
  const base = (apiBase || DEFAULT_API_BASE).replace(/\/+$/, '');
  try {
    const res = await fetch(`${base}/jobs/capture`, {
      method: 'POST',
      headers: {
        'Content-Type': 'application/json',
        Authorization: `Bearer ${accessToken}`,
        'X-Extension-Source': 'jobolio-chrome-extension-v1.2',
        'Idempotency-Key': idempotencyKey,
      },
      body: JSON.stringify({ ...payload, idempotencyKey }),
    });

    if (res.status === 401) {
      return { outcome: 'AUTH_REQUIRED', message: 'Session expired. Sign in to resume sync.' };
    }
    if (res.status >= 500) {
      return { outcome: 'RETRYABLE', message: `Server returned HTTP ${res.status}` };
    }

    let data = {};
    try {
      data = await res.json();
    } catch {
      data = {};
    }

    if (!res.ok) {
      return {
        outcome: 'PERMANENT_ERROR',
        message: data.message || `Rejected with HTTP ${res.status}`,
      };
    }

    return { outcome: 'SYNCED', data, deduplicated: Boolean(data.deduplicated) };
  } catch (err) {
    return {
      outcome: 'RETRYABLE',
      message: err?.message || 'Backend unreachable or offline',
    };
  }
}

async function upsertQueueItem(item) {
  const queue = await getQueue();
  const idx = queue.findIndex((existing) => existing.id === item.id);
  if (idx >= 0) {
    queue[idx] = { ...queue[idx], ...item };
  } else {
    queue.push(item);
  }
  await saveQueue(queue, false);
  return queue;
}

async function captureOrEnqueue(payload) {
  const scan = await scoreJobWithMl(payload);
  if (scan.riskLevel === 'HIGH' && !payload.forceSave) {
    return {
      status: 'BLOCKED_HIGH_RISK',
      securityScan: scan,
      message: `Job Trust Guard blocked capture (${scan.trustScore}/100 — High Risk). Check "Save anyway" to override.`,
    };
  }

  const auth = await chrome.storage.local.get(['accessToken', 'apiBase']);
  const idempotencyKey = await buildCaptureKey(payload.jobUrl);
  const now = Date.now();

  if (!auth.accessToken) {
    const queue = await upsertQueueItem({
      id: idempotencyKey,
      payload,
      attempts: 0,
      queuedAt: now,
      nextRetryAt: now + BASE_BACKOFF_MS,
      status: 'PENDING',
      lastError: 'Sign in required before syncing.',
    });
    await updateBadge(queue, true);
    return {
      status: 'AUTH_REQUIRED',
      idempotencyKey,
      queueLength: queue.length,
    };
  }

  const attempt = await sendCaptureRequest(idempotencyKey, payload, auth.accessToken, auth.apiBase);
  if (attempt.outcome === 'SYNCED') {
    const queue = (await getQueue()).filter((item) => item.id !== idempotencyKey);
    await saveQueue(queue, false);
    await recordSyncResult({
      id: idempotencyKey,
      title: payload.title,
      companyName: payload.companyName,
      deduplicated: attempt.deduplicated,
      syncedAt: Date.now(),
    });
    return {
      status: 'SYNCED',
      idempotencyKey,
      deduplicated: attempt.deduplicated,
      data: attempt.data,
      queueLength: queue.length,
    };
  }

  if (attempt.outcome === 'PERMANENT_ERROR') {
    return {
      status: 'ERROR',
      idempotencyKey,
      message: attempt.message,
    };
  }

  const nextRetryAt = now + computeBackoffMs(1);
  const queue = await upsertQueueItem({
    id: idempotencyKey,
    payload,
    attempts: 1,
    queuedAt: now,
    nextRetryAt,
    status: 'PENDING',
    lastError: attempt.message,
  });

  if (attempt.outcome === 'AUTH_REQUIRED') {
    await saveQueue(queue, true);
    return {
      status: 'AUTH_REQUIRED',
      idempotencyKey,
      queueLength: queue.length,
      message: attempt.message,
    };
  }

  return {
    status: 'QUEUED',
    idempotencyKey,
    queueLength: queue.length,
    nextRetryAt,
    message: attempt.message,
  };
}

async function flushQueue(forceAll = false) {
  if (activeFlushPromise) {
    return activeFlushPromise;
  }
  activeFlushPromise = runFlush(forceAll).finally(() => {
    activeFlushPromise = null;
  });
  return activeFlushPromise;
}

async function runFlush(forceAll) {
  const queue = await getQueue();
  if (queue.length === 0) {
    await updateBadge([], false);
    return { synced: 0, remaining: 0, authRequired: false };
  }

  const auth = await chrome.storage.local.get(['accessToken', 'apiBase']);
  if (!auth.accessToken) {
    await saveQueue(queue, true);
    return { synced: 0, remaining: queue.length, authRequired: true };
  }

  const now = Date.now();
  const nextQueue = [];
  let synced = 0;
  let deduplicatedCount = 0;
  let authRequired = false;

  for (let i = 0; i < queue.length; i++) {
    const item = queue[i];
    if (item.status === 'FAILED' && !forceAll) {
      nextQueue.push(item);
      continue;
    }
    if (authRequired) {
      nextQueue.push(item);
      continue;
    }
    if (!forceAll && item.nextRetryAt && item.nextRetryAt > now) {
      nextQueue.push(item);
      continue;
    }

    const res = await sendCaptureRequest(item.id, item.payload, auth.accessToken, auth.apiBase);
    if (res.outcome === 'SYNCED') {
      synced++;
      if (res.deduplicated) deduplicatedCount++;
      await recordSyncResult({
        id: item.id,
        title: item.payload.title,
        companyName: item.payload.companyName,
        deduplicated: res.deduplicated,
        syncedAt: Date.now(),
      });
    } else if (res.outcome === 'AUTH_REQUIRED') {
      authRequired = true;
      nextQueue.push({ ...item, lastError: res.message });
    } else if (res.outcome === 'PERMANENT_ERROR') {
      nextQueue.push({
        ...item,
        status: 'FAILED',
        attempts: (item.attempts || 0) + 1,
        lastError: res.message,
      });
    } else {
      const attempts = (item.attempts || 0) + 1;
      nextQueue.push({
        ...item,
        status: 'PENDING',
        attempts,
        nextRetryAt: Date.now() + computeBackoffMs(attempts),
        lastError: res.message,
      });
    }
  }

  await saveQueue(nextQueue, authRequired);
  return {
    synced,
    deduplicatedCount,
    remaining: nextQueue.length,
    authRequired,
  };
}

chrome.runtime.onInstalled.addListener(async () => {
  const queue = await getQueue();
  await updateBadge(queue, false);
  await flushQueue(true);
});

chrome.runtime.onStartup.addListener(async () => {
  const queue = await getQueue();
  await updateBadge(queue, false);
  await flushQueue(true);
});

chrome.alarms.onAlarm.addListener((alarm) => {
  if (alarm.name === QUEUE_ALARM) {
    flushQueue(false);
  }
});

chrome.storage.onChanged.addListener((changes, areaName) => {
  if (areaName !== 'local') return;
  if (changes.accessToken?.newValue && !changes.accessToken?.oldValue) {
    flushQueue(true);
  }
});

chrome.runtime.onMessage.addListener((message, _sender, sendResponse) => {
  if (!message?.type) return false;

  if (message.type === 'SCORE_JOB_ML') {
    scoreJobWithMl(message.payload)
      .then(sendResponse)
      .catch(() => sendResponse(null));
    return true;
  }

  if (message.type === 'CAPTURE_OR_QUEUE') {
    captureOrEnqueue(message.payload)
      .then(sendResponse)
      .catch((err) => sendResponse({ status: 'ERROR', message: err?.message || 'Capture failed' }));
    return true;
  }

  if (message.type === 'FLUSH_QUEUE') {
    flushQueue(true)
      .then(sendResponse)
      .catch((err) => sendResponse({ synced: 0, remaining: 0, error: err?.message || 'Flush failed' }));
    return true;
  }

  if (message.type === 'REMOVE_QUEUED_JOB') {
    getQueue()
      .then((queue) => saveQueue(queue.filter((item) => item.id !== message.id), false))
      .then(() => sendResponse({ ok: true }))
      .catch(() => sendResponse({ ok: false }));
    return true;
  }

  if (message.type === 'CLEAR_QUEUE') {
    saveQueue([], false)
      .then(() => sendResponse({ ok: true }))
      .catch(() => sendResponse({ ok: false }));
    return true;
  }

  if (message.type === 'GET_QUEUE_STATE') {
    chrome.storage.local.get([QUEUE_KEY, HISTORY_KEY]).then((data) => {
      sendResponse({
        queue: Array.isArray(data[QUEUE_KEY]) ? data[QUEUE_KEY] : [],
        recentSyncResults: Array.isArray(data[HISTORY_KEY]) ? data[HISTORY_KEY] : [],
      });
    });
    return true;
  }

  return false;
});
