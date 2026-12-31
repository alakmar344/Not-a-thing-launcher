(function () {
  const root = document.documentElement;
  const themeToggle = document.getElementById('themeToggle');
  const themeMeta = document.querySelector('meta[name="theme-color"]');
  const colorSchemeMeta = document.querySelector('meta[name="color-scheme"]');
  const darkMql = window.matchMedia ? window.matchMedia('(prefers-color-scheme: dark)') : null;

  function systemTheme() {
    return darkMql && darkMql.matches ? 'dark' : 'light';
  }

  function readStoredScheme() {
    try {
      const saved = localStorage.getItem('color-scheme');
      if (saved === 'dark' || saved === 'light') return saved;
    } catch (_) {}
    return null;
  }

  function renderTheme(theme, metaContent) {
    root.setAttribute('data-theme', theme);
    if (colorSchemeMeta) colorSchemeMeta.setAttribute('content', metaContent);
    if (themeMeta) themeMeta.setAttribute('content', theme === 'dark' ? '#07080A' : '#F4F3EE');
    const icon = document.getElementById('themeIcon');
    if (icon) {
      const SVG_NS = 'http://www.w3.org/2000/svg';
      const mk = (tag, attrs) => {
        const el = document.createElementNS(SVG_NS, tag);
        for (const [k, v] of Object.entries(attrs)) el.setAttribute(k, v);
        return el;
      };
      if (theme === 'dark') {
        icon.replaceChildren(
          mk('circle', { cx: '12', cy: '12', r: '5' }),
          mk('line', { x1: '12', y1: '1', x2: '12', y2: '3' }),
          mk('line', { x1: '12', y1: '21', x2: '12', y2: '23' }),
          mk('line', { x1: '4.22', y1: '4.22', x2: '5.64', y2: '5.64' }),
          mk('line', { x1: '18.36', y1: '18.36', x2: '19.78', y2: '19.78' }),
          mk('line', { x1: '1', y1: '12', x2: '3', y2: '12' }),
          mk('line', { x1: '21', y1: '12', x2: '23', y2: '12' }),
          mk('line', { x1: '4.22', y1: '19.78', x2: '5.64', y2: '18.36' }),
          mk('line', { x1: '18.36', y1: '5.64', x2: '19.78', y2: '4.22' })
        );
      } else {
        icon.replaceChildren(
          mk('path', { d: 'M21 12.79A9 9 0 1 1 11.21 3 7 7 0 0 0 21 12.79z' })
        );
      }
    }
    if (themeToggle) {
      themeToggle.setAttribute('aria-label', theme === 'dark' ? 'Switch to light theme' : 'Switch to dark theme');
    }
  }

  const initialStored = readStoredScheme();
  renderTheme(initialStored || systemTheme(), initialStored || 'light dark');

  // Follow OS changes only when no explicit user override is pinned (never remove pinned value).
  if (darkMql && darkMql.addEventListener) {
    darkMql.addEventListener('change', () => {
      if (!readStoredScheme()) renderTheme(systemTheme(), 'light dark');
    });
  }

  window.addEventListener('storage', (e) => {
    if (e.key === 'color-scheme' || e.key === null) {
      const s = readStoredScheme();
      renderTheme(s || systemTheme(), s || 'light dark');
    }
  });

  if (themeToggle) {
    themeToggle.addEventListener('click', () => {
      const currentRendered = root.getAttribute('data-theme') === 'dark' ? 'dark' : 'light';
      const target = currentRendered === 'dark' ? 'light' : 'dark';
      const sys = systemTheme();
      try {
        if (target === sys) {
          localStorage.removeItem('color-scheme');
        } else {
          localStorage.setItem('color-scheme', target);
        }
      } catch (_) {}
      renderTheme(target, target === sys ? 'light dark' : target);
    });
  }

  // --- Interactive Phone Stage Controls ---
  const phoneScreen = document.getElementById('phoneScreen');
  function wireGroup(selector, attr, target) {
    const buttons = document.querySelectorAll(selector);
    buttons.forEach((btn) => {
      btn.addEventListener('click', () => {
        const val = btn.getAttribute(attr);
        if (!val || !target) return;
        target.setAttribute(attr, val);
        buttons.forEach((b) => b.setAttribute('aria-pressed', String(b === btn)));
      });
    });
    return buttons;
  }

  const screenButtons = wireGroup('[data-screen]', 'data-screen', phoneScreen);
  const heroButtons = wireGroup('[data-hero]', 'data-hero', phoneScreen);
  wireGroup('[data-icon-style]', 'data-icon-style', phoneScreen);
  wireGroup('[data-shape]', 'data-shape', phoneScreen);
  wireGroup('[data-canvas]', 'data-canvas', phoneScreen);

  function activateScreen(name) {
    if (!phoneScreen || !name) return;
    phoneScreen.setAttribute('data-screen', name);
    screenButtons.forEach((b) => b.setAttribute('aria-pressed', String(b.getAttribute('data-screen') === name)));
  }

  document.querySelectorAll('[data-jump-screen]').forEach((el) => {
    el.addEventListener('click', () => activateScreen(el.getAttribute('data-jump-screen')));
  });

  heroButtons.forEach((btn) => {
    btn.addEventListener('click', () => {
      if (phoneScreen && phoneScreen.getAttribute('data-screen') !== 'home') {
        activateScreen('home');
      }
    });
  });

  // Sync Accent swatches in both the Hero tray and the Palette Explorer
  const accentButtons = document.querySelectorAll('[data-accent-pick]');
  function setAccent(pick) {
    if (!pick) return;
    root.setAttribute('data-accent', pick);
    accentButtons.forEach((b) => {
      b.setAttribute('aria-pressed', String(b.getAttribute('data-accent-pick') === pick));
    });
  }
  accentButtons.forEach((btn) => {
    btn.addEventListener('click', () => setAccent(btn.getAttribute('data-accent-pick')));
  });

  // --- Opt-in Pip Companion Mood Cycle ---
  const pipMoods = [
    { id: 'calm', label: 'Calm', whisper: 'Quiet & steady at 0 fps' },
    { id: 'happy', label: 'Happy', whisper: 'Ready to log Focus today' },
    { id: 'focus', label: 'Focus', whisper: 'Deep work mode engaged' },
    { id: 'sleepy', label: 'Sleepy', whisper: 'Winding down for night' },
  ];
  let pipIdx = 0;
  const pipBtn = document.getElementById('pipDemoBtn');
  const pipFace = document.getElementById('pipFace');
  const pipWhisper = document.getElementById('pipWhisper');
  const pipMoodPill = document.getElementById('pipMoodPill');
  if (pipBtn && pipFace && pipWhisper && pipMoodPill) {
    pipBtn.addEventListener('click', () => {
      pipIdx = (pipIdx + 1) % pipMoods.length;
      const m = pipMoods[pipIdx];
      pipFace.setAttribute('data-mood', m.id);
      pipWhisper.textContent = m.whisper;
      pipMoodPill.textContent = m.label;
    });
  }

  // --- Accessible Tabs (focusgroup + hidden="until-found" + beforematch + arrow fallback) ---
  const tablist = document.querySelector('.tablist');
  const tabs = Array.from(document.querySelectorAll('.tab-btn'));
  const panels = Array.from(document.querySelectorAll('.tab-panel'));

  function selectTab(selected, moveFocus) {
    tabs.forEach((tab, i) => {
      const active = tab === selected;
      tab.setAttribute('aria-selected', String(active));
      tab.toggleAttribute('focusgroupstart', active);
      tab.tabIndex = active ? 0 : -1;
      const panel = panels[i];
      if (panel) {
        if (active) {
          panel.hidden = false;
          panel.tabIndex = 0;
        } else {
          panel.hidden = 'until-found';
          panel.removeAttribute('tabindex');
        }
      }
    });
    if (moveFocus) selected.focus();
    if (typeof selected.scrollIntoView === 'function') {
      selected.scrollIntoView({ block: 'nearest', inline: 'nearest' });
    }
  }

  tabs.forEach((tab, idx) => {
    tab.tabIndex = tab.getAttribute('aria-selected') === 'true' ? 0 : -1;
    tab.addEventListener('click', () => selectTab(tab, false));
    tab.addEventListener('keydown', (e) => {
      let nextIdx = -1;
      if (e.key === 'ArrowRight') nextIdx = (idx + 1) % tabs.length;
      else if (e.key === 'ArrowLeft') nextIdx = (idx - 1 + tabs.length) % tabs.length;
      else if (e.key === 'Home') nextIdx = 0;
      else if (e.key === 'End') nextIdx = tabs.length - 1;
      if (nextIdx >= 0) {
        e.preventDefault();
        selectTab(tabs[nextIdx], true);
      }
    });
    const panel = panels[idx];
    if (panel) {
      panel.addEventListener('beforematch', () => selectTab(tab, false));
    }
  });

  // Scroll-edge fade fallback when scroll-driven animations are unsupported
  if (tablist && !(window.CSS && CSS.supports && CSS.supports('animation-timeline', 'scroll()'))) {
    const first = tablist.firstElementChild;
    const last = tablist.lastElementChild;
    if (first && last && 'IntersectionObserver' in window) {
      const obs = new IntersectionObserver((entries) => {
        for (const { target, intersectionRatio } of entries) {
          tablist.classList.toggle(target === first ? 'more-start' : 'more-end', intersectionRatio < 1);
        }
      }, { root: tablist, threshold: 1, rootMargin: '1px' });
      obs.observe(first);
      obs.observe(last);
    }
  }

  // --- Mindful App Pause Demo ---
  const breathRing = document.getElementById('breathRing');
  const breathCount = document.getElementById('breathCount');
  const breathPhase = document.getElementById('breathPhase');
  const breathStartBtn = document.getElementById('breathStartBtn');
  const breathStayBtn = document.getElementById('breathStayBtn');
  const breathSaved = document.getElementById('breathSaved');
  let breathTimer = null;
  let savedImpulses = 0;

  function resetBreath(label) {
    if (breathTimer) {
      clearInterval(breathTimer);
      breathTimer = null;
    }
    if (breathRing) breathRing.className = 'breath-ring';
    if (breathCount) breathCount.textContent = '3s';
    if (breathPhase) breathPhase.textContent = label;
    if (breathStartBtn) {
      breathStartBtn.disabled = false;
      breathStartBtn.textContent = 'Start 3s pause';
    }
  }

  if (breathStartBtn && breathRing && breathCount && breathPhase) {
    breathStartBtn.addEventListener('click', () => {
      if (breathTimer) return;
      breathStartBtn.disabled = true;
      breathStartBtn.textContent = 'Pausing…';
      let rem = 3;
      breathCount.textContent = `${rem}s`;
      breathPhase.textContent = 'Inhale slowly…';
      breathRing.className = 'breath-ring is-inhale';
      breathTimer = setInterval(() => {
        rem -= 1;
        if (rem > 1) {
          breathCount.textContent = `${rem}s`;
          breathPhase.textContent = 'Exhale calmly…';
          breathRing.className = 'breath-ring is-exhale';
        } else if (rem === 1) {
          breathCount.textContent = `${rem}s`;
          breathPhase.textContent = 'Notice the urge passing…';
          breathRing.className = 'breath-ring is-exhale';
        } else {
          resetBreath('Pause complete — open only if intentional');
          breathCount.textContent = '✓';
        }
      }, 1000);
    });
  }

  if (breathStayBtn && breathSaved) {
    breathStayBtn.addEventListener('click', () => {
      savedImpulses += 1;
      resetBreath('Impulse skipped — back to your flow');
      breathSaved.textContent = `${savedImpulses} impulse${savedImpulses === 1 ? '' : 's'} saved in this session`;
    });
  }

  // --- Command Search Sandbox (mirrors V0 exp4j CommandEngine) ---
  const cmdInput = document.getElementById('cmdInput');
  const cmdResult = document.getElementById('cmdResult');
  const cmdBadge = document.getElementById('cmdBadge');

  function formatClean(n) {
    if (!Number.isFinite(n)) return 'Invalid';
    const fixed = Object.is(n, -0) || Math.abs(n) < 1e-12 ? 0 : Number(n.toFixed(6));
    return String(fixed);
  }

  function isoWeekNumber(date) {
    const d = new Date(Date.UTC(date.getFullYear(), date.getMonth(), date.getDate()));
    const day = d.getUTCDay() || 7;
    d.setUTCDate(d.getUTCDate() + 4 - day);
    const yearStart = new Date(Date.UTC(d.getUTCFullYear(), 0, 1));
    return Math.ceil((((d - yearStart) / 86400000) + 1) / 7);
  }

  const DEMO_APPS = ['Instagram', 'Spotify', 'YouTube', 'Camera', 'Settings', 'Messages', 'Photos', 'Clock', 'Notes', 'Phone'];

  function damerauDistance(a, b) {
    const m = a.length;
    const n = b.length;
    const dp = Array.from({ length: m + 1 }, () => new Array(n + 1).fill(0));
    for (let i = 0; i <= m; i++) dp[i][0] = i;
    for (let j = 0; j <= n; j++) dp[0][j] = j;
    for (let i = 1; i <= m; i++) {
      for (let j = 1; j <= n; j++) {
        const cost = a[i - 1] === b[j - 1] ? 0 : 1;
        let v = Math.min(dp[i - 1][j] + 1, dp[i][j - 1] + 1, dp[i - 1][j - 1] + cost);
        if (i > 1 && j > 1 && a[i - 1] === b[j - 2] && a[i - 2] === b[j - 1]) {
          v = Math.min(v, dp[i - 2][j - 2] + 1);
        }
        dp[i][j] = v;
      }
    }
    return dp[m][n];
  }

  function matchDemoApps(q) {
    const low = q.toLowerCase();
    const hits = [];
    for (const app of DEMO_APPS) {
      const a = app.toLowerCase();
      let score = 0;
      if (a === low) score = 120;
      else if (a.startsWith(low)) score = 100;
      else if (low === 'yt' && app === 'YouTube') score = 72;
      else if (low === 'ig' && app === 'Instagram') score = 72;
      else if (a.includes(low)) score = 55;
      else if (low.length >= 3) {
        const maxEdits = low.length >= 6 ? 2 : 1;
        const win = a.slice(0, Math.min(a.length, low.length + 1));
        if (damerauDistance(low, a) <= maxEdits || damerauDistance(low, win) <= 1) score = 36;
      }
      if (score > 0) hits.push({ app, score });
    }
    hits.sort((x, y) => y.score - x.score);
    return hits.map((h) => h.app);
  }

  // Zero-eval recursive-descent parser for arithmetic expressions (CSP-strict).
  function safeEvalMath(expr) {
    const tokens = expr.replace(/\s+/g, '').match(/\d+(?:\.\d+)?|[+\-*/()]/g);
    if (!tokens || tokens.join('') !== expr.replace(/\s+/g, '')) return NaN;
    let pos = 0;
    const peek = () => tokens[pos];
    const consume = () => tokens[pos++];

    function parseExpr() {
      let left = parseTerm();
      while (peek() === '+' || peek() === '-') {
        const op = consume();
        const right = parseTerm();
        left = op === '+' ? left + right : left - right;
      }
      return left;
    }

    function parseTerm() {
      let left = parseFactor();
      while (peek() === '*' || peek() === '/') {
        const op = consume();
        const right = parseFactor();
        left = op === '*' ? left * right : left / right;
      }
      return left;
    }

    function parseFactor() {
      const tok = peek();
      if (tok === '+') { consume(); return parseFactor(); }
      if (tok === '-') { consume(); return -parseFactor(); }
      if (tok === '(') {
        consume();
        const val = parseExpr();
        if (consume() !== ')') return NaN;
        return val;
      }
      if (tok !== undefined && /^\d+(?:\.\d+)?$/.test(tok)) {
        consume();
        return Number(tok);
      }
      return NaN;
    }

    const result = parseExpr();
    return pos === tokens.length ? result : NaN;
  }

  function evaluateDemo(raw) {
    const q = (raw || '').trim();
    if (!q) return { out: 'Type math, rgb(), units, week, or an app…', badge: 'READY' };
    if (/^week$/i.test(q)) {
      const now = new Date();
      return { out: `ISO Week W${isoWeekNumber(now)}`, badge: 'DATE' };
    }
    const rgbMatch = q.match(/^rgb\(\s*(\d{1,3})\s*,\s*(\d{1,3})\s*,\s*(\d{1,3})\s*\)$/i);
    if (rgbMatch) {
      const nums = rgbMatch.slice(1).map(Number);
      if (nums.some((v) => v < 0 || v > 255)) return { out: 'Channel out of 0–255 range', badge: 'ERR' };
      const hex = '#' + nums.map((v) => v.toString(16).padStart(2, '0')).join('').toUpperCase();
      return { out: hex, badge: 'HEX' };
    }
    const kmMatch = q.match(/^(-?\d+(?:\.\d+)?)\s*km\s+to\s+mi$/i);
    if (kmMatch) return { out: `${formatClean(parseFloat(kmMatch[1]) * 0.621371)} mi`, badge: 'UNIT' };
    const pctAdd = q.match(/^(-?\d+(?:\.\d+)?)%\s*([+-])\s*(\d+(?:\.\d+)?)%$/);
    if (pctAdd) {
      const base = parseFloat(pctAdd[1]) / 100;
      const pct = parseFloat(pctAdd[3]) / 100;
      return { out: formatClean(pctAdd[2] === '+' ? base + pct : base - pct), badge: 'CALC' };
    }
    const numPct = q.match(/^(-?\d+(?:\.\d+)?)\s*([+-])\s*(\d+(?:\.\d+)?)%$/);
    if (numPct) {
      const base = parseFloat(numPct[1]);
      const pct = parseFloat(numPct[3]) / 100;
      return { out: formatClean(numPct[2] === '+' ? base * (1 + pct) : base * (1 - pct)), badge: 'CALC' };
    }
    if (/^[0-9+\-*/().\s]+$/.test(q)) {
      const ans = safeEvalMath(q);
      return Number.isFinite(ans)
        ? { out: formatClean(ans), badge: 'CALC' }
        : { out: 'Check syntax', badge: 'ERR' };
    }
    const appMatches = matchDemoApps(q);
    if (appMatches.length > 0) {
      return { out: appMatches.slice(0, 3).join(' · '), badge: 'APP' };
    }
    return { out: `No apps matching “${q}”`, badge: 'NONE' };
  }

  function updateCmd() {
    if (!cmdInput || !cmdResult || !cmdBadge) return;
    const res = evaluateDemo(cmdInput.value);
    cmdResult.textContent = res.out;
    cmdBadge.textContent = res.badge;
  }

  if (cmdInput) {
    cmdInput.addEventListener('input', updateCmd);
    updateCmd();
  }
  document.querySelectorAll('[data-cmd]').forEach((chip) => {
    chip.addEventListener('click', () => {
      if (!cmdInput) return;
      cmdInput.value = chip.getAttribute('data-cmd') || '';
      updateCmd();
      cmdInput.focus();
    });
  });

  // --- Gallery Filters & Native <dialog closedby="any"> Lightbox ---
  const filterBtns = document.querySelectorAll('.filter-btn');
  const shotCards = Array.from(document.querySelectorAll('.shot-card'));
  filterBtns.forEach((btn) => {
    btn.addEventListener('click', () => {
      const filter = btn.getAttribute('data-filter') || 'all';
      filterBtns.forEach((b) => b.setAttribute('aria-pressed', String(b === btn)));
      shotCards.forEach((card) => {
        const cats = (card.getAttribute('data-category') || '').split(/\s+/).filter(Boolean);
        card.hidden = filter !== 'all' && !cats.includes(filter);
      });
    });
  });

  const lightbox = document.getElementById('lightbox');
  const lightboxImg = document.getElementById('lightboxImg');
  const lightboxCaption = document.getElementById('lightboxCaption');
  const lightboxPrev = document.getElementById('lightboxPrev');
  const lightboxNext = document.getElementById('lightboxNext');
  const SAFE_ASSET_RE = /^site-assets\/[a-zA-Z0-9._\/-]+\.(?:png|svg|webp|jpg)$/;
  let activeShotIdx = -1;

  function visibleShots() {
    return shotCards.filter((c) => !c.hidden);
  }

  function showShot(card) {
    if (!lightbox || !lightboxImg || !lightboxCaption || !card) return;
    const rawSrc = card.getAttribute('data-src') || '';
    if (!SAFE_ASSET_RE.test(rawSrc) || rawSrc.includes('..')) return;
    const list = visibleShots();
    activeShotIdx = list.indexOf(card);
    lightboxImg.src = rawSrc;
    lightboxImg.alt = card.getAttribute('data-caption') || 'Screenshot';
    lightboxCaption.textContent = card.getAttribute('data-caption') || '';
    if (!lightbox.open && typeof lightbox.showModal === 'function') {
      lightbox.showModal();
    }
  }

  function stepShot(delta) {
    const list = visibleShots();
    if (!list.length) return;
    const next = (activeShotIdx + delta + list.length) % list.length;
    showShot(list[next]);
  }

  shotCards.forEach((card) => card.addEventListener('click', () => showShot(card)));
  if (lightboxPrev) lightboxPrev.addEventListener('click', () => stepShot(-1));
  if (lightboxNext) lightboxNext.addEventListener('click', () => stepShot(1));

  if (lightbox) {
    lightbox.addEventListener('close', () => {
      lightbox.returnValue = '';
      activeShotIdx = -1;
      if (lightboxImg) lightboxImg.src = '';
    });

    lightbox.addEventListener('keydown', (e) => {
      if (e.key === 'ArrowRight') { e.preventDefault(); stepShot(1); }
      else if (e.key === 'ArrowLeft') { e.preventDefault(); stepShot(-1); }
    });

    // Progressive light-dismiss fallback for browsers without <dialog closedby="any">
    if (!('closedBy' in HTMLDialogElement.prototype)) {
      const outside = (e) => {
        const r = lightbox.getBoundingClientRect();
        return e.clientX < r.left || e.clientX > r.right || e.clientY < r.top || e.clientY > r.bottom;
      };
      let pressedOutside = false;
      lightbox.addEventListener('pointerdown', (e) => { pressedOutside = outside(e); });
      lightbox.addEventListener('pointerup', (e) => {
        if (pressedOutside && outside(e) && typeof lightbox.close === 'function') {
          lightbox.close();
        }
      });
    }
  }

  // --- Declarative Copy Button (Invoker Commands + fallback + live region) ---
  const copyTimers = new WeakMap();
  let lastCopyMessage = '';

  function legacyCopy(text) {
    const previousFocus = document.activeElement;
    const field = Object.assign(document.createElement('textarea'), { value: text });
    field.setAttribute('readonly', '');
    field.style.cssText = 'position:fixed;inset-block-start:0;opacity:0';
    document.body.append(field);
    field.select();
    try {
      return document.execCommand('copy');
    } finally {
      field.remove();
      previousFocus?.focus({ preventScroll: true });
    }
  }

  function reportCopy(button, ok) {
    const tip = button.nextElementSibling;
    clearTimeout(copyTimers.get(button));
    button.removeAttribute('data-copied');
    button.removeAttribute('data-failed');
    let message = ok ? 'Copied' : 'Copy failed';
    if (message === lastCopyMessage) message += '\u00A0';
    lastCopyMessage = message;
    if (tip) tip.textContent = '';
    void button.offsetWidth;
    button.setAttribute(ok ? 'data-copied' : 'data-failed', '');
    requestAnimationFrame(() => { if (tip) tip.textContent = message; });
    copyTimers.set(button, setTimeout(() => {
      button.removeAttribute('data-copied');
      button.removeAttribute('data-failed');
      if (tip) tip.textContent = '';
    }, 2000));
  }

  async function copyTarget(button, target) {
    const text = target.matches('input, textarea') ? target.value : target.innerText.trim();
    if (!text) return;
    try {
      if (navigator.clipboard && navigator.clipboard.writeText) {
        await navigator.clipboard.writeText(text);
      } else if (!legacyCopy(text)) {
        throw new Error('Copy failed');
      }
      reportCopy(button, true);
    } catch (_) {
      reportCopy(button, legacyCopy(text));
    }
  }

  if ('CommandEvent' in window) {
    document.addEventListener('command', (event) => {
      if (event.command === '--copy' && event.source && event.target) {
        copyTarget(event.source, event.target);
      }
    }, true);
  } else {
    document.addEventListener('click', (event) => {
      if (event.defaultPrevented) return;
      const button = event.target.closest('button[command="--copy"]');
      if (!button) return;
      const target = document.getElementById(button.getAttribute('commandfor'));
      if (target) copyTarget(button, target);
    });
  }
})();
