// Keep the first paint independent of the app, its themes and third-party scripts.
(() => {
  'use strict';
  const loader = document.getElementById('loader');
  const message = document.getElementById('loader-msg');
  const retry = document.getElementById('loader-retry');
  const motion = matchMedia('(prefers-reduced-motion: reduce)');
  const china = loader.querySelector('.launch-china');
  const root = document.documentElement;
  // The app applies the same preference later, once app.js has loaded.
  try {
    if (localStorage.getItem('tc_anim_disabled') === '1') root.classList.add('no-animations');
  } catch {}

  let active, lastStep, progress, previous, frame, timer, exitTimer, draw, shown;
  let animationStart;

  retry.classList.remove('boot-retry');
  retry.onclick = (event) => {
    event.preventDefault();
    location.reload();
  };

  function reduced() {
    return motion.matches || root.classList.contains('no-animations');
  }

  function advance(value) {
    if (!active || progress >= value) return;
    progress = value;
    lastStep = performance.now();
  }

  // Invert the shader's edge = (phase - .5) * 2.72 on a plane 2 / .83 units wide.
  const maskSpan = (100 * 2.72 * 0.83) / 2;
  const maskPosition = (phase) => 50 - (phase - 0.5) * maskSpan + '% 50%';
  function reveal(phase) {
    china.style.webkitMaskPosition = china.style.maskPosition = maskPosition(phase);
  }

  const openingScene = loader.querySelector('.launch-scene');
  let anchor;
  function layout() {
    if (!active || loader.hidden) return;
    const rect = openingScene.getBoundingClientRect();
    anchor = { x: rect.left + rect.width / 2, y: rect.top + 0.2609 * rect.height, size: rect.width };
  }
  window.addEventListener('resize', layout);
  function animate(now) {
    if (!active || document.hidden || reduced()) return;
    frame = requestAnimationFrame(animate);
    if (now - previous < 32) return;
    const dt = Math.max(0, now - previous);
    previous = now;
    // Never run the assembly backwards, even after a long network stall.
    const drift = Math.max(0, now - lastStep) / 3300;
    const milestone = progress + (0.945 - progress) * 0.5 * (1 - Math.exp(-drift));
    const target = 0.25 + 0.75 * milestone;
    shown += Math.max(0, target - shown) * (1 - Math.exp(-dt / 480));
    if (draw) {
      try {
        draw((now - animationStart) / 1000, shown, anchor);
        if (!loader.hasAttribute('data-painted')) loader.dataset.painted = '';
        return;
      } catch {
        releaseCup();
      }
    }
    reveal(shown);
  }

  function releaseCup() {
    loader.querySelector('canvas')?.remove();
    delete loader.dataset.painted;
    draw = null;
  }

  async function resume() {
    cancelAnimationFrame(frame);
    if (!active || document.hidden || reduced()) {
      releaseCup();
      if (active) reveal(reduced() ? 0.64 : shown);
      return;
    }
    previous = performance.now();
    frame = requestAnimationFrame(animate);
    if (draw) return;
    try {
      // The CSS assembly is already running. Skip shader compilation on fast opens.
      const [{ createCup }] = await Promise.all([
        import('/app/cosmic-cup.js?v=3'),
        new Promise((resolve) => setTimeout(resolve, 125)),
      ]);
      if (!active || document.hidden || reduced() || draw) return;
      draw = createCup(loader);
      animationStart = performance.now();
      previous = animationStart;
    } catch {
      releaseCup();
      // The two inline layers still assemble from real milestones.
    }
  }

  function start(label) {
    clearTimeout(exitTimer);
    cancelAnimationFrame(frame);
    releaseCup();
    clearTimeout(timer);
    loader.hidden = false;
    loader.style.opacity = '1';
    loader.style.pointerEvents = '';
    retry.hidden = true;
    message.textContent = label;
    active = true;
    layout();
    progress = 0.08;
    lastStep = performance.now();
    // Continue from the CSS animation if even the startup script arrived late.
    shown = 0.25;
    if (!loader.hasAttribute('data-driven') && !reduced()) {
      const style = getComputedStyle(china);
      const mask = parseFloat(style.maskPosition || style.webkitMaskPosition);
      if (Number.isFinite(mask)) shown = Math.min(0.43, Math.max(0.25, 0.5 + (50 - mask) / maskSpan));
    }
    loader.dataset.driven = '';
    reveal(shown);
    timer = setTimeout(() => {
      retry.hidden = false;
      message.textContent = 'Ulanish cho‘zilmoqda…';
    }, 9000);
    resume();
  }

  function finish() {
    if (!active) return;
    active = false;
    clearTimeout(timer);
    cancelAnimationFrame(frame);
    loader.style.pointerEvents = 'none';
    retry.hidden = true;
    if (!reduced()) {
      reveal(1);
      if (draw && loader.hasAttribute('data-painted')) {
        try {
          draw((performance.now() - animationStart) / 1000, 1, anchor);
        } catch {
          releaseCup();
        }
      }
    }
    loader.style.opacity = '0';
    exitTimer = setTimeout(
      () => {
        loader.hidden = true;
        releaseCup();
      },
      reduced() ? 0 : 165,
    );
  }

  function fail() {
    if (!active) return;
    clearTimeout(timer);
    message.textContent = 'Sahifa yuklanmadi. Ulanishni tekshiring.';
    retry.hidden = false;
  }

  // A guest opening Home keeps the same WebGL context, pose and fill.
  // Auth links, Mini App launches and existing sessions still use finish().
  function take(host) {
    if (!active) return null;
    active = false;
    clearTimeout(timer);
    cancelAnimationFrame(frame);
    const state = {
      draw,
      time: draw ? (performance.now() - animationStart) / 1000 : 0,
      phase: reduced() ? 1 : shown,
      maskPosition,
    };
    if (draw) {
      host.prepend(draw.canvas);
      if (loader.hasAttribute('data-painted')) host.classList.add('painted');
      draw = null;
      delete loader.dataset.painted;
    }
    loader.hidden = true;
    return state;
  }
  window.cupLoader = { start, advance, finish, fail, take };
  document.addEventListener('visibilitychange', resume);
  motion.addEventListener('change', resume);
  start('Yuklanmoqda…');

  function script(src) {
    return new Promise((resolve, reject) => {
      const tag = document.createElement('script');
      tag.onload = resolve;
      tag.onerror = reject;
      tag.src = src;
      document.head.append(tag);
    });
  }

  function inTelegram() {
    if (
      window.Telegram?.WebApp ||
      window.TelegramWebviewProxy ||
      /[#?&]tgWebApp(Data|Version|Platform)=/.test(location.hash + location.search)
    )
      return true;
    try {
      return Boolean(JSON.parse(sessionStorage.getItem('__telegram__initParams'))?.tgWebAppData);
    } catch {
      return false;
    }
  }

  async function boot() {
    const styles = [...document.querySelectorAll('[data-entry-style]')];
    let loaded = 0;
    const themes = styles.map((link) =>
      new Promise((resolve, reject) => {
        link.onload = resolve;
        link.onerror = reject;
        link.media = 'all';
        if (link.sheet) resolve();
      }).then(() => advance(0.1 + (0.18 * ++loaded) / styles.length)),
    );
    const parsed = new Promise((resolve) => {
      if (document.readyState !== 'loading') resolve();
      else document.addEventListener('DOMContentLoaded', resolve, { once: true });
    });
    const telegram =
      inTelegram() && !window.Telegram?.WebApp ? script('https://telegram.org/js/telegram-web-app.js') : null;
    await Promise.all([parsed, telegram, ...themes]);
    document.documentElement.classList.remove('booting');
    for (const link of document.querySelectorAll('[data-entry]')) {
      await script(link.href);
      advance(progress + 0.045);
    }
    script('/app/games.js?v=14').catch(() => {});
  }
  boot().catch(fail);
})();
