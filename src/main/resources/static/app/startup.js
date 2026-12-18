// Keep the first paint independent of the app, its themes and third-party scripts.
(() => {
  'use strict';
  const loader = document.getElementById('loader');
  const message = document.getElementById('loader-msg');
  const retry = document.getElementById('loader-retry');
  const motion = matchMedia('(prefers-reduced-motion: reduce)');
  let active, started, lastStep, progress, previous, frame, timer, exitTimer, draw;

  retry.classList.remove('boot-retry');
  retry.onclick = (event) => {
    event.preventDefault();
    location.reload();
  };

  function reduced() {
    return motion.matches || document.documentElement.classList.contains('no-animations');
  }

  function advance(value) {
    if (!active || progress >= value) return;
    progress = value;
    lastStep = performance.now();
  }

  function animate(now) {
    if (!active || document.hidden || reduced()) return;
    frame = requestAnimationFrame(animate);
    if (now - previous < 33) return;
    previous = now;
    // Approach the next milestone slowly during a stall. Only finish() can complete the bowl.
    const drift = Math.max(0, now - lastStep) / 3300;
    const target = progress + (0.945 - progress) * 0.5 * (1 - Math.exp(-drift));
    const elapsed = Math.max(0, now - started);
    try {
      draw(elapsed / 1000, target);
    } catch {
      cancelAnimationFrame(frame);
      releaseCup();
      return;
    }
    loader.dataset.painted = '';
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
      return;
    }
    try {
      if (draw) {
        frame = requestAnimationFrame(animate);
        return;
      }
      const { createCup } = await import('/app/cosmic-cup.js?v=1');
      if (!active || document.hidden || reduced() || draw) return;
      draw = createCup(loader);
      frame = requestAnimationFrame(animate);
    } catch {
      releaseCup();
      // The inline bowl continues to work without graphics acceleration.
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
    progress = 0.08;
    previous = 0;
    started = lastStep = performance.now();
    timer = setTimeout(() => {
      retry.hidden = false;
      message.textContent = 'Ulanish cho‘zilmoqda…';
    }, 9000);
    // Skip GPU initialization entirely on quick visits.
    setTimeout(resume, 190);
  }

  function finish() {
    if (!active) return;
    active = false;
    clearTimeout(timer);
    cancelAnimationFrame(frame);
    loader.style.pointerEvents = 'none';
    retry.hidden = true;
    if (draw && loader.hasAttribute('data-painted') && !reduced()) {
      try {
        draw((performance.now() - started) / 1000, 1);
      } catch {
        releaseCup();
      }
    }
    loader.style.opacity = '0';
    exitTimer = setTimeout(
      () => {
        loader.hidden = true;
        resume();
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

  window.cupLoader = { start, advance, finish, fail };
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
