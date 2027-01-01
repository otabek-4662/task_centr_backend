(() => {
  'use strict';
  const loader = document.getElementById('loader');
  const message = document.getElementById('loader-msg');
  const retry = document.getElementById('loader-retry');
  let timer, exitTimer, active;
  loader.dataset.driven = '';
  const motion = matchMedia('(prefers-reduced-motion: reduce)');
  function reducedMotion() {
    try { return motion.matches || localStorage.getItem('tc_anim_disabled') === '1'; }
    catch { return motion.matches; }
  }
  let failed = false;
  function syncMotion() {
    loader.toggleAttribute('data-still',reducedMotion());
    loader.toggleAttribute('data-paused',document.hidden || failed);
  }
  document.addEventListener('visibilitychange',syncMotion);
  motion.addEventListener('change',syncMotion);
  retry.classList.remove('boot-retry');
  let retrySession;
  retry.onclick = event => {
    event.preventDefault();
    if (retrySession) retrySession();
    else location.reload();
  };

  function start(label) {
    clearTimeout(timer);
    clearTimeout(exitTimer);
    active = true;
    failed = false;
    retrySession = null;
    retry.textContent = 'Qayta urinish';
    syncMotion();
    loader.dataset.loading = '';
    loader.hidden = false;
    loader.style.opacity = '1';
    loader.style.pointerEvents = '';
    retry.hidden = true;
    message.textContent = label;
    timer = setTimeout(() => {
      message.textContent = 'Ulanish cho‘zilmoqda…';
      retry.hidden = false;
    }, 9000);
  }
  function dismiss() {
    if (!active) return;
    active = false;
    clearTimeout(timer);
    loader.style.pointerEvents = 'none';
    loader.style.opacity = '0';
    exitTimer = setTimeout(() => {
      loader.hidden = true;
      delete loader.dataset.loading;
    }, reducedMotion() ? 0 : 165);
  }
  function fail() {
    if (!active) return;
    clearTimeout(timer);
    failed = true;
    syncMotion();
    message.textContent = 'Yuklanmadi. Ulanishni tekshirib, qayta urinib ko‘ring.';
    retry.hidden = false;
  }
  function byProgress(value) {
    if (value >= .58 && active && !retry.hidden) message.textContent = 'Ish maydoniga ulanmoqda…';
  }
  function loadScript(src) {
    return new Promise((resolve, reject) => {
      const script = document.createElement('script');
      script.onload = resolve;
      script.onerror = reject;
      script.src = src;
      document.head.append(script);
    });
  }

  // Optional sheets retain their DOM order, but do not request bytes until needed.
  // A shared promise prevents races when theme buttons are pressed repeatedly.
  const styleLoads = new WeakMap();
  function loadStyle(link) {
    if (styleLoads.has(link)) return styleLoads.get(link);
    const load = new Promise((resolve,reject) => {
      link.onload = resolve;
      link.onerror = () => reject(new Error('Stylesheet unavailable'));
      const href = link.getAttribute('data-href');
      if (href) link.href = href;
      link.media = 'all';
      if (link.sheet) resolve();
    });
    styleLoads.set(link,load);
    load.catch(() => { styleLoads.delete(link); if(link.getAttribute('data-href'))link.removeAttribute('href'); });
    return load;
  }
  function theme(name) {
    return Promise.all(Array.from(document.querySelectorAll('[data-entry-theme]'))
      .filter(link => link.getAttribute('data-entry-theme')===name).map(loadStyle));
  }
  function savedTheme() {
    try { return localStorage.getItem('tc_theme'); } catch { return null; }
  }
  function sessionRetry(text, label, action) {
    if (!active) start(text);
    clearTimeout(timer);
    failed = true;
    syncMotion();
    message.textContent = text;
    retry.textContent = label;
    retrySession = action;
    retry.hidden = false;
  }
  window.cupLoader = {theme,start, sessionRetry, advance:byProgress, finish:dismiss, fail, take() {
    if (!active) return null;
    active = false;
    clearTimeout(timer);
    loader.hidden = true;
    delete loader.dataset.loading;
    return {draw:null,time:0,phase:1,maskPosition:()=>'-6% 50%'};
  }};
  start('Yuklanmoqda…');

  async function boot() {
    const styles = Array.from(document.querySelectorAll('[data-entry-style]'),loadStyle);
    const parsed = document.readyState === 'loading'
      ? new Promise(ok => document.addEventListener('DOMContentLoaded',ok,{once:true})) : Promise.resolve();
    // Bridge prep needs the body, not computed CSS. Keep both tasks concurrent.
    // Only the persisted optional theme is needed at startup; new choices await
    // their sheets before the root theme changes.
    await Promise.all([parsed.then(() => Mobile.prepare()),theme(savedTheme()),...styles]);
    document.documentElement.classList.remove('booting');
    for (const link of document.querySelectorAll('[data-entry]')) await loadScript(link.href);
  }
  boot().catch(fail);
})();
