// The marker signals a session change to other tabs. It contains no credential.
window.browserSession = (() => {
  'use strict';
  const marker = 'tc_session_version';
  const read = key => { try { return localStorage.getItem(key); } catch { return null; } };
  const remove = key => { try { localStorage.removeItem(key); } catch {} };
  let version = read(marker);
  let pending = null;
  let ended = false;
  const lock = task => navigator.locks ? navigator.locks.request('tc-browser-session', task) : task();

  function purge() {
    try {
      for (const key of Object.keys(localStorage)) {
        if (key.startsWith('tc_cache_') || key === 'tc_dev_role') remove(key);
      }
    } catch {}
  }
  purge();

  function mark(active) {
    purge();
    remove('tc_token');
    remove('tc_refresh_token');
    version = active ? crypto.randomUUID() : null;
    try {
      if (active) localStorage.setItem(marker, version);
      else remove(marker);
    } catch {}
  }

  async function post(path, body) {
    const controller = new AbortController();
    const timeout = setTimeout(() => controller.abort(), 30000);
    try {
      const res = await fetch('/api/auth/' + path, {
        method:'POST', credentials:'same-origin', cache:'no-store', signal:controller.signal,
        headers:{'Content-Type':'application/json','X-TC-Browser':'1'},
        body: body ? JSON.stringify(body) : undefined
      });
      if (!res.ok) throw Object.assign(new Error('Sessiya yangilanmadi'), {status:res.status});
      return (await res.json()).data;
    } finally { clearTimeout(timeout); }
  }

  async function bind(session) {
    if (!session?.token || !session.refreshToken) throw new Error('AUTH');
    const result = await post('browser/bind', {token:session.token, refreshToken:session.refreshToken});
    if (!result?.token) throw new Error('AUTH');
    mark(true);
    return result.token;
  }

  function resume() {
    if (pending) return pending;
    const expected = version;
    pending = lock(async () => {
      if (ended || version !== expected) throw new Error('AUTH');
      try {
        // Migrate existing clients once, under the same cross-tab lock as rotation.
        const legacy = read('tc_refresh_token');
        if (legacy && !read(marker)) {
          const rotated = await post('refresh', {refreshToken:legacy});
          return await bind({token:rotated.accessToken, refreshToken:rotated.refreshToken});
        }
        const result = await post('browser/resume');
        if (ended || expected !== version || !result?.token) throw new Error('AUTH');
        return result.token;
      } catch (error) {
        if ([401,403,404].includes(error.status) && !ended && expected === version) mark(false);
        throw error;
      }
    }).finally(() => { pending = null; });
    return pending;
  }

  function logout() {
    ended = true;
    return lock(async () => {
      const legacy = read('tc_refresh_token');
      const active = read(marker);
      try {
        if (active && active !== version) return;
        if (legacy) await post('logout', {refreshToken:legacy});
        await post('browser/logout');
      } finally {
        if (version === read(marker)) mark(false);
      }
    });
  }

  addEventListener('storage', event => {
    if ((event.key === marker || event.key === null) && read(marker) !== version) {
      ended = true;
      location.reload();
    }
  });
  addEventListener('pageshow', event => {
    if (event.persisted && version !== read(marker)) location.reload();
  });
  remove('tc_token');
  return {
    available: () => Boolean(version || read('tc_refresh_token')),
    save: session => lock(async () => { ended = false; return bind(session); }),
    resume, logout, purge
  };
})();
