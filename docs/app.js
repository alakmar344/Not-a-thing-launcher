(function () {
  const root = document.documentElement;
  const themeToggle = document.getElementById('themeToggle');
  const phoneScreen = document.getElementById('phoneScreen');
  const themeMeta = document.querySelector('meta[name="theme-color"]');
  const colorSchemeMeta = document.querySelector('meta[name="color-scheme"]');
  const darkMql = window.matchMedia ? window.matchMedia('(prefers-color-scheme: dark)') : null;

  function systemTheme() {
    return darkMql && darkMql.matches ? 'dark' : 'light';
  }

  // --- Theme toggle (Warm Gallery Paper Light / Matte Obsidian Dark) ---
  function renderTheme(theme, metaContent) {
    root.setAttribute('data-theme', theme);
    if (colorSchemeMeta) colorSchemeMeta.setAttribute('content', metaContent);
    if (themeMeta) themeMeta.setAttribute('content', theme === 'dark' ? '#07080A' : '#F4F3EE');
    const icon = document.getElementById('themeIcon');
    if (icon) {
      icon.innerHTML = theme === 'dark'
        ? '<circle cx="12" cy="12" r="5"></circle><line x1="12" y1="1" x2="12" y2="3"></line><line x1="12" y1="21" x2="12" y2="23"></line><line x1="4.22" y1="4.22" x2="5.64" y2="5.64"></line><line x1="18.36" y1="18.36" x2="19.78" y2="19.78"></line><line x1="1" y1="12" x2="3" y2="12"></line><line x1="21" y1="12" x2="23" y2="12"></line><line x1="4.22" y1="19.78" x2="5.64" y2="18.36"></line><line x1="18.36" y1="5.64" x2="19.78" y2="4.22"></line>'
        : '<path d="M21 12.79A9 9 0 1 1 11.21 3 7 7 0 0 0 21 12.79z"></path>';
    }
  }

  function readStoredScheme() {
    try {
      const saved = localStorage.getItem('color-scheme') || localStorage.getItem('nat-theme');
      if (saved === 'dark' || saved === 'light') return saved;
    } catch (_) {}
    return null;
  }

  const storedInitial = readStoredScheme();
  renderTheme(storedInitial || systemTheme(), storedInitial || 'light dark');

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
          localStorage.removeItem('nat-theme');
        } else {
          localStorage.setItem('color-scheme', target);
          localStorage.setItem('nat-theme', target);
        }
      } catch (_) {}
      renderTheme(target, target === sys ? 'light dark' : target);
    });
  }

  // --- Interactive Phone Mockup Controls ---
  function wireGroup(selector, attr, target) {
    const buttons = document.querySelectorAll(selector);
    buttons.forEach((btn) => {
      btn.setAttribute('aria-pressed', btn.classList.contains('is-active') ? 'true' : 'false');
      btn.addEventListener('click', () => {
        const val = btn.getAttribute(attr);
        if (!val || !target) return;
        target.setAttribute(attr, val);
        buttons.forEach((b) => {
          const active = b === btn;
          b.classList.toggle('is-active', active);
          b.setAttribute('aria-pressed', active ? 'true' : 'false');
        });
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
    screenButtons.forEach((b) => {
      const active = b.getAttribute('data-screen') === name;
      b.classList.toggle('is-active', active);
      b.setAttribute('aria-pressed', active ? 'true' : 'false');
    });
  }

  // Direct screen jumps inside the phone mockup (e.g., Search pill -> Search, ⋮ -> Smart)
  document.querySelectorAll('[data-jump-screen]').forEach((el) => {
    el.addEventListener('click', () => {
      activateScreen(el.getAttribute('data-jump-screen'));
    });
  });

  // Switching Hero style automatically shows the Home screen so the effect is visible immediately
  heroButtons.forEach((btn) => {
    btn.addEventListener('click', () => {
      if (phoneScreen && phoneScreen.getAttribute('data-screen') !== 'home') {
        activateScreen('home');
      }
    });
  });

  const swatches = document.querySelectorAll('[data-accent-pick]');
  swatches.forEach((sw) => {
    sw.setAttribute('aria-pressed', sw.classList.contains('is-active') ? 'true' : 'false');
    sw.addEventListener('click', () => {
      const pick = sw.getAttribute('data-accent-pick');
      if (!pick) return;
      root.setAttribute('data-accent', pick);
      swatches.forEach((b) => {
        const active = b === sw;
        b.classList.toggle('is-active', active);
        b.setAttribute('aria-pressed', active ? 'true' : 'false');
      });
    });
  });

  // --- Interactive Opt-In Pip Companion (visible in Boxed Hero preview) ---
  const pipMoods = [
    { id: 'calm', label: 'Calm', whisper: 'Quiet & steady at 0 fps' },
    { id: 'happy', label: 'Happy', whisper: 'Ready to log Focus today' },
    { id: 'focus', label: 'Focus', whisper: 'Deep work mode engaged' },
    { id: 'sleepy', label: 'Sleepy', whisper: 'Winding down for night' },
  ];
  let pipIdx = 0;
  const pipBtn = document.getElementById('pipDemoBtn');
  const pipAvatar = document.getElementById('pipAvatar');
  const pipWhisper = document.getElementById('pipWhisper');
  const pipMoodPill = document.getElementById('pipMoodPill');

  if (pipBtn && pipAvatar && pipWhisper && pipMoodPill) {
    pipBtn.addEventListener('click', () => {
      pipIdx = (pipIdx + 1) % pipMoods.length;
      const m = pipMoods[pipIdx];
      pipAvatar.setAttribute('data-mood', m.id);
      pipWhisper.textContent = m.whisper;
      pipMoodPill.textContent = m.label;
    });
  }

  // --- Mindful Pause Demo ---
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
          if (breathCount) breathCount.textContent = '✓';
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

  // --- Command Search Sandbox (mirrors v29.0 CommandEngine behavior) ---
  const cmdInput = document.getElementById('cmdInput');
  const cmdResult = document.getElementById('cmdResult');
  const cmdBadge = document.getElementById('cmdBadge');

  function formatClean(n) {
    if (!Number.isFinite(n)) return 'Invalid';
    const fixed = Object.is(n, -0) || Math.abs(n) < 1e-12 ? 0 : Number(n.toFixed(6));
    return String(fixed);
  }

  function evaluateDemo(raw) {
    const q = (raw || '').trim();
    if (!q) return { out: 'Type math, rgb(), or units…', badge: 'READY' };

    const rgbMatch = q.match(/^rgb\(\s*(\d{1,3})\s*,\s*(\d{1,3})\s*,\s*(\d{1,3})\s*\)$/i);
    if (rgbMatch) {
      const nums = rgbMatch.slice(1).map(Number);
      if (nums.some((v) => v < 0 || v > 255)) return { out: 'Channel out of 0–255 range', badge: 'ERR' };
      const hex = '#' + nums.map((v) => v.toString(16).padStart(2, '0')).join('').toUpperCase();
      return { out: hex, badge: 'HEX' };
    }

    const kmMatch = q.match(/^(-?\d+(?:\.\d+)?)\s*km\s+to\s+mi$/i);
    if (kmMatch) {
      return { out: `${formatClean(parseFloat(kmMatch[1]) * 0.621371)} mi`, badge: 'UNIT' };
    }

    const pctAdd = q.match(/^(-?\d+(?:\.\d+)?)%\s*([+-])\s*(\d+(?:\.\d+)?)%$/);
    if (pctAdd) {
      const base = parseFloat(pctAdd[1]) / 100;
      const pct = parseFloat(pctAdd[3]) / 100;
      const res = pctAdd[2] === '+' ? base + pct : base - pct;
      return { out: formatClean(res), badge: 'CALC' };
    }

    const numPct = q.match(/^(-?\d+(?:\.\d+)?)\s*([+-])\s*(\d+(?:\.\d+)?)%$/);
    if (numPct) {
      const base = parseFloat(numPct[1]);
      const pct = parseFloat(numPct[3]) / 100;
      const res = numPct[2] === '+' ? base * (1 + pct) : base * (1 - pct);
      return { out: formatClean(res), badge: 'CALC' };
    }

    if (/^[0-9+\-*/().\s]+$/.test(q)) {
      try {
        const val = Function(`"use strict"; return (${q});`)();
        return { out: formatClean(val), badge: 'CALC' };
      } catch (_) {
        return { out: 'Check syntax', badge: 'ERR' };
      }
    }

    return { out: `Search installed apps for “${q}”`, badge: 'APP' };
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

  // --- Gallery Filters (supports multi-category tags) & Lightbox ---
  const filterBtns = document.querySelectorAll('.filter-btn');
  const shotCards = document.querySelectorAll('.shot-card');
  filterBtns.forEach((btn) => {
    btn.addEventListener('click', () => {
      const filter = btn.getAttribute('data-filter') || 'all';
      filterBtns.forEach((b) => b.classList.toggle('is-active', b === btn));
      shotCards.forEach((card) => {
        const cats = (card.getAttribute('data-category') || '').split(/\s+/).filter(Boolean);
        card.hidden = filter !== 'all' && !cats.includes(filter);
      });
    });
  });

  const lightbox = document.getElementById('lightbox');
  const lightboxImg = document.getElementById('lightboxImg');
  const lightboxCaption = document.getElementById('lightboxCaption');

  shotCards.forEach((card) => {
    card.addEventListener('click', () => {
      if (!lightbox || !lightboxImg || !lightboxCaption) return;
      lightboxImg.src = card.getAttribute('data-src') || '';
      lightboxImg.alt = card.getAttribute('data-caption') || 'Screenshot';
      lightboxCaption.textContent = card.getAttribute('data-caption') || '';
      if (typeof lightbox.showModal === 'function') {
        lightbox.showModal();
      } else {
        lightbox.setAttribute('open', '');
      }
    });
  });

  if (lightbox) {
    lightbox.addEventListener('close', () => {
      lightbox.returnValue = '';
      if (lightboxImg) lightboxImg.src = '';
    });

    // Progressive fallback for browsers without <dialog closedby="any">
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

  // --- Copy SHA-256 ---
  const copyBtn = document.getElementById('copyVerifyBtn');
  if (copyBtn) {
    copyBtn.addEventListener('click', async () => {
      try {
        await navigator.clipboard.writeText('9F:53:42:FE:6B:3A:C5:96:18:D7:DF:13:AC:3E:14:1F:03:7A:24:DD:9F:5B:4A:F3:A2:97:19:A7:53:69:5B:97');
        const orig = copyBtn.textContent;
        copyBtn.textContent = 'Copied';
        setTimeout(() => { copyBtn.textContent = orig; }, 1600);
      } catch (_) {
        copyBtn.textContent = 'Select & copy';
      }
    });
  }
})();
