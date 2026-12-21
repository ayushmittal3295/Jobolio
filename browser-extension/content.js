(() => {
  const HOST_ID = 'jobolio-trust-guard-root';
  let lastFingerprint = '';
  let dismissedForUrl = '';
  let expanded = false;
  let lastScan = null;

  function getText(selectors, ignoreRe = null) {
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
  }

  function getFirstEl(selectors) {
    for (const sel of selectors) {
      const el = document.querySelector(sel);
      if (el && el.innerText && el.innerText.trim().length > 30) {
        return el;
      }
    }
    return null;
  }

  function extractVisibleJob() {
    const title = getText([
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
    ], /^(job post details|welcome,|return to search result)/i).replace(/\s*-\s*job post$/i, '').trim();
    const companyName = getText([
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
    ]);
    const descEl = getFirstEl([
      '.jobs-description__content',
      '#jobDescriptionText',
      '.jobsearch-JobComponent-description',
      '#vjs-desc',
      '.styles_job-desc-container__txpYf',
      '#viewJobSSRRoot',
      '.jobsearch-RightPane',
      'article',
      'main',
    ]);
    const description = (descEl?.innerText || '').replace(/\s+/g, ' ').trim().slice(0, 3500);
    return { title, companyName, description };
  }

  function removePill() {
    const existing = document.getElementById(HOST_ID);
    if (existing) existing.remove();
  }

  function getPalette(riskLevel) {
    if (riskLevel === 'HIGH') {
      return { bg: '#991b1b', border: '#ef4444', dot: '#fca5a5', label: 'High Risk' };
    }
    if (riskLevel === 'MEDIUM') {
      return { bg: '#92400e', border: '#f59e0b', dot: '#fde68a', label: 'Caution' };
    }
    return { bg: '#065f46', border: '#10b981', dot: '#6ee7b7', label: 'Safe' };
  }

  function renderPill(scan) {
    if (!scan || dismissedForUrl === window.location.href) {
      removePill();
      return;
    }

    let host = document.getElementById(HOST_ID);
    if (!host) {
      host = document.createElement('div');
      host.id = HOST_ID;
      host.style.cssText = 'position:fixed;bottom:18px;right:18px;z-index:2147483647;font-family:-apple-system,BlinkMacSystemFont,Segoe UI,Inter,sans-serif;';
      host.attachShadow({ mode: 'open' });
      document.documentElement.appendChild(host);
    }

    const p = getPalette(scan.riskLevel);
    const shadow = host.shadowRoot;
    shadow.textContent = '';

    const style = document.createElement('style');
    style.textContent = `
      .wrap { background: ${p.bg}; color: #fff; border: 1px solid ${p.border}; border-radius: 12px; box-shadow: 0 10px 25px rgba(0,0,0,0.28); max-width: 290px; font-size: 12px; line-height: 1.35; }
      .bar { display: flex; align-items: center; gap: 7px; padding: 8px 11px; cursor: pointer; }
      .dot { width: 8px; height: 8px; border-radius: 999px; background: ${p.dot}; flex-shrink: 0; }
      .title { font-weight: 600; flex: 1; white-space: nowrap; }
      .close { background: none; border: none; color: rgba(255,255,255,0.8); cursor: pointer; font-size: 13px; padding: 0 2px; }
      .close:hover { color: #fff; }
      .body { padding: 0 11px 10px; border-top: 1px solid rgba(255,255,255,0.16); margin-top: 2px; padding-top: 8px; font-size: 11px; color: rgba(255,255,255,0.92); }
      .chips { display: flex; flex-wrap: wrap; gap: 4px; margin-top: 6px; }
      .chip { background: rgba(0,0,0,0.28); border-radius: 999px; padding: 2px 7px; font-size: 10px; }
      .meta { margin-top: 6px; font-size: 10px; color: rgba(255,255,255,0.75); }
    `;

    const wrap = document.createElement('div');
    wrap.className = 'wrap';

    const bar = document.createElement('div');
    bar.className = 'bar';
    bar.title = 'Click to view Job Trust Guard ML details';
    bar.addEventListener('click', () => {
      expanded = !expanded;
      renderPill(lastScan);
    });

    const dot = document.createElement('span');
    dot.className = 'dot';

    const title = document.createElement('span');
    title.className = 'title';
    title.textContent = `Job Trust Guard: ${scan.trustScore}/100 · ${p.label}`;

    const closeBtn = document.createElement('button');
    closeBtn.className = 'close';
    closeBtn.type = 'button';
    closeBtn.textContent = '✕';
    closeBtn.addEventListener('click', (ev) => {
      ev.stopPropagation();
      dismissedForUrl = window.location.href;
      removePill();
    });

    bar.appendChild(dot);
    bar.appendChild(title);
    bar.appendChild(closeBtn);
    wrap.appendChild(bar);

    if (expanded) {
      const body = document.createElement('div');
      body.className = 'body';

      const summary = document.createElement('div');
      summary.textContent = scan.summary;
      body.appendChild(summary);

      const terms = scan.riskyTerms?.length ? scan.riskyTerms : scan.safeTerms;
      if (terms && terms.length > 0) {
        const chips = document.createElement('div');
        chips.className = 'chips';
        const label = document.createElement('span');
        label.textContent = scan.riskyTerms?.length ? 'ML Risk Clues:' : 'ML Safe Clues:';
        chips.appendChild(label);
        for (const t of terms.slice(0, 4)) {
          const chip = document.createElement('span');
          chip.className = 'chip';
          chip.textContent = t;
          chips.appendChild(chip);
        }
        body.appendChild(chips);
      }

      const meta = document.createElement('div');
      meta.className = 'meta';
      meta.textContent = `Pure ML (TF-IDF + LogisticRegression · ${scan.fraudProbabilityPercent}% fraud prob)`;
      body.appendChild(meta);

      wrap.appendChild(body);
    }

    shadow.appendChild(style);
    shadow.appendChild(wrap);
  }

  async function scanCurrentPage() {
    if (dismissedForUrl && dismissedForUrl !== window.location.href) {
      dismissedForUrl = '';
    }
    const { title, companyName, description } = extractVisibleJob();
    if (!title || description.length < 40) {
      return;
    }
    const fp = `${window.location.href}|${title}|${description.slice(0, 200)}`;
    if (fp === lastFingerprint) return;
    lastFingerprint = fp;

    try {
      const res = await chrome.runtime.sendMessage({
        type: 'SCORE_JOB_ML',
        payload: { title, companyName, description },
      });
      if (res && typeof res.trustScore === 'number') {
        lastScan = res;
        if (res.riskLevel === 'HIGH') expanded = true;
        renderPill(res);
      }
    } catch {
      // Extension context may reload while page is open; ignore cleanly.
    }
  }

  let debounceTimer = null;
  const scheduleScan = () => {
    clearTimeout(debounceTimer);
    debounceTimer = setTimeout(scanCurrentPage, 700);
  };

  const observer = new MutationObserver(scheduleScan);
  observer.observe(document.body, { childList: true, subtree: true });
  setInterval(scanCurrentPage, 2500);
  scheduleScan();
})();
