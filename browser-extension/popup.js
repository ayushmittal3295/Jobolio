const DEFAULT_API_BASE = 'http://localhost:8080/api/v1';

const loginView = document.getElementById('login-view');
const captureView = document.getElementById('capture-view');
const userPill = document.getElementById('user-pill');
const userEmailEl = document.getElementById('user-email');
const statusBanner = document.getElementById('status-banner');
const queuePanel = document.getElementById('queue-panel');
const queueCountEl = document.getElementById('queue-count');
const queueHintEl = document.getElementById('queue-hint');
const queueListEl = document.getElementById('queue-list');
const syncNowBtn = document.getElementById('sync-now-btn');
const clearQueueBtn = document.getElementById('clear-queue-btn');
const loginQueueBanner = document.getElementById('login-queue-banner');
const trustCard = document.getElementById('trust-card');
const trustBadge = document.getElementById('trust-badge');
const trustSummary = document.getElementById('trust-summary');
const trustTerms = document.getElementById('trust-terms');
const forceSaveRow = document.getElementById('force-save-row');
const forceSaveCheckbox = document.getElementById('force-save-checkbox');
const captureSubmitBtn = document.getElementById('capture-submit');

let currentTrustScan = null;
let trustDebounceTimer = null;

function syncCaptureGuardButton() {
  const blocked = currentTrustScan?.riskLevel === 'HIGH' && !forceSaveCheckbox.checked;
  captureSubmitBtn.disabled = blocked;
  captureSubmitBtn.textContent = blocked ? 'Blocked (High Risk — Verify Below)' : 'Capture to Jobolio';
}

async function refreshTrustGuard() {
  const title = document.getElementById('job-title').value.trim();
  const companyName = document.getElementById('job-company').value.trim();
  const description = document.getElementById('job-description').value.trim();

  if (!title && !description) {
    currentTrustScan = null;
    trustCard.classList.add('hidden');
    syncCaptureGuardButton();
    return;
  }

  try {
    const scan = await chrome.runtime.sendMessage({
      type: 'SCORE_JOB_ML',
      payload: { title, companyName, description },
    });
    if (!scan || typeof scan.trustScore !== 'number') return;

    currentTrustScan = scan;
    const cls = scan.riskLevel === 'HIGH' ? 'high' : scan.riskLevel === 'MEDIUM' ? 'medium' : 'low';
    const label = scan.riskLevel === 'HIGH' ? 'High Risk' : scan.riskLevel === 'MEDIUM' ? 'Caution' : 'Safe';

    trustCard.className = `trust-card ${cls}`;
    trustBadge.textContent = `${scan.trustScore}/100 · ${label}`;
    trustSummary.textContent = scan.summary;

    const terms = scan.riskyTerms?.length ? scan.riskyTerms : scan.safeTerms || [];
    trustTerms.textContent = '';
    if (terms.length > 0) {
      trustTerms.classList.remove('hidden');
      const prefix = document.createElement('span');
      prefix.className = 'trust-term';
      prefix.textContent = scan.riskyTerms?.length ? 'Risk terms:' : 'Safe terms:';
      trustTerms.appendChild(prefix);
      for (const term of terms) {
        const chip = document.createElement('span');
        chip.className = 'trust-term';
        chip.textContent = term;
        trustTerms.appendChild(chip);
      }
    } else {
      trustTerms.classList.add('hidden');
    }

    if (scan.riskLevel === 'HIGH') {
      forceSaveRow.classList.remove('hidden');
    } else {
      forceSaveCheckbox.checked = false;
      forceSaveRow.classList.add('hidden');
    }
    syncCaptureGuardButton();
  } catch {
    // Ignore transient message errors
  }
}

function scheduleTrustGuardRefresh() {
  clearTimeout(trustDebounceTimer);
  trustDebounceTimer = setTimeout(refreshTrustGuard, 250);
}

function showStatus(msg, tone = 'ok') {
  const cls = tone === true || tone === 'err' ? 'err' : tone === 'warn' ? 'warn' : 'ok';
  statusBanner.textContent = msg;
  statusBanner.className = `status ${cls}`;
  statusBanner.classList.remove('hidden');
}

function hideStatus() {
  statusBanner.classList.add('hidden');
}

function formatRetryMeta(item) {
  if (item.status === 'FAILED') {
    return `Failed: ${item.lastError || 'Validation error'}`;
  }
  const attempts = item.attempts || 0;
  if (!item.nextRetryAt || item.nextRetryAt <= Date.now()) {
    return `Attempt ${attempts} · Ready to sync`;
  }
  const secs = Math.max(1, Math.ceil((item.nextRetryAt - Date.now()) / 1000));
  return `Attempt ${attempts} · Retry in ${secs}s`;
}

async function refreshQueueUI() {
  try {
    const res = await chrome.runtime.sendMessage({ type: 'GET_QUEUE_STATE' });
    const queue = res?.queue || [];
    const recent = res?.recentSyncResults || [];
    const { accessToken } = await getAuthState();

    if (!accessToken) {
      queuePanel.classList.add('hidden');
      if (queue.length > 0) {
        loginQueueBanner.textContent = `${queue.length} job(s) waiting in offline queue — sign in to auto-sync.`;
        loginQueueBanner.classList.remove('hidden');
      } else {
        loginQueueBanner.classList.add('hidden');
      }
      return;
    }

    loginQueueBanner.classList.add('hidden');
    if (queue.length === 0) {
      queuePanel.classList.add('hidden');
      queueListEl.textContent = '';
      if (recent.length > 0 && statusBanner.classList.contains('hidden')) {
        const last = recent[0];
        if (Date.now() - last.syncedAt < 60_000) {
          showStatus(
            last.deduplicated
              ? `Synced "${last.title}" at ${last.companyName} (already saved — deduplicated).`
              : `Auto-synced "${last.title}" at ${last.companyName}!`,
            'ok'
          );
        }
      }
      return;
    }

    queuePanel.classList.remove('hidden');
    queueCountEl.textContent = String(queue.length);
    const failedCount = queue.filter((q) => q.status === 'FAILED').length;
    queueHintEl.textContent = failedCount > 0
      ? `${failedCount} rejected item(s); pending items retry automatically with backoff.`
      : 'Auto-retries with exponential backoff + idempotency key when Jobolio is online.';

    queueListEl.textContent = '';
    for (const item of queue) {
      const li = document.createElement('li');
      li.className = 'queue-item';

      const info = document.createElement('div');
      info.className = 'queue-item-text';

      const title = document.createElement('div');
      title.className = 'queue-item-title';
      title.textContent = `${item.payload?.companyName || 'Unknown'} — ${item.payload?.title || 'Job'}`;

      const meta = document.createElement('div');
      meta.className = 'queue-item-meta';
      meta.textContent = formatRetryMeta(item);

      info.appendChild(title);
      info.appendChild(meta);

      const removeBtn = document.createElement('button');
      removeBtn.type = 'button';
      removeBtn.className = 'queue-remove';
      removeBtn.title = 'Remove from queue';
      removeBtn.textContent = '✕';
      removeBtn.addEventListener('click', async () => {
        await chrome.runtime.sendMessage({ type: 'REMOVE_QUEUED_JOB', id: item.id });
        await refreshQueueUI();
      });

      li.appendChild(info);
      li.appendChild(removeBtn);
      queueListEl.appendChild(li);
    }
  } catch {
    // Ignore transient message channel errors if service worker restarts
  }
}

async function getAuthState() {
  return chrome.storage.local.get(['accessToken', 'userEmail', 'apiBase']);
}

async function setAuthState(accessToken, userEmail, apiBase) {
  await chrome.storage.local.set({ accessToken, userEmail, apiBase });
}

async function clearAuthState() {
  await chrome.storage.local.remove(['accessToken', 'userEmail']);
}

function extractPageDetails() {
  const url = window.location.href;
  const host = window.location.hostname.toLowerCase();

  let source = 'Company Career Page';
  if (host.includes('linkedin.com')) source = 'LinkedIn';
  else if (host.includes('naukri.com')) source = 'Naukri';
  else if (host.includes('indeed.com')) source = 'Indeed';
  else if (host.includes('wellfound.com') || host.includes('angel.co')) source = 'Wellfound';

  const getText = (selectors, ignoreRe = null) => {
    for (const sel of selectors) {
      const els = document.querySelectorAll(sel);
      for (const el of els) {
        const txt = el?.textContent?.trim().replace(/\s+/g, ' ');
        if (txt && (!ignoreRe || !ignoreRe.test(txt))) {
          return txt;
        }
      }
    }
    return '';
  };

  const getFirstEl = (selectors) => {
    for (const sel of selectors) {
      const el = document.querySelector(sel);
      if (el && el.innerText && el.innerText.trim().length > 30) {
        return el;
      }
    }
    return null;
  };

  let title =
    getText([
      'h1.top-card-layout__title',
      'h1.t-24',
      '.job-details-jobs-unified-top-card__job-title h1',
      '[data-testid="jobsearch-JobInfoHeader-title"] span',
      '[data-testid="jobsearch-JobInfoHeader-title"]',
      'h2.jobsearch-JobInfoHeader-title',
      '[data-testid="simpler-jobTitle"]',
      '#viewJobSSRRoot h2',
      '.jobsearch-RightPane h2',
      '.fastviewjob h2',
      'h1.styles_jd-header-title__rZwM1',
      '.styles_jd-header-title__rZwM1',
      'h1',
    ], /^(job post details|welcome,|return to search result)/i) || document.title || '';

  title = title
    .replace(/\s*-\s*job post$/i, '')
    .split('|')[0]
    .split(' - LinkedIn')[0]
    .split(' - Indeed')[0]
    .split(' - Naukri')[0]
    .trim();

  let company =
    getText([
      '.topcard__org-name-link',
      '.job-details-jobs-unified-top-card__company-name a',
      '.job-details-jobs-unified-top-card__company-name',
      '[data-testid="inlineHeader-companyName"] a',
      '[data-testid="inlineHeader-companyName"]',
      '[data-company-name="true"] a',
      '[data-company-name="true"]',
      '#viewJobSSRRoot a[href*="/cmp/"]',
      '.jobsearch-RightPane a[href*="/cmp/"]',
      '.fastviewjob a[href*="/cmp/"]',
      'a[data-tn-element="companyName"]',
      '.styles_jd-header-comp-name__MvqAI a',
      '.styles_jd-header-comp-name__MvqAI',
    ]) || '';

  if (!company && host.includes('naukri.com')) {
    const h1 = document.querySelector('h1');
    const nextText = h1?.nextElementSibling?.textContent?.trim();
    if (nextText) {
      company = nextText.split(/\d+\.\d+/)[0].trim();
    }
  }

  if (!company) {
    const ogSite = document.querySelector('meta[property="og:site_name"]')?.getAttribute('content');
    if (ogSite && !/linkedin|naukri|indeed|wellfound/i.test(ogSite)) {
      company = ogSite.trim();
    } else {
      const parts = host.replace(/^www\./, '').split('.');
      company = parts[0] ? parts[0].charAt(0).toUpperCase() + parts[0].slice(1) : '';
    }
  }

  const location = getText([
    '.topcard__flavor--bullet',
    '.job-details-jobs-unified-top-card__primary-description-container span',
    '[data-testid="inlineHeader-companyLocation"]',
    '[data-testid="job-location"]',
    '#viewJobSSRRoot [data-testid="text-location"]',
    '.jobsearch-RightPane [data-testid="text-location"]',
    '.styles_jhc__loc___Du2H',
  ]);

  const descEl =
    getFirstEl([
      '.jobs-description__content',
      '#jobDescriptionText',
      '.jobsearch-JobComponent-description',
      '#vjs-desc',
      '.styles_job-desc-container__txpYf',
      '#viewJobSSRRoot',
      '.jobsearch-RightPane',
      'article',
      'main',
    ]) || document.body;
  const description = (descEl?.innerText || '')
    .replace(/\s+/g, ' ')
    .trim()
    .slice(0, 2500);

  return { url, source, title, company, location, description };
}

async function prefillFromActiveTab() {
  try {
    const [tab] = await chrome.tabs.query({ active: true, currentWindow: true });
    if (!tab?.id || !tab.url || !/^https?:\/\//i.test(tab.url)) {
      return;
    }
    document.getElementById('job-url').value = tab.url;

    const results = await chrome.scripting.executeScript({
      target: { tabId: tab.id },
      func: extractPageDetails,
    });
    const info = results?.[0]?.result;
    if (!info) return;

    if (info.title) document.getElementById('job-title').value = info.title;
    if (info.company) document.getElementById('job-company').value = info.company;
    if (info.location) document.getElementById('job-location').value = info.location;
    if (info.source) document.getElementById('job-source').value = info.source;
    if (info.description) document.getElementById('job-description').value = info.description;

    const combined = `${info.title} ${info.location} ${info.description}`.toLowerCase();
    if (combined.includes('remote')) {
      document.getElementById('job-work-mode').value = 'REMOTE';
    } else if (combined.includes('onsite') || combined.includes('on-site')) {
      document.getElementById('job-work-mode').value = 'ONSITE';
    } else {
      document.getElementById('job-work-mode').value = 'HYBRID';
    }
  } catch {
    // Active tab may restrict scripting (e.g. chrome:// pages); user can still fill manually
  }
}

async function trySyncSessionFromWebTab() {
  try {
    const stored = await getAuthState();
    const apiBase = stored.apiBase || DEFAULT_API_BASE;
    const tabs = await chrome.tabs.query({
      url: ['http://localhost:5173/*', 'http://127.0.0.1:5173/*', 'https://*.vercel.app/*'],
    });
    for (const tab of tabs) {
      if (!tab.id) continue;
      const res = await chrome.scripting.executeScript({
        target: { tabId: tab.id },
        func: () => localStorage.getItem('jobolio_access_token'),
      });
      const token = res?.[0]?.result;
      if (token) {
        const meRes = await fetch(`${apiBase.replace(/\/+$/, '')}/users/me`, {
          headers: { Authorization: `Bearer ${token}` },
        });
        if (meRes.ok) {
          const user = await meRes.json();
          await setAuthState(token, user.email, apiBase);
          return { accessToken: token, userEmail: user.email, apiBase };
        }
      }
    }
  } catch {
    // Web app tab not open or not signed in
  }
  return null;
}

async function render() {
  hideStatus();
  let { accessToken, userEmail, apiBase } = await getAuthState();
  if (!accessToken) {
    const synced = await trySyncSessionFromWebTab();
    if (synced) {
      accessToken = synced.accessToken;
      userEmail = synced.userEmail;
      apiBase = synced.apiBase;
    }
  }
  if (apiBase) {
    document.getElementById('api-url').value = apiBase;
  }

  if (accessToken) {
    loginView.classList.add('hidden');
    captureView.classList.remove('hidden');
    userPill.classList.remove('hidden');
    userEmailEl.textContent = userEmail || 'Signed in';
    await prefillFromActiveTab();
    await refreshTrustGuard();
  } else {
    captureView.classList.add('hidden');
    userPill.classList.add('hidden');
    loginView.classList.remove('hidden');
  }
  await refreshQueueUI();
}

document.getElementById('login-form').addEventListener('submit', async (e) => {
  e.preventDefault();
  hideStatus();
  const btn = document.getElementById('login-submit');
  btn.disabled = true;
  try {
    const apiBase = document.getElementById('api-url').value.replace(/\/+$/, '') || DEFAULT_API_BASE;
    const email = document.getElementById('login-email').value.trim();
    const password = document.getElementById('login-password').value;

    const res = await fetch(`${apiBase}/auth/login`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ email, password }),
    });
    const data = await res.json();
    if (!res.ok) throw new Error(data.message || 'Sign in failed');

    await setAuthState(data.accessToken, data.user.email, apiBase);
    await render();
  } catch (err) {
    showStatus(err.message || 'Could not reach Jobolio backend', true);
  } finally {
    btn.disabled = false;
  }
});

document.getElementById('demo-login-btn').addEventListener('click', async () => {
  hideStatus();
  const apiBase = document.getElementById('api-url').value.replace(/\/+$/, '') || DEFAULT_API_BASE;
  try {
    const res = await fetch(`${apiBase}/auth/demo`, { method: 'POST' });
    const data = await res.json();
    if (!res.ok) throw new Error(data.message || 'Demo login failed');
    await setAuthState(data.accessToken, data.user.email, apiBase);
    await render();
  } catch (err) {
    showStatus(err.message || 'Could not reach Jobolio backend', true);
  }
});

document.getElementById('logout-btn').addEventListener('click', async () => {
  await clearAuthState();
  await render();
});

document.getElementById('capture-form').addEventListener('submit', async (e) => {
  e.preventDefault();
  hideStatus();
  const btn = document.getElementById('capture-submit');
  btn.disabled = true;

  try {
    const mode = document.getElementById('capture-mode').value;
    const payload = {
      companyName: document.getElementById('job-company').value.trim(),
      title: document.getElementById('job-title').value.trim(),
      source: document.getElementById('job-source').value,
      location: document.getElementById('job-location').value.trim() || null,
      workMode: document.getElementById('job-work-mode').value,
      employmentType: 'FULL_TIME',
      jobUrl: document.getElementById('job-url').value.trim(),
      description: document.getElementById('job-description').value.trim() || null,
      autoCreateApplication: mode !== 'DISCOVER_ONLY',
      applicationStatus: mode === 'DISCOVER_ONLY' ? null : mode,
      forceSave: forceSaveCheckbox.checked,
    };

    const res = await chrome.runtime.sendMessage({
      type: 'CAPTURE_OR_QUEUE',
      payload,
    });

    if (res?.status === 'BLOCKED_HIGH_RISK') {
      await refreshTrustGuard();
      showStatus(res.message || 'Blocked high-risk job listing.', 'err');
      return;
    }

    if (res?.status === 'SYNCED') {
      if (res.deduplicated) {
        showStatus(`Already captured "${payload.title}" at ${payload.companyName} (deduplicated).`, 'ok');
      } else {
        showStatus(
          mode === 'DISCOVER_ONLY'
            ? `Saved "${payload.title}" at ${payload.companyName} to Discover Jobs!`
            : `Captured "${payload.title}" at ${payload.companyName} as ${mode}!`,
          'ok'
        );
      }
    } else if (res?.status === 'QUEUED') {
      showStatus(
        `Backend offline — queued "${payload.title}" locally (${res.queueLength} pending). It will auto-sync once Jobolio is reachable.`,
        'warn'
      );
    } else if (res?.status === 'AUTH_REQUIRED') {
      await clearAuthState();
      await render();
      showStatus('Session expired — job saved safely in queue. Sign in to sync automatically.', 'warn');
      return;
    } else {
      throw new Error(res?.message || 'Capture failed');
    }
    await refreshQueueUI();
  } catch (err) {
    showStatus(err.message || 'Capture failed', 'err');
  } finally {
    syncCaptureGuardButton();
  }
});

['job-title', 'job-company', 'job-description'].forEach((id) => {
  document.getElementById(id).addEventListener('input', scheduleTrustGuardRefresh);
});
forceSaveCheckbox.addEventListener('change', syncCaptureGuardButton);

syncNowBtn.addEventListener('click', async () => {
  syncNowBtn.disabled = true;
  hideStatus();
  try {
    const res = await chrome.runtime.sendMessage({ type: 'FLUSH_QUEUE' });
    if (res?.authRequired) {
      await clearAuthState();
      await render();
      showStatus('Session expired. Sign in again to flush queued jobs.', 'warn');
      return;
    }
    if (res?.synced > 0 && res?.remaining === 0) {
      showStatus(`Synced all ${res.synced} queued job(s) cleanly!`, 'ok');
    } else if (res?.synced > 0) {
      showStatus(`Synced ${res.synced} job(s); ${res.remaining} still pending.`, 'warn');
    } else if (res?.remaining > 0) {
      showStatus(`Backend still unreachable — ${res.remaining} job(s) stay queued safely.`, 'warn');
    }
    await refreshQueueUI();
  } finally {
    syncNowBtn.disabled = false;
  }
});

clearQueueBtn.addEventListener('click', async () => {
  await chrome.runtime.sendMessage({ type: 'CLEAR_QUEUE' });
  await refreshQueueUI();
});

['job-title', 'job-company', 'job-description'].forEach((id) => {
  document.getElementById(id).addEventListener('input', scheduleTrustGuardRefresh);
});
forceSaveCheckbox.addEventListener('change', syncCaptureGuardButton);

chrome.storage.onChanged.addListener((changes, areaName) => {
  if (areaName === 'local' && (changes.offlineCaptureQueue || changes.recentSyncResults)) {
    refreshQueueUI();
  }
});

render();
