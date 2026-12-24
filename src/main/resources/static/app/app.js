const tg = (window.Telegram && window.Telegram.WebApp) ? window.Telegram.WebApp : {};
const isTma = Boolean(tg && tg.initData && tg.initData.length > 0);
try {
  if (tg.ready) tg.ready();
  if (tg.expand) tg.expand();
} catch (e) {}

const appThemes = {
  light: { label: 'Oq minimal', icon: '☀️' },
  dark: { label: 'Qora shisha', icon: '🌙' },
  'gold-ai': { label: 'Royal Gold AI', icon: '👑' },
  eclipse: { label: 'ECLIPSE', icon: '✦' },
  lunar: { label: 'Oy ufqi', icon: '☾' },
  pixel: { label: 'Pixel 2000', icon: '👾' }
};

const eclipseOptions = {
  scene: 'Kosmik sahnani ko‘rsatish',
  bowl: 'Piyolani ko‘rsatish',
  orbit: 'Orbital halqalarni aylantirish',
  background: 'Fon va billurlar harakati',
  motion: 'Barcha animatsiyalar'
};

function readPreference(key) {
  try { return localStorage.getItem(key); } catch { return null; }
}

function applyAppTheme(name) {
  const theme = Object.hasOwn(appThemes, name) ? name : (tg.colorScheme === 'dark' ? 'dark' : 'light');
  const root = document.documentElement;
  const previous = root.dataset.theme;
  root.dataset.theme = theme;
  arrangeBoardFilters();
  if (previous && previous !== theme && !root.classList.contains('no-animations') && !matchMedia('(prefers-reduced-motion: reduce)').matches) {
    document.querySelector('.app-shell')?.animate?.([{ opacity: .85 }, { opacity: 1 }], { duration: 180, easing: 'ease-out' });
  }
  if (theme === 'eclipse' && !document.getElementById('ec-renderer')) {
    const fallback = document.querySelector('.ec-bowl-fallback');
    if (fallback) fallback.src = fallback.dataset.src;
    const script = document.createElement('script');
    script.id = 'ec-renderer';
    script.src = '/app/eclipse/scene.js?v=1';
    script.onerror = () => script.remove();
    document.head.appendChild(script);
  }
  const icon = document.getElementById('theme-btn-icon');
  if (icon) icon.textContent = appThemes[theme].icon;
  const button = document.getElementById('btn-theme-toggle');
  if (button) button.title = 'Mavzuni almashtirish · ' + appThemes[theme].label;
}

function setEclipseOption(option, enabled, persist = true) {
  if (!Object.hasOwn(eclipseOptions, option)) return;
  const root = document.documentElement;
  root.setAttribute('data-eclipse-' + option, enabled ? 'on' : 'off');
  if (option === 'motion') root.classList.toggle('no-animations', !enabled);
  if (persist) {
    try {
      if (option === 'motion') localStorage.setItem('tc_anim_disabled', enabled ? '0' : '1');
      else localStorage.setItem('tc_eclipse_' + option, enabled ? 'on' : 'off');
    } catch {}
  }
}

Object.keys(eclipseOptions).forEach(option => {
  const enabled = option === 'motion' ? readPreference('tc_anim_disabled') !== '1'
    : readPreference('tc_eclipse_' + option) !== 'off';
  setEclipseOption(option, enabled, false);
});
const compactBoard = matchMedia('(max-width: 760px)');
function arrangeBoardFilters() {
  const small = compactBoard.matches;
  const extra = document.getElementById('extra-filters');
  const sprint = document.querySelector('.sprint-filter-wrap');
  const direction = document.getElementById('filter-direction');
  if (!extra || !sprint || !direction) return;
  if (small) {
    extra.append(sprint, direction);
  } else {
    document.querySelector('.header-left').insertBefore(sprint, document.getElementById('live-indicator'));
    document.querySelector('.board-toolbar-actions').prepend(direction);
  }
}
const mobileControls = document.getElementById('mobile-app-controls');
const mobileHeaderActions = [
  '.header-left .ws-switcher',
  '.header-left [data-action="open-ws-modal"]',
  '#header-admin-btn',
  '.header-utility-group'
].map(selector => {
  const control = document.querySelector(selector);
  const home = document.createComment('desktop control');
  control.before(home);
  return { control, home };
});

function arrangeHeaderActions() {
  for (const { control, home } of mobileHeaderActions) {
    if (compactBoard.matches) mobileControls.append(control);
    else home.after(control);
  }
}

compactBoard.addEventListener('change', () => {
  arrangeBoardFilters();
  arrangeHeaderActions();
});
arrangeHeaderActions();
// Retired theme: move existing preferences to the supported dark theme.
if (readPreference('tc_theme') === 'anor') {
  try { localStorage.setItem('tc_theme', 'dark'); } catch {}
  applyAppTheme('dark');
} else {
  applyAppTheme(readPreference('tc_theme'));
}
document.addEventListener('visibilitychange', () => {
  document.documentElement.toggleAttribute('data-ec-paused', document.hidden);
});
if (tg.onEvent) tg.onEvent('themeChanged', () => {
  if (!readPreference('tc_theme')) applyAppTheme(null);
});

window.setTheme = function (name) {
  if (!Object.hasOwn(appThemes, name)) return;
  try { localStorage.setItem('tc_theme', name); } catch {}
  applyAppTheme(name);
  if (name === 'pixel') updateHeroLiveStats();
  showToast(appThemes[name].label + ' mavzusi tanlandi');
  haptic('impact', 'light');
  if (currentTab === 'profile') redrawProfilePreferences();
};

window.toggleTheme = function () {
  const themes = Object.keys(appThemes);
  const index = themes.indexOf(document.documentElement.dataset.theme);
  window.setTheme(themes[(index + 1) % themes.length]);
};

const API = location.origin;

function haptic(type, style) {
  try {
    if (!tg.HapticFeedback) return;
    if (type === 'impact') tg.HapticFeedback.impactOccurred(style);
    if (type === 'notification') tg.HapticFeedback.notificationOccurred(style);
    if (type === 'selection') tg.HapticFeedback.selectionChanged();
  } catch (e) {}
}

function tgAlert(msg) {
  try {
    if (isTma && tg.showAlert) {
      tg.showAlert(msg);
      return;
    }
  } catch (e) {}
  showErrorNotification(msg);
}

function tgConfirm(msg, callback) {
  try {
    if (isTma && tg.showConfirm) {
      tg.showConfirm(msg, callback);
      return;
    }
  } catch (e) {}
  const ok = window.confirm(msg);
  callback(ok);
}

function storageGet(key, callback) {
  let localVal = null;
  try { localVal = localStorage.getItem('tc_' + key); } catch (e) {}

  if (!isTma || !tg.CloudStorage || !tg.CloudStorage.getItem) {
    return callback(null, localVal);
  }

  let called = false;
  const timeoutId = setTimeout(() => {
    if (!called) {
      called = true;
      callback(null, localVal);
    }
  }, 350);

  try {
    tg.CloudStorage.getItem(key, (err, val) => {
      if (called) return;
      called = true;
      clearTimeout(timeoutId);
      if (!err && val !== undefined && val !== null && val !== '') {
        return callback(null, val);
      }
      callback(null, localVal);
    });
  } catch (e) {
    if (!called) {
      called = true;
      clearTimeout(timeoutId);
      callback(null, localVal);
    }
  }
}

function storageSet(key, val) {
  try { localStorage.setItem('tc_' + key, val); } catch (e) {}
  try {
    if (isTma && tg.CloudStorage && tg.CloudStorage.setItem) {
      tg.CloudStorage.setItem(key, val);
    }
  } catch (e) {}
}

// ===== Global State =====
let token = null;
let sessionEpoch = 0;

function isTokenExpiredOrNear(tokenStr) {
  if (!tokenStr) return true;
  try {
    const payload = JSON.parse(atob(tokenStr.split('.')[1]));
    if (!payload.exp) return false;
    return (payload.exp * 1000 - Date.now()) < 60000;
  } catch (e) {
    return true;
  }
}

let authMode = 'login'; // 'login' | 'register'
let currentUser = null;
let currentUserId = null;
let currentWsId = null;
let boardLoadVersion = 0;
let allWorkspaces = [];
let colsData = [];
let tasksData = [];
let workspaceMembers = [];
let workspaceLabels = [];
let workspaceDirections = [];
let workspaceSprints = [];
let currentTaskId = null;
let sheetRevision = 0;
let currentFilter = 'all';
let searchQuery = '';
let selectedSprintFilter = '';
let selectedDirectionFilter = '';
let selectedLabelFilter = '';
let currentTab = 'board';
let sortPrefs = {};
let botUsername = '';

// Chat state
let chatChannel = 'public'; // 'public' | 'direct'
let activeChatPartner = null; // { id, name, fullName }
let chatReplyToId = null;
let chatUsers = [];

const urlParams = new URLSearchParams(window.location.search);
let initialTaskId = urlParams.get('task');
if (!initialTaskId && tg.initDataUnsafe?.start_param?.startsWith('task_')) {
  initialTaskId = tg.initDataUnsafe.start_param.substring(5);
}

const urlToken = urlParams.get('token') || urlParams.get('jwt');
if (urlToken) {
  token = urlToken;
  try {
    const cleanUrl = new URL(window.location.href);
    cleanUrl.searchParams.delete('token');
    cleanUrl.searchParams.delete('jwt');
    window.history.replaceState({}, document.title, cleanUrl.toString());
  } catch (e) {}
}

let toastTimer, errorTimer;
function showToast(msg) {
  clearTimeout(toastTimer);
  let t = document.getElementById('toast');
  if (!t) {
    t = document.createElement('div');
    t.id = 'toast';
    t.style = 'position:fixed;bottom:24px;left:50%;transform:translateX(-50%);background:var(--text-color);color:var(--bg-color);padding:10px 18px;border-radius:999px;font-size:13.5px;font-weight:600;box-shadow:0 8px 24px rgba(0,0,0,0.22);z-index:99999;transition:opacity 0.25s;opacity:0;pointer-events:none;';
    document.body.appendChild(t);
  }
  t.textContent = msg;
  t.style.opacity = '1';
  toastTimer = setTimeout(() => { t.style.opacity = '0'; }, 2400);
}

function showErrorNotification(msg) {
  haptic('notification', 'error');
  let t = document.getElementById('error-toast');
  if (!t) {
    t = document.createElement('div');
    t.id = 'error-toast';
    t.style = 'position:fixed;top:12px;left:50%;transform:translateX(-50%);background:#ef4444;color:#fff;padding:11px 18px;border-radius:12px;font-size:13.5px;box-shadow:0 6px 20px rgba(239,68,68,0.35);z-index:99999;transition:opacity 0.3s,top 0.3s;opacity:0;pointer-events:none;max-width:90%;text-align:center;font-weight:600;line-height:1.4;white-space:pre-wrap;';
    document.body.appendChild(t);
  }
  t.textContent = msg;
  t.style.top = '18px';
  t.style.opacity = '1';
  clearTimeout(errorTimer);
  errorTimer = setTimeout(() => {
    t.style.opacity = '0';
    t.style.top = '-50px';
  }, 4000);
}

const colors = ['#1B4B66', '#D4AF37', '#C1440E', '#15803D', '#2563EB', '#9333EA', '#0D9488'];
function getColColor(str) {
  let hash = 0;
  const s = String(str || '');
  for (let i = 0; i < s.length; i++) hash = s.charCodeAt(i) + ((hash << 5) - hash);
  return colors[Math.abs(hash) % colors.length];
}

function getInitials(name) {
  if (!name) return '?';
  const parts = String(name).trim().split(/\s+/).filter(Boolean);
  if (!parts.length) return '?';
  return (parts[0][0] + (parts[1] ? parts[1][0] : '')).toUpperCase();
}

function formatLastSeen(isoStr) {
  if (!isoStr) return 'Yaqinda';
  try {
    const d = new Date(isoStr);
    const now = new Date();
    const diffMs = now - d;
    const diffMins = Math.floor(diffMs / 60000);
    if (diffMins < 2) return 'Hozirgina';
    if (diffMins < 60) return `${diffMins} daqiqa oldin`;
    const isToday = d.toDateString() === now.toDateString();
    const timeStr = d.toLocaleTimeString([], { hour: '2-digit', minute: '2-digit' });
    if (isToday) return `Bugun ${timeStr}`;
    const yesterday = new Date(now);
    yesterday.setDate(yesterday.getDate() - 1);
    if (d.toDateString() === yesterday.toDateString()) return `Kecha ${timeStr}`;
    return d.toLocaleDateString([], { month: 'short', day: 'numeric' }) + ' ' + timeStr;
  } catch (e) {
    return 'Yaqinda';
  }
}

// ===== Token Refresh & API Client =====
async function refreshAuthToken() {
  const epoch = sessionEpoch;
  const access = await browserSession.resume();
  if (epoch !== sessionEpoch) throw new Error('AUTH');
  token = access;
  return token;
}

async function api(path, opts = {}, retry = true) {
  const { silent = false, ...fetchOptions } = opts;
  const epoch = sessionEpoch;
  const controller = new AbortController();
  const id = setTimeout(() => controller.abort(), 50000);
  try {
    const isFormData = opts.body instanceof FormData;
    const headers = {
      ...(isFormData ? {} : { 'Content-Type': 'application/json' }),
      ...(token && { Authorization: 'Bearer ' + token }),
      ...(opts.headers || {})
    };
    const res = await fetch(API + path, {
      ...fetchOptions,
      signal: controller.signal,
      headers
    });
    clearTimeout(id);
    if (epoch !== sessionEpoch) throw new Error('AUTH');

    if (res.status === 401) {
      if (retry && !path.includes('/auth/telegram') && !path.includes('/auth/refresh') && !path.includes('/auth/login')) {
        try {
          await refreshAuthToken();
          return api(path, opts, false);
        } catch (e) {
          throw new Error('AUTH');
        }
      }
      throw new Error('AUTH');
    }

    if (!res.ok) {
      const txt = await res.text();
      let errMsg = 'Xatolik (' + res.status + ')';
      try {
        const parsed = JSON.parse(txt);
        errMsg = parsed.message || parsed.error || txt;
        if (Array.isArray(parsed.fieldErrors) && parsed.fieldErrors.length) {
          errMsg += '\n' + parsed.fieldErrors.map(item => item.field + ': ' + item.message).join('\n');
        } else if (parsed.data && typeof parsed.data === 'object') {
          const details = Object.entries(parsed.data).map(([k, v]) => `${k}: ${v}`).join('\n');
          if (details) errMsg += '\n' + details;
        }
      } catch (e) {
        if (txt) errMsg = txt;
      }
      if (!silent) showErrorNotification(errMsg);
      const err = new Error(errMsg);
      err.status = res.status;
      err.isHandled = true;
      throw err;
    }
    if (res.status === 204) return null;
    const contentType = res.headers.get('content-type') || '';
    if (contentType.includes('application/json')) {
      return res.json();
    }
    return res.text();
  } catch (err) {
    clearTimeout(id);
    if (err.name === 'AbortError') {
      if (!silent) showErrorNotification('So\'rov vaqti tugadi (Timeout)');
      throw new Error('Timeout');
    }
    if (!silent && !err.isHandled && err.message !== 'AUTH' && err.message !== 'AUTH_FATAL') {
      showErrorNotification(err.message);
      err.isHandled = true;
    }
    throw err;
  }
}

const endpoints = {
  workspaces: '/api/workspaces',
  board: (ws, sprintId) => `/api/workspaces/${ws}/board${sprintId ? `?sprintId=${encodeURIComponent(sprintId)}` : ''}`,
  columns: (ws) => `/api/workspaces/${ws}/columns`,
  tasks: (ws) => `/api/workspaces/${ws}/tasks`,
  taskMove: (ws, id) => `/api/workspaces/${ws}/tasks/${id}/reorder`,
  taskDetails: (ws, id) => `/api/workspaces/${ws}/tasks/${id}`,
  comments: (id) => `/api/tasks/${id}/comments`,
  members: (ws) => `/api/workspaces/${ws}/members`,
  labels: (ws) => `/api/workspaces/${ws}/labels`,
  directions: (ws) => `/api/workspaces/${ws}/directions`,
  sprints: (ws) => `/api/workspaces/${ws}/sprints`,
  backlog: (ws) => `/api/workspaces/${ws}/backlog?size=100`,
};


const telegramAuth = '/api/v2/auth/telegram';

async function storeSession(session) {
  const epoch = ++sessionEpoch;
  const access = await browserSession.save(session);
  if (epoch !== sessionEpoch) throw new Error('AUTH');
  token = access;
}

function telegramSession(result) {
  if (result.token) return result;
  authFlow.accept(result);
  throw new Error('AUTH');
}

async function miniAppLogin() {
  const result = await api(telegramAuth + '/mini-app', {
    method: 'POST', body: JSON.stringify({ initData: tg.initData })
  }, false);
  const flow = result.data;
  return telegramSession(flow);
}

async function initCore() {
  if (!token && browserSession.available() && location.hash !== '#telegramLogin') {
    try { await refreshAuthToken(); } catch (e) { if (!isTma) throw e; }
  }
  if (location.hash === '#telegramLogin') {
    history.replaceState(null, '', location.pathname + location.search);
    const result = await api(telegramAuth + '/options', {}, false);
    await storeSession(telegramSession(result.data));
  } else if (isTma && (!token || isTokenExpiredOrNear(token))) {
    try {
      if (!token) throw new Error('AUTH');
      await refreshAuthToken();
    } catch {
      await storeSession(await miniAppLogin());
    }
  }

  if (!token) {
    throw new Error('AUTH');
  }

  window.cupLoader.advance(.58);
  // 2. Verify session via /api/me
  const meRes = await api('/api/me');
  currentUser = meRes?.data || meRes;
  currentUserId = currentUser?.id;
  updateSidebarUser();
  window.cupLoader.advance(.69);
  initWebSocket();
  refreshNotificationsBadge();

  try {
    const configRes = await api('/api/v1/config/public', {}, false);
    botUsername = configRes?.data?.botUsername || configRes?.botUsername || botUsername;
  } catch (e) {}

  window.cupLoader.advance(.76);
  await loadWorkspacesList();
}

function updateSidebarUser() {
  if (!currentUser) return;
  const av = document.getElementById('sidebar-avatar');
  const nm = document.getElementById('sidebar-username');
  const rl = document.getElementById('sidebar-userrole');
  const displayName = currentUser.fullName || currentUser.name || 'Foydalanuvchi';
  const initials = getInitials(displayName);
  if (av) av.textContent = initials;
  if (nm) nm.textContent = displayName;
  const devRole = (currentUser.statusNickname ? ('🏆 ' + currentUser.statusNickname) : ('@' + (currentUser.name || 'user')));
  if (rl) rl.textContent = devRole;

  const greetEl = document.getElementById('hero-greeting-badge');
  if (greetEl) greetEl.textContent = `Assalomu alaykum, ${displayName}!`;
  const rankEl = document.getElementById('hero-rank-pill');
  if (rankEl) rankEl.textContent = '🏆 ' + (currentUser.statusNickname || "O'zimizdan");

  const isAdmin = currentUser?.role === 'ADMIN' || currentUser?.role === 'SUPER_ADMIN';
  const adminNav = document.getElementById('nav-item-admin');
  const adminMobileNav = document.getElementById('mobile-tab-admin');
  const headerAdminBtn = document.getElementById('header-admin-btn');
  if (adminNav) adminNav.style.display = isAdmin ? 'flex' : 'none';
  if (adminMobileNav) adminMobileNav.style.display = isAdmin ? 'flex' : 'none';
  if (headerAdminBtn) headerAdminBtn.style.display = isAdmin ? 'inline-flex' : 'none';
}

const reads = new Map();
function latestRead(area) {
  const id = Symbol(area);
  reads.set(area, id);
  const epoch = sessionEpoch;
  return () => reads.get(area) === id && epoch === sessionEpoch;
}

function pageButtons(container, page, total, load) {
  if (!(total > 1)) return;
  const nav = document.createElement('nav');
  nav.className = 'detail-actions';
  nav.setAttribute('aria-label', 'Sahifalar');
  for (const delta of [-1, 1]) {
    const button = document.createElement('button');
    button.type = 'button';
    button.className = 'btn-chip-action';
    button.textContent = delta < 0 ? 'Oldingi' : 'Keyingi';
    button.disabled = page + delta < 0 || page + delta >= total;
    button.onclick = () => load(page + delta);
    if (delta > 0) nav.append(document.createTextNode((page + 1) + ' / ' + total));
    nav.append(button);
  }
  container.append(nav);
}

function guardAction(button, action) {
  return async () => {
    if (!button || button.disabled) return;
    button.disabled = true;
    try { await action(); }
    catch (e) { if (!e.isHandled) showErrorNotification(e.message); }
    finally { button.disabled = false; }
  };
}

async function loadWorkspacesList(preferredWsId = null) {
  const current = latestRead('workspaces');
  const rows = new Map();
  for (let page = 0; ; page++) {
    const {data} = await api(endpoints.workspaces + '?size=100&sort=createdAt,desc&sort=id,asc&page=' + page);
    if (!current()) return;
    const batch = data?.content || data || [];
    batch.forEach(ws => rows.set(ws.id, ws));
    if (!batch.length || !(page + 1 < data.totalPages)) break;
  }
  allWorkspaces = [...rows.values()];

  const selMobile = document.getElementById('ws');
  const selDesktop = document.getElementById('ws-desktop');
  const statsSel = document.getElementById('stats-ws');

  if (!allWorkspaces.length) {
    // Automatically create a starter workspace if user has none!
    try {
      const created = await api(endpoints.workspaces, {
        method: 'POST',
        body: JSON.stringify({
          title: 'Mening Loyiham',
          description: 'Asosiy ishchi maydon',
          bgColor: '#4f46e5',
          initDefaultColumns: true
        })
      });
      if (created?.data) allWorkspaces = [created.data];
    } catch (e) {}
  }

  [selMobile, selDesktop, statsSel].forEach(sel => {
    if (!sel) return;
    sel.innerHTML = '';
    allWorkspaces.forEach(w => {
      const opt = document.createElement('option');
      opt.value = w.id;
      opt.textContent = w.title || w.name;
      sel.appendChild(opt);
    });
  });


  window.cupLoader.advance(.85);
  const stored = key => new Promise(resolve => storageGet(key, (_, value) => resolve(value)));
  const [val, savedSort] = await Promise.all([stored('last_ws_id'), stored('sort_prefs')]);
  if (!current()) return;
  let targetWsId = preferredWsId || (allWorkspaces[0] && allWorkspaces[0].id);
  if (initialTaskId) {
    try {
      const tRes = await api(`/api/tasks/${initialTaskId}`);
      if (tRes && tRes.data) targetWsId = tRes.data.workspaceId;
    } catch (e) {
      tgAlert("Vazifa topilmadi yoki ko'rish uchun ruxsat yo'q.");
      initialTaskId = null;
    }
  } else if (val && allWorkspaces.some(w => w.id === val)) {
    targetWsId = val;
  }

  if (!current()) return;
  if (targetWsId) {
    if (selMobile) selMobile.value = targetWsId;
    if (selDesktop) selDesktop.value = targetWsId;
    if (statsSel) statsSel.value = targetWsId;
    if (savedSort) {
      try { sortPrefs = JSON.parse(savedSort); } catch {}
    }
    window.cupLoader.advance(.9);
    await loadBoard(targetWsId);
    if (current() && targetWsId === currentWsId && initialTaskId) {
      openSheet('view', initialTaskId);
      initialTaskId = null;
    }
  }
}

function selectWorkspace(wsId) {
  if (!wsId) return;
  reads.delete('workspaces');
  if (wsId !== currentWsId && document.getElementById('bottom-sheet')?.classList.contains('active')) closeSheet();
  const selMobile = document.getElementById('ws');
  const selDesktop = document.getElementById('ws-desktop');
  const statsSel = document.getElementById('stats-ws');
  if (selMobile) selMobile.value = wsId;
  if (selDesktop) selDesktop.value = wsId;
  if (statsSel) statsSel.value = wsId;
  selectedSprintFilter = '';
  const loaded = loadBoard(wsId);
  if (currentTab === 'sprints') loadSprintsTab();
  if (currentTab === 'stats') loadStats();
  if (currentTab === 'workspace') loadWorkspaceSettingsTab();
  return loaded;
}
window.selectWorkspace = selectWorkspace;
window.loadBoard = loadBoard;
window.refreshCurrentBoard = function () { if (currentWsId) loadBoard(currentWsId); };
window.editCurrentTask = function () { if (currentTaskId) openSheet('edit', currentTaskId); };

function hideLoader() {
  window.cupLoader.finish();
}

// The public tour uses its own native scroll area. Workspace scroll, auth deep
// links and task sheet history never drive the animation.
const home = document.getElementById('home-view');
const homeBack = document.querySelector('.entry-home');
let homeTrigger;
const homeTour = (() => {
  const host = home.querySelector('#home-cinema');
  const art = home.querySelector('.home-illustration');
  const poster = home.querySelector('.home-poster');
  const chapters = [...home.querySelectorAll('.home-track button')];
  const title = home.querySelector('.home-text h1');
  const label = home.querySelector('.home-label span');
  const description = home.querySelector('.home-text p');
  const main = home.querySelector('.home-primary');
  const alt = home.querySelector('.home-secondary');
  const pause = home.querySelector('.home-pause');
  const media = matchMedia('(prefers-reduced-motion: reduce)');
  const slides = [
    ['✦', 'Bir piyola', 'choy ustida.', 'Jamoa bilan ishni rejalang,', 'taqsimlang va natijani kuzating.'],
    [
      '01  /  REJA',
      'Bir maqsad,',
      'uch vazifa.',
      'Juma kungi taqdimot uchun',
      'har bir vazifaga mas’ul belgilang.',
    ],
    [
      '02  /  JARAYON',
      'Kim nima',
      'qilyapti?',
      'Reja va slaydlar tayyor. Madina',
      'taqdimotga tayyorlanyapti.',
    ],
    [
      '03  /  NATIJA',
      'Taqdimot',
      'tayyor.',
      'Jamoa uchala vazifani ham bajardi.',
      'Endi navbat sizning jamoangizga.',
    ],
  ];
  let paused,
    current = -1,
    frame = 0,
    last = 0,
    progress = 0,
    target = 0,
    scene,
    handoff,
    anchor,
    time = 0,
    phase = 1,
    loading = false;
  const pointer = { x: 0, y: 0 };
  const sceneVisible = () => !home.hidden && !document.hidden && !home.querySelector('dialog[open]');
  function action(button, text, arrow, step) {
    const moves = typeof step === 'number';
    button.dataset.action = moves ? 'home-step' : 'home-auth';
    if (moves) button.removeAttribute('aria-haspopup');
    else button.setAttribute('aria-haspopup', 'dialog');
    delete button.dataset.step;
    delete button.dataset.mode;
    button.dataset[moves ? 'step' : 'mode'] = step;
    button.querySelector('span').textContent = text;
    button.querySelector('b').dataset.dir = arrow;
  }
  function chapter(index) {
    if (index === current) return;
    const [eyebrow, line1, line2, body1, body2] = slides[index];
    home.dataset.step = String(index);
    label.textContent = eyebrow;
    title.querySelector('span').textContent = line1;
    title.querySelector('i').textContent = line2;
    description.replaceChildren(body1, document.createElement('br'), body2);
    if (index === 0 || index === 3) {
      action(main, 'Ro‘yxatdan o‘tish', 'right', 'register');
      if (index === 0) action(alt, 'Qanday ishlaydi?', 'down', 1);
      else action(alt, 'Boshidan', 'up', 0);
    } else {
      action(main, index === 1 ? 'Jarayonni ko‘rish' : 'Natijani ko‘rish', 'down', index + 1);
      action(alt, 'Kirish', 'diagonal', 'login');
    }
    if (!paused && current !== -1) {
      home.querySelector('.home-text').animate?.(
        [
          { opacity: 0.32, transform: 'translateY(5px)' },
          { opacity: 1, transform: 'none' },
        ],
        { duration: 210, easing: 'ease-out' },
      );
    }
    current = index;
    chapters.forEach((button, i) => {
      if (i === index) button.setAttribute('aria-current', 'step');
      else button.removeAttribute('aria-current');
    });
  }
  function queue() {
    if (!frame && sceneVisible()) frame = requestAnimationFrame(tick);
  }
  function stop() {
    cancelAnimationFrame(frame);
    frame = last = 0;
    pointer.x = pointer.y = 0;
  }
  function fallback() {
    scene = null;
    host.replaceChildren();
    host.classList.remove('painted');
    handoff = null;
    poster.classList.add('complete');
  }
  function tick(now) {
    frame = 0;
    if (!sceneVisible()) return;
    const elapsed = last ? now - last : 33;
    if (elapsed < 32 && !paused) {
      queue();
      return;
    }
    const dt = Math.min(0.09, elapsed / 1000);
    last = now;
    const before = progress;
    progress = paused ? Math.round(target) : progress + (target - progress) * (1 - Math.exp(-dt * 16));
    if (Math.abs(progress - target) < 0.0005) progress = target;
    chapter(Math.round(progress));
    if (before !== progress || !chapters[0].style.length) {
      chapters.forEach((button, i) => {
        const fill = i === 3 ? Math.max(0, 1 - (3 - progress) * 3) : Math.min(1, Math.max(0, progress - i));
        button.style.setProperty('--fill', fill);
      });
    }
    // Finish the cup from the loader's real position even on a slow
    // timeline download. Navigation never waits for the animation.
    if (!paused) time += dt;
    phase = paused || progress > 0.005 ? 1 : Math.min(1, phase + dt * 0.68);
    try {
      if (scene)
        scene(time, phase, anchor, progress, paused ? 1 : 1 - Math.exp(-dt * 6), paused ? null : pointer);
      else if (handoff?.draw) handoff.draw(time, phase, anchor);
      else if (handoff) poster.style.setProperty('--mask-position', handoff.maskPosition(phase));
      if (scene || handoff?.draw) host.classList.add('painted');
    } catch {
      fallback();
    }
    if (!paused && (scene || handoff?.draw || phase < 1 || progress !== target)) queue();
  }
  function readScroll() {
    if (home.hidden) return;
    const range = Math.max(1, home.scrollHeight - home.clientHeight);
    target = Math.max(0, Math.min(3, (3 * home.scrollTop) / range));
    queue();
  }
  function resize() {
    if (home.hidden) return;
    const bounds = art.getBoundingClientRect(),
      root = host.getBoundingClientRect();
    anchor = {
      size: bounds.width,
      x: bounds.left + bounds.width / 2 - root.left,
      y: bounds.top + bounds.height / 2 - root.top,
    };
    readScroll();
  }
  function go(i) {
    if (home.hidden || !chapters[i]) return;
    home.scrollTo({
      top: ((home.scrollHeight - home.clientHeight) * i) / 3,
      behavior: paused ? 'instant' : 'smooth',
    });
  }
  function setPause(value) {
    paused = value;
    if (paused) home.classList.remove('home-intro');
    home.classList.toggle('home-still', paused);
    pause.setAttribute('aria-label', paused ? 'Animatsiyani davom ettirish' : 'Animatsiyani to‘xtatish');
    last = 0;
    queue();
  }
  const preferredStill = () =>
    media.matches || readPreference('tc_anim_disabled') === '1' || readPreference('tc_auth_reduced') === '1';
  media.addEventListener('change', () => setPause(preferredStill()));
  document.addEventListener('visibilitychange', () => (sceneVisible() ? queue() : stop()));
  home.addEventListener('scroll', readScroll, { passive: true });
  home.addEventListener(
    'pointermove',
    (event) => {
      if (event.pointerType !== 'mouse' || paused || !scene || innerWidth < 920 || innerHeight > innerWidth)
        return;
      pointer.x = (2 * event.clientX) / innerWidth - 1;
      pointer.y = (2 * event.clientY) / innerHeight - 1;
    },
    { passive: true },
  );
  home.addEventListener('pointerleave', () => {
    pointer.x = pointer.y = 0;
  });
  home.addEventListener('keydown', (event) => {
    if (!sceneVisible() || event.altKey || event.metaKey || event.ctrlKey) return;
    const destination = {
      ArrowUp: current - 1,
      ArrowDown: current + 1,
      PageUp: current - 1,
      PageDown: current + 1,
      Home: 0,
      End: 3,
    }[event.key];
    if (!Number.isInteger(destination)) return;
    event.preventDefault();
    go(Math.max(0, Math.min(3, destination)));
  });
  if (window.ResizeObserver) {
    const observer = new ResizeObserver(resize);
    observer.observe(art);
    observer.observe(host);
  } else window.addEventListener('resize', resize);

  async function mount() {
    if (scene || loading) return;
    loading = true;
    try {
      const { createScene } = await import('/app/home-orbit.js?v=1');
      if (home.hidden) return;
      scene = createScene(host, document.querySelector('#loader .launch-china'), handoff?.draw);
      handoff = null;
      queue();
      document.fonts.ready.then(queue);
    } catch {
      fallback();
    } finally {
      loading = false;
    }
  }
  function show() {
    if (paused === undefined) {
      setPause(preferredStill());
      if (!paused) {
        home.classList.add('home-intro');
        setTimeout(() => home.classList.remove('home-intro'), 850);
      }
    }
    if (!poster.children.length) {
      const sky = document.querySelector('#loader .launch-sky').cloneNode(false);
      const still = document.querySelector('#loader .launch-china').cloneNode(false);
      still.removeAttribute('style');
      poster.append(sky, still);
    }
    const transfer = window.cupLoader.take(host);
    if (transfer) {
      handoff = transfer;
      time = transfer.time;
      phase = transfer.phase;
      poster.style.setProperty('--mask-position', transfer.maskPosition(phase));
    }
    resize();
    mount();
  }
  function destroy() {
    home.hidden = true;
    stop();
    fallback();
  }
  return { show, stop, queue, go, destroy, toggle: () => setPause(!paused) };
})();

function goHomeStep(index) {
  homeTour.go(index);
}

function showHome() {
  entry.style.display = 'none';
  loginForm.reset();
  setPasswordVisible(false);
  [loginName, loginPassword, invitation].forEach(clearEntryError);
  document.title = 'Choylashamiz — Jamoa uchun ish maydoni';
  home.hidden = false;
  homeTour.show();
}

const homeMethods = home.querySelector('.home-methods');
function showHomeMethods(mode, trigger) {
  if (home.hidden || homeMethods.open || !['login', 'register'].includes(mode)) return;
  if (!homeMethods.showModal) return openHomeAuth(mode, trigger);
  homeTrigger = trigger;
  homeMethods.dataset.mode = mode;
  const register = mode === 'register';
  homeMethods.querySelector('#method-title').textContent = register ? 'Ro‘yxatdan o‘tish' : 'Hisobga kirish';
  homeMethods.querySelector('#method-hint').textContent = register
    ? 'Ro‘yxatdan o‘tish usulini tanlang'
    : 'Kirish usulini tanlang';
  homeTour.stop();
  homeMethods.showModal();
}
function selectHomeMethod(method) {
  if (!homeMethods.open || !['password', 'gmail'].includes(method)) return;
  homeMethods.close();
  openHomeAuth(homeMethods.dataset.mode, homeTrigger);
  if (method === 'gmail') authFlow.action('gmail');
}
homeMethods.addEventListener('close', () => {
  if (home.hidden) return;
  homeTrigger?.focus({ preventScroll: true });
  homeTour.queue();
});
homeMethods.addEventListener('click', (event) => {
  if (event.target !== homeMethods) return;
  const bounds = homeMethods.getBoundingClientRect();
  if (
    event.clientX < bounds.left ||
    event.clientX > bounds.right ||
    event.clientY < bounds.top ||
    event.clientY > bounds.bottom
  )
    homeMethods.close();
});

function openHomeAuth(mode, trigger) {
  if (mode !== 'login' && mode !== 'register') return showHome();
  if (trigger) {
    homeTrigger = trigger;
    history.pushState({ tcEntry: mode }, '');
  }
  homeTour.stop();
  home.hidden = true;
  homeBack.hidden = false;
  authMode = mode;
  showAuthScreen();
  entry.scrollTop = 0;
  entryTitle.focus({ preventScroll: true });
}

window.addEventListener('popstate', event => {
  if (token || isTma || loginBusy || authFlow.open()) return;
  if (!home.hidden && event.state?.tcEntry) {
    openHomeAuth(event.state.tcEntry);
  } else if (!homeBack.hidden && entry.style.display !== 'none') {
    showHome();
    const fallback = home.querySelector('[data-mode="login"]');
    (homeTrigger || fallback).focus({preventScroll:true});
  }
});

async function init() {
  window.cupLoader.advance(.48);
  // Only public navigation hints cross sites. The challenge and cookies start here.
  const step = new Map([['#gmail','gmail'],['#register-gmail','gmail'],['#reset','reset'],['#login','login'],['#register','login']]).get(location.hash);
  const callback = location.hash === '#telegramLogin';
  if(location.hash==='#passwordChanged'){
    history.replaceState(null,'',location.pathname);
    showAuthScreen();
    loginError.textContent='Parol muvaffaqiyatli yangilandi. Barcha sessiyalar tugatildi. Yangi parol bilan qayta kiring.';
    return;
  }
  if (location.hash === '#logoutFailed') {
    history.replaceState(null, '', location.pathname);
    showAuthScreen();
    loginError.textContent = 'Server sessiyasi yopilgani tasdiqlanmadi. Ulangach boshqa qurilmadan sessiyani tugating.';
    return;
  }
  if (location.hash === '#telegramRetry') {
    history.replaceState(null, '', location.pathname + location.search);
    showAuthScreen();
    loginError.textContent = 'Telegram tasdig‘i tugamadi. Telegram orqali qayta kiring.';
    return;
  }
  if (step) {
    const register = location.hash === '#register-gmail' || location.hash === '#register';
    history.replaceState(null, '', location.pathname + location.search);
    showAuthScreen();
    if (register) switchAuthMode('register');
    if (step !== 'login') authFlow.action(step);
    return;
  }
  // Never intercept a session, a Mini App launch or a targeted link.
  if (!token && !browserSession.available() && !isTma && !initialTaskId && !location.hash
      && !['invite','inviteToken','tgWebAppStartParam'].some(key => urlParams.has(key))) {
    if (history.state?.tcEntry) openHomeAuth(history.state.tcEntry);
    else showHome();
    return;
  }
  try {
    await initCore();
    displayEntry(false);
    hideLoader();
  } catch (e) {
    hideLoader();
    showAuthScreen();
    if (callback && !authFlow.open()) loginError.textContent = 'Telegram tasdig‘i tugamadi. Telegram orqali qayta kiring.';
    else if (e.message !== 'AUTH' && e.message !== 'AUTH_FATAL') loginError.textContent = 'Ulanib bo‘lmadi. Sahifani yangilab ko‘ring.';
  }
}

const entry = document.getElementById('login-view');
const loginForm = document.getElementById('entry-form');
const loginName = document.getElementById('login-username');
const loginPassword = document.getElementById('login-password');
const invitation = document.getElementById('register-invite-token');
const loginError = document.getElementById('login-error');
const entryTitle = document.getElementById('entry-title');
let loginBusy = false;

function displayEntry(visible) {
  entry.style.display = visible ? 'block' : 'none';
  for (const id of ['app-shell', 'bottom-sheet']) document.getElementById(id).inert = visible;
  if (!visible) {
    if (history.state?.tcEntry) history.replaceState(null, '');
    homeTour.destroy();
    homeBack.hidden = true;
    homeTrigger = null;
    document.getElementById('workspace-fonts').media = 'all';
    loginForm.reset();
    document.title = 'Choylashamiz — Ish maydoni';
  }
}

function showAuthScreen() {
  hideLoader();
  displayEntry(true);
  switchAuthMode(authMode);
  if (isTma && tg.MainButton) {
    if (!authFlow.open()) tg.MainButton.show();
    tg.MainButton.offClick(handleLogin);
    tg.MainButton.onClick(handleLogin);
  }
}

function setPasswordVisible(show) {
  loginPassword.type = show ? 'text' : 'password';
  entry.querySelector('.entry-eye').setAttribute('aria-pressed', String(show));
}

function clearEntryError(field) {
  field.removeAttribute('aria-invalid');
  const error = document.getElementById(field.getAttribute('aria-describedby').split(' ').pop());
  error.textContent = '';
  loginError.textContent = '';
}

function fieldError(field, message) {
  if (field === invitation) field.closest('details').open = true;
  const id = field.getAttribute('aria-describedby').split(' ').pop();
  document.getElementById(id).textContent = message;
  field.setAttribute('aria-invalid', 'true');
  field.focus();
  field.scrollIntoView({block:'nearest'});
}

const passwordHint = document.getElementById('entry-hint');

function updatePasswordHint() {
  if (authMode !== 'register') return;
  const password = loginPassword.value;
  const checks = authFlow.passwordChecks(password);
  for (const item of passwordHint.children) {
    const status = !password ? 'empty' : checks[item.dataset.rule] ? 'pass' : 'fail';
    if (item.dataset.status === status) continue;
    item.dataset.status = status;
    item.firstElementChild.textContent = status === 'pass' ? 'Bajarildi. ' :
      status === 'fail' ? 'Bajarilmadi. ' : '';
  }
}

for (const event of ['input', 'change', 'focus']) {
  loginPassword.addEventListener(event, updatePasswordHint);
}
window.addEventListener('pageshow', updatePasswordHint);

function updateSubmitLabel() {
  const registration = authMode === 'register';
  document.querySelector('#btn-auth-submit span').textContent = loginBusy
    ? 'Kuting…' : registration ? 'Ro‘yxatdan o‘tish' : 'Kirish';
  if (isTma && tg.MainButton) tg.MainButton.text = registration ? 'RO‘YXATDAN O‘TISH' : 'KIRISH VA ULASH';
}

window.switchAuthMode = function (mode) {
  if (loginBusy) return;
  const register = mode === 'register';
  const changed = authMode !== mode;
  authMode = register ? 'register' : 'login';
  if (changed && history.state?.tcEntry) history.replaceState({tcEntry:authMode}, '');
  document.title = (register ? 'Ro‘yxatdan o‘tish' : 'Kirish') + ' · Choylashamiz';
  entryTitle.textContent = register ? 'Hisob yarating' : 'Xush kelibsiz';
  document.getElementById('entry-info').textContent = register
    ? 'Login va parol bilan 24 soat sinab ko‘ring. Keyin Gmail yoki Telegramni tasdiqlang.'
    : 'Ish maydoningizga kiring';
  document.getElementById('entry-name').textContent = register ? 'Login' : 'Login yoki email';
  loginName.placeholder = register ? 'Login tanlang' : 'Login yoki emailni kiriting';
  loginPassword.setAttribute('aria-describedby', register ? 'entry-hint password-error' : 'password-error');
  loginPassword.autocomplete = register ? 'new-password' : 'current-password';
  loginPassword.placeholder = register ? 'Parol yarating' : 'Parolni kiriting';
  passwordHint.hidden = !register;
  document.getElementById('invite-token-group').hidden = !register;
  entry.querySelector('[data-step=reset]').hidden = register;
  entry.querySelector('[data-step=gmail]').setAttribute('aria-label', register ? 'Gmail orqali ro‘yxatdan o‘tish' : 'Gmail orqali kirish');
  const toggle = entry.querySelector('[data-action=switch-auth-mode]');
  toggle.dataset.mode = register ? 'login' : 'register';
  toggle.textContent = register ? 'Kirish' : 'Ro‘yxatdan o‘tish';
  toggle.previousElementSibling.textContent = register ? 'Hisobingiz bormi?' : 'Hisobingiz yo‘qmi?';
  updateSubmitLabel();
  if (changed) {
    loginPassword.value = '';
    setPasswordVisible(false);
    [loginName, loginPassword, invitation].forEach(clearEntryError);
    entry.scrollTop = 0;
    entryTitle.focus({preventScroll:true});
  }
  updatePasswordHint();
};

function entryBusy(value) {
  loginBusy = value;
  loginForm.setAttribute('aria-busy', String(value));
  entry.querySelectorAll('button').forEach(button => { button.disabled = value; });
  entry.querySelectorAll('input').forEach(field => { field.readOnly = value; });
  document.getElementById('telegram-web-login').setAttribute('aria-disabled', String(value));
  updateSubmitLabel();
  if (isTma && tg.MainButton) {
    if (value) tg.MainButton.showProgress();
    else tg.MainButton.hideProgress();
  }
}

window.loginInTelegram = async function () {
  if (loginBusy || authFlow.open()) return;
  entryBusy(true);
  loginError.textContent = '';
  try {
    await storeSession(await miniAppLogin());
    location.reload();
  } catch {
    if (!authFlow.open()) loginError.textContent = 'Telegram orqali kirib bo‘lmadi. Qayta urinib ko‘ring.';
  } finally {
    entryBusy(false);
  }
};

window.handleLogin = async function () {
  if (loginBusy || authFlow.open()) return;
  const register = authMode === 'register';
  const name = loginName.value.trim();
  const password = loginPassword.value;
  [loginName, loginPassword, invitation].forEach(clearEntryError);
  if (!name) return fieldError(loginName, register ? 'Login tanlang.' : 'Login yoki emailni kiriting.');
  if (!password.trim()) return fieldError(loginPassword, 'Parolni kiriting.');
  if (register) {
    updatePasswordHint();
    const checks = authFlow.passwordChecks(password);
    const messages = {
      length: 'Kamida 8 ta belgi kiriting.',
      upper: 'Bitta bosh harf qo‘shing.',
      digit: 'Bitta raqam qo‘shing.',
      bytes: 'Parolni 72 baytgacha qisqartiring.'
    };
    const missing = Object.keys(checks).filter(key => !checks[key]);
    if (missing.length) return fieldError(loginPassword, missing.map(key => messages[key]).join(' '));
  }
  const payload = {name, password};
  const submit = document.getElementById('btn-auth-submit');
  const refocus = document.activeElement === submit;
  setPasswordVisible(false);
  entryBusy(true);
  let opening = false;
  try {
    if (register && invitation.value.trim()) {
      try {
        payload.inviteToken = await authFlow.checkInvite(invitation.value);
      } catch (e) {
        if (e.invalidInvite) return fieldError(invitation, 'Taklifnoma yaroqsiz yoki muddati tugagan. Yangi havola so‘rang.');
        throw e;
      }
    }
    const result = await authFlow.request(register ? 'register' : 'login', payload);
    if (result?.nextAction) {
      if (!['VERIFY_DEVICE','VERIFY_CHANNEL'].includes(result.nextAction)) throw new Error('AUTH');
      await authFlow.accept(result);
      loginPassword.value = '';
      return;
    }
    await storeSession(result?.session || result);
    loginPassword.value = '';
    opening = true;
    if (isTma) {
      await authFlow.request('/api/users/me/telegram', {initData:tg.initData}, 'POST', true)
        .catch(() => { showErrorNotification('Telegram ulanmagan. Profil orqali qayta urinib ko‘ring.'); });
      tg.MainButton?.offClick(handleLogin);
      tg.MainButton?.hide();
    }
    entry.style.display = 'none';
    window.cupLoader.start('Ish maydoni ochilmoqda…');
    await initCore();
    displayEntry(false);
    hideLoader();
  } catch (e) {
    if (opening) {
      showAuthScreen();
      loginError.textContent = 'Ish maydoni ochilmadi. Sahifani yangilab, qayta urinib ko‘ring.';
    } else if (e.status === 409 && register) {
      return fieldError(loginName, 'Bu login band. Boshqasini tanlang.');
    } else if (e.status === 401) {
      loginError.textContent = 'Login yoki parol noto‘g‘ri. Tekshirib, qayta kiriting.';
    } else if (e.status === 403) {
      loginError.textContent = 'Kirishga ruxsat berilmadi. Hisobingiz holatini tekshiring.';
    } else if (e.status === 400) {
      loginError.textContent = 'Kiritilgan ma’lumotlarni tekshiring.';
    } else {
      loginError.textContent = authFlow.requestError(e);
    }
    loginError.scrollIntoView({block:'nearest'});
  } finally {
    entryBusy(false);
    if (refocus && loginError.textContent) submit.focus({preventScroll:true});
  }
};

// ===== Board & Workspace Data Loading =====
// Optional picker data is authoritative only after all four endpoints succeed
// for the current session, workspace and board request.
let boardMetadata = null;
let taskFormScope = null;
function boardMetadataCurrent(state=boardMetadata) {
  return Boolean(state && state===boardMetadata && state.epoch===sessionEpoch &&
    state.workspaceId===currentWsId && state.version===boardLoadVersion && token);
}
function boardMetadataReady() {
  return boardMetadataCurrent() && boardMetadata.status==='ready';
}
function taskFormVisible() {
  return document.getElementById('bottom-sheet')?.classList.contains('active') &&
    document.getElementById('task-form-view')?.style.display==='block';
}
function updateBoardMetadataNotice() {
  const notice=document.getElementById('board-metadata-status');
  const text=document.getElementById('board-metadata-message');
  const retry=document.getElementById('board-metadata-retry');
  if(!notice || !text || !retry)return;
  const current=boardMetadataCurrent();
  notice.hidden=!current || boardMetadata.status==='ready';
  if(notice.hidden)return;
  const pending=boardMetadata.status==='loading';
  text.textContent=pending
    ? 'Vazifa tahriri uchun a’zolar, teglar, yo‘nalishlar va sprintlar yuklanmoqda…'
    : 'Vazifa tahriri uchun ma’lumotlar to‘liq yuklanmadi.';
  retry.hidden=pending;
  retry.onclick=()=>{if(boardMetadataCurrent() && boardMetadata.status==='failed')void finishBoardMetadata(startBoardMetadata(currentWsId,boardLoadVersion));};
}
function startBoardMetadata(workspaceId,version) {
  const state={workspaceId,version,epoch:sessionEpoch,status:'loading'};
  boardMetadata=state;
  updateBoardMetadataNotice();
  const paths=[endpoints.members(workspaceId),endpoints.labels(workspaceId),endpoints.directions(workspaceId),endpoints.sprints(workspaceId)];
  const requests=Promise.all(paths.map(async path=>{
    try {
      const result=await api(path,{silent:true});
      return Array.isArray(result?.data)?result.data:null;
    } catch { return null; }
  }));
  return {state,requests};
}
async function finishBoardMetadata({state,requests}) {
  const [members,labels,directions,sprints]=await requests;
  if(!boardMetadataCurrent(state))return;
  if(![members,labels,directions,sprints].every(Array.isArray)){
    state.status='failed';
    updateBoardMetadataNotice();
    return;
  }
  workspaceMembers=members.filter(m=>m.name!=='Taklif etilgan');
  workspaceLabels=labels;
  workspaceDirections=directions;
  workspaceSprints=sprints;
  state.status='ready';
  // Toolbar filters may update, but an open task form must keep every selection.
  populateBoardToolbarSelects();
  renderFormPickers();
  applyFilters();
  updateBoardMetadataNotice();
}
function requireBoardMetadata() {
  if(boardMetadataReady())return true;
  const failed=boardMetadataCurrent() && boardMetadata.status==='failed';
  showErrorNotification(failed
    ? 'Tahrirlash uchun ma’lumotlar yetishmaydi. Doskadagi «Qayta urinish»ni bosing.'
    : 'Ish maydoni ma’lumotlari yuklanmoqda. Bir oz kutib, qayta urinib ko‘ring.');
  return false;
}
function clearBoardData() {
  boardSnapshot=null;
  boardMetadata=null;
  taskFormScope=null;
  updateBoardMetadataNotice();
  colsData = [];
  tasksData = [];
  window.updateProfileKpis?.();
  workspaceMembers = [];
  workspaceLabels = [];
  workspaceDirections = [];
  workspaceSprints = [];
  const board=document.getElementById('board-container');
  board?.querySelectorAll('.list').forEach(list=>window.Sortable?.get(list)?.destroy());
  board?.replaceChildren();
  if (document.documentElement.dataset.theme === 'pixel') updatePixelDock(0, 0, 0);
}


let boardWorkspaceGeneration=0,activeBoardRead=null,boardSnapshot=null;
window.profileBoardKnown=()=>!!(boardSnapshot&&boardSnapshot.epoch===sessionEpoch&&boardSnapshot.ws===currentWsId&&boardSnapshot.generation===boardWorkspaceGeneration);
function boardScope(){
  const epoch=sessionEpoch,ws=currentWsId,generation=boardWorkspaceGeneration;
  return ()=>epoch===sessionEpoch&&ws===currentWsId&&generation===boardWorkspaceGeneration;
}
function beginBoardRead(ws){
  const read={ws,current:boardScope(),events:new Map()};
  activeBoardRead=read;
  return read;
}
function rememberBoardChange(type,data,ws=currentWsId){
  const read=activeBoardRead;
  if(!read||read.ws!==ws||!read.current())return;
  const id=type==='TASK_DELETED'?(data?.taskId||data?.id||(typeof data==='string'?data:null)):data?.id;
  if(!id)return;
  const old=read.events.get(id);
  read.events.set(id,{type,data:type==='TASK_DELETED'?data:{...(old?.type!=='TASK_DELETED'?old?.data:{}),...data}});
}
function readBoardSnapshot(columns,read){
  const rows=new Map(columns.flatMap(c=>c.tasks||[]).map(t=>[t.id,t]));
  for(const [id,event] of read.events){
    if(event.type==='TASK_DELETED')rows.delete(id);
    else rows.set(id,{...rows.get(id),...event.data});
  }
  return [...rows.values()];
}
function finishBoardRead(read){
  if(activeBoardRead!==read)return;
  activeBoardRead=null;
  if(pendingBoardSync===currentWsId&&!draggingWorkspace)queueBoardSync(false);
}
function boardTaskUpsert(task){
  if(!task?.id||(task.workspaceId&&task.workspaceId!==currentWsId))return;
  const i=tasksData.findIndex(t=>t.id===task.id);
  const merged={...(i<0?{}:tasksData[i]),...task};
  if(i<0)tasksData.push(merged);else tasksData[i]=merged;
  rememberBoardChange('TASK_UPDATED',merged);
}
function selectedSprintAllowed(id,previous=null){
  return !id||id===previous||workspaceSprints.some(s=>s.id===id&&s.status!=='COMPLETED');
}
function boardHasFilter(){
  return (currentFilter&&currentFilter!=='all')||!!searchQuery||!!selectedSprintFilter||!!selectedDirectionFilter||!!selectedLabelFilter;
}
function appendRank(columnId,taskId){
  return tasksData.filter(t=>t.id!==taskId&&t.columnId===columnId&&!t.isArchived&&t.lexoRank).map(t=>t.lexoRank).sort().at(-1)||null;
}
function openBoardTask(task,mode='view'){
  const epoch=sessionEpoch;
  if(task?.workspaceId&&task.workspaceId!==currentWsId){
    return Promise.resolve(selectWorkspace(task.workspaceId)).then(()=>{
      if(epoch===sessionEpoch&&currentWsId===task.workspaceId)return openSheet(mode,task.id);
    });
  }
  return openSheet(mode,task.id);
}
async function loadBoard(wsId,options={}) {
  if (!wsId) return;
  const previous=currentWsId;
  const reuseMetadata=options.reuseMetadata&&previous===wsId&&boardMetadataReady();
  const version=++boardLoadVersion;
  if(previous!==wsId)boardWorkspaceGeneration++;
  currentWsId = wsId;
  storageSet('last_ws_id', wsId);
  subscribeWsWorkspace(wsId);

  if (previous !== wsId || !colsData.length) {
    clearBoardData();
    const container = document.getElementById('board-container');
    if (container) {
      container.innerHTML = Array(3).fill(0).map(() => `
        <div class="col">
          <div class="col-header"><div class="skeleton" style="width:120px;height:20px;"></div></div>
          <div class="list" style="padding:12px;">
            <div class="skeleton card" style="height:85px;margin-bottom:10px;"></div>
            <div class="skeleton card" style="height:65px;"></div>
          </div>
        </div>
      `).join('');
    }
  }

  const metadataLoad=reuseMetadata?{state:boardMetadata={...boardMetadata,version},requests:null}:startBoardMetadata(wsId,version);
  const read=beginBoardRead(wsId);
  try {
    const colsRes=await api(endpoints.columns(wsId));

    if (!boardMetadataCurrent(metadataLoad.state)) return;
    if (!Array.isArray(colsRes?.data)) throw new Error('Doska ma’lumoti to‘liq emas');
    const columns=colsRes.data;
    tasksData=readBoardSnapshot(columns,read);
    boardSnapshot={epoch:sessionEpoch,ws:wsId,generation:boardWorkspaceGeneration};
    colsData=columns.map(({tasks,...metadata})=>metadata);

    // The board itself depends only on columns. Keep showing it even if optional
    // picker data is slow or unavailable; form entry stays gated below.
    populateBoardToolbarSelects();
    renderFormPickers();
    renderBoard();
    hideLoader();
    if (currentFilter === 'archived') loadArchivedCards();
    if(metadataLoad.requests)void finishBoardMetadata(metadataLoad);
  } catch (e) {
    if (!boardMetadataCurrent(metadataLoad.state)) return;
    metadataLoad.state.status='failed';
    updateBoardMetadataNotice();
    if (e.status === 403 || e.status === 404 || e.message === 'AUTH' || !colsData.length) {
      clearBoardData();
      const container = document.getElementById('board-container');
      if (container) container.innerHTML = `<div class="empty-placeholder">Doskani yuklashda xatolik: ${escapeHtmlText(e.message)}</div>`;
    }
    hideLoader();
  } finally {finishBoardRead(read);}
}

function populateBoardToolbarSelects(forceForm=false) {
  // Sprint filter select
  const sprintSel = document.getElementById('board-sprint-select');
  if (sprintSel) {
    sprintSel.innerHTML = `<option value="">Barcha vazifalar (Doska)</option>`;
    workspaceSprints.forEach(s => {
      const opt = document.createElement('option');
      opt.value = s.id;
      opt.textContent = `${s.name} (${s.status === 'ACTIVE' ? 'Faol' : s.status})`;
      sprintSel.appendChild(opt);
    });
    sprintSel.value = selectedSprintFilter;
  }

  // Direction filter select
  const dirSel = document.getElementById('filter-direction');
  if (dirSel) {
    dirSel.innerHTML = `<option value="">Barcha yo'nalishlar</option>`;
    workspaceDirections.forEach(d => {
      const opt = document.createElement('option');
      opt.value = d.id;
      opt.textContent = d.name;
      dirSel.appendChild(opt);
    });
    dirSel.value = selectedDirectionFilter;
  }

  // Label filter select
  const lblSel = document.getElementById('filter-label');
  if (lblSel) {
    lblSel.innerHTML = `<option value="">Barcha teglar</option>`;
    workspaceLabels.forEach(l => {
      const opt = document.createElement('option');
      opt.value = l.id;
      opt.textContent = l.name;
      lblSel.appendChild(opt);
    });
    lblSel.value = selectedLabelFilter;
  }

  // Form selects (Column & Sprint). Never reset an actively edited draft.
  if (taskFormVisible()) return;
  const fCol = document.getElementById('f-col');
  if (fCol) {
    fCol.innerHTML = '';
    colsData.forEach(c => {
      const opt = document.createElement('option');
      opt.value = c.id;
      opt.textContent = c.title;
      fCol.appendChild(opt);
    });
  }

  const fSprint = document.getElementById('f-sprint');
  if (fSprint) {
    fSprint.innerHTML = `<option value="">Backlog (Sprintsiz)</option>`;
    workspaceSprints.filter(s => s.status !== 'COMPLETED').forEach(s => {
      const opt = document.createElement('option');
      opt.value = s.id;
      opt.textContent = `${s.name} (${s.status})`;
      fSprint.appendChild(opt);
    });
  }

  const fParent = document.getElementById('f-parent-task');
  if (fParent && forceForm) {
    fParent.innerHTML = `<option value="">Mustaqil vazifa (Ota vazifasiz)</option>`;
    tasksData.filter(t => !t.isArchived).forEach(t => {
      const opt = document.createElement('option');
      opt.value = t.id;
      opt.textContent = `[${t.publicId || 'TASK'}] ${t.title}`;
      fParent.appendChild(opt);
    });
  }
}

function renderFormPickers() {
  if (taskFormVisible()) return;
  // Multi-select Assignees
  const picker = document.getElementById('f-assignee-picker');
  if (picker) {
    picker.innerHTML = '';
    workspaceMembers.forEach(m => {
      const d = document.createElement('button');
      d.type='button';d.className='member-avatar';
      d.dataset.id = m.id;
      d.title = m.fullName || m.name;
      d.textContent = getInitials(m.fullName || m.name);
      d.setAttribute('aria-label',d.title);d.setAttribute('aria-pressed','false');
      d.onclick=()=>{d.classList.toggle('active');d.setAttribute('aria-pressed',String(d.classList.contains('active')));};
      picker.appendChild(d);
    });
    if (!workspaceMembers.length) {
      picker.innerHTML = `<span class="hint">A'zolar yo'q</span>`;
    }
  }

  // Multi-select Directions
  const dirPicker = document.getElementById('f-direction-picker');
  if (dirPicker) {
    dirPicker.innerHTML = '';
    workspaceDirections.forEach(dir => {
      const pill=document.createElement('button');pill.type='button';
      pill.className='tag-choice';
      pill.dataset.id=dir.id;
      pill.textContent = dir.name;
      pill.setAttribute('aria-pressed','false');pill.onclick=()=>{pill.classList.toggle('active');pill.setAttribute('aria-pressed',String(pill.classList.contains('active')));};
      dirPicker.appendChild(pill);
    });
    if (!workspaceDirections.length) {
      dirPicker.innerHTML = `<span class="hint">Yo'nalishlar yo'q ("Jamoa/Profil" bo'limidan qo'shing)</span>`;
    }
  }

  // Multi-select Labels
  const lblPicker = document.getElementById('f-label-picker');
  if (lblPicker) {
    lblPicker.innerHTML = '';
    workspaceLabels.forEach(lbl => {
      const pill=document.createElement('button');pill.type='button';
      pill.className='tag-choice';
      pill.dataset.id=lbl.id;
      pill.textContent = lbl.name;
      pill.setAttribute('aria-pressed','false');pill.onclick=()=>{pill.classList.toggle('active');pill.setAttribute('aria-pressed',String(pill.classList.contains('active')));};
      lblPicker.appendChild(pill);
    });
    if (!workspaceLabels.length) {
      lblPicker.innerHTML = `<span class="hint">Teglar yo'q ("Jamoa/Profil" bo'limidan qo'shing)</span>`;
    }
  }
}

function updatePixelDock(done, total, percent) {
  const meter = document.getElementById('pixel-progress');
  meter.max = total || 1;
  meter.value = done;
  const count = total ? `${done} / ${total} bajarildi` : 'Vazifalar yo‘q';
  meter.setAttribute('aria-valuetext', count);
  document.getElementById('pixel-count').textContent = count;
  document.getElementById('pixel-percent').textContent = total ? percent + '%' : '';

  const jump = document.getElementById('pixel-jump');
  jump.disabled = !colsData.length;
  // Leave an open picker intact when a task changes but the columns do not.
  if (jump.options.length === colsData.length + 1 && colsData.every((col, index) => {
    const option = jump.options[index + 1];
    return option.value === String(col.id) && option.textContent === col.title;
  })) return;
  jump.replaceChildren(jump.options[0], ...colsData.map(col => new Option(col.title, col.id)));
}

function updateHeroLiveStats() {
  const ws = allWorkspaces.find(w => w.id === currentWsId);
  document.getElementById('ec-workspace-title').textContent = ws?.title || 'Ish maydoni';
  const wsTitleEl = document.getElementById('hero-ws-title');
  const wsDescEl = document.getElementById('hero-ws-desc');
  if (wsTitleEl && ws) {
    wsTitleEl.innerHTML = `${escapeHtmlText(ws.title || 'Ish maydoni')} — <span class="gold-accent">tartibli rejalar</span>`;
  }
  if (wsDescEl) {
    wsDescEl.textContent = (ws && ws.description)
      ? ws.description
      : "Vazifalarni ustuvorlik bo‘yicha boshqaring, sprint tezligini kuzating va jamoa bilan real vaqtda hamkorlik qiling.";
  }

  const activeTasks = tasksData.filter(t => !t.isArchived);
  const total = activeTasks.length;
  const doneColIds = new Set(colsData.filter(c => c.isDone === true).map(c => c.id));
  const doneCount = activeTasks.filter(t => doneColIds.has(t.columnId)).length;
  const inProgCount = Math.max(0, total - doneCount);
  const overdueCount = activeTasks.filter(t => t.isOverdue && !doneColIds.has(t.columnId)).length;
  const pct = total > 0 ? Math.round((doneCount / total) * 100) : 0;
  if (document.documentElement.dataset.theme === 'pixel') updatePixelDock(doneCount, total, pct);

  const elTot = document.getElementById('hkpi-total');
  const elDone = document.getElementById('hkpi-done');
  const elAct = document.getElementById('hkpi-active');
  const elOvr = document.getElementById('hkpi-overdue');
  if (elTot) elTot.textContent = total;
  if (elDone) elDone.textContent = `${doneCount} (${pct}%)`;
  if (elAct) elAct.textContent = inProgCount;
  if (elOvr) elOvr.textContent = overdueCount;

  const mdTot = document.getElementById('md-total');
  const mdDone = document.getElementById('md-done');
  const mdAct = document.getElementById('md-active');
  if (mdTot) mdTot.textContent = total;
  if (mdDone) mdDone.textContent = `${pct}%`;
  if (mdAct) mdAct.textContent = inProgCount;

  const scene3d = document.getElementById('hero-3d-scene');
  if (scene3d) {
    scene3d.classList.toggle('velocity-high', inProgCount >= 5);
    scene3d.classList.toggle('has-overdue', overdueCount > 0);
  }

  const floatDone = document.getElementById('float-chip-done-text');
  if (floatDone) floatDone.textContent = `Samaradorlik: ${pct}% (${doneCount}/${total})`;
}

function escapeHtmlText(str) {
  return String(str || '').replace(/[&<>"']/g, ch => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[ch]));
}
const escapeHtml = escapeHtmlText;
window.escapeHtml = escapeHtmlText;
window.escapeHtmlText = escapeHtmlText;

window.toggleHeroShowcase = function () {
  if (document.documentElement.dataset.theme === 'lunar') return;
  if (document.documentElement.dataset.theme === 'eclipse') {
    setEclipseOption('scene', document.documentElement.dataset.eclipseScene === 'off');
    return;
  }
  const hero = document.getElementById('hero-showcase');
  const dock = document.getElementById('hero-mini-dock');
  if (!hero) return;
  const isCollapsed = hero.classList.toggle('is-collapsed');
  hero.classList.toggle('collapsed', isCollapsed);
  if (dock) {
    dock.classList.toggle('visible', isCollapsed);
    dock.style.display = isCollapsed ? 'flex' : 'none';
  }
  try {
    localStorage.setItem('tc_hero_collapsed', isCollapsed ? '1' : '0');
    localStorage.setItem('choy_hero_collapsed', isCollapsed ? '1' : '0');
  } catch (e) {}
  haptic('impact', 'light');
};

window.interactWithPiyola = function () {
  const card = document.querySelector('.hero-piyola-card3d');
  if (card) {
    card.classList.remove('piyola-bounce');
    void card.offsetWidth;
    card.classList.add('piyola-bounce');
  }
  haptic('impact', 'medium');

  const activeTasks = (tasksData || []).filter(t => !t.isArchived);
  const total = activeTasks.length;
  const doneColIds = new Set((colsData || []).filter(c => c.isDone === true).map(c => c.id));
  const doneCount = activeTasks.filter(t => doneColIds.has(t.columnId)).length;
  const overdueCount = activeTasks.filter(t => t.isOverdue && !doneColIds.has(t.columnId)).length;
  const pct = total > 0 ? Math.round((doneCount / total) * 100) : 0;

  let msg = `☕ Choylashamiz AI: ${total} ta vazifadan ${doneCount} tasi tayyor (${pct}%).`;
  if (overdueCount > 0) {
    msg += ` ⚠️ ${overdueCount} ta vazifada muddat kechikmoqda!`;
  } else if (pct >= 80 && total > 0) {
    msg += ` 🌟 A'lo sur'at! Barakalla!`;
  } else {
    msg += ` Ishlar maromida ketmoqda.`;
  }
  showToast(msg);
};

let sortableRequest;
function enableDragging(listEl) {
  if (window.Sortable) return attachDragging(listEl);
  if (!sortableRequest) {
    sortableRequest = new Promise(resolve => {
      const script = document.createElement('script');
      script.src = 'https://cdn.jsdelivr.net/npm/sortablejs@1.15.2/Sortable.min.js';
      script.onload = () => resolve(Boolean(window.Sortable));
      script.onerror = () => resolve(false);
      document.head.append(script);
    });
  }
  sortableRequest.then(ready => {
    if (ready && listEl.isConnected) attachDragging(listEl);
  });
}

function attachDragging(listEl) {
  if(Sortable.get(listEl))return;
  Sortable.create(listEl, {
    group: 'board',
    draggable: '.card',
    forceFallback: true,
    fallbackTolerance: 4,
    fallbackOnBody: false,
    animation: document.documentElement.classList.contains('no-animations') || matchMedia('(prefers-reduced-motion: reduce)').matches ? 0 : 180,
    delay: 140,
    delayOnTouchOnly: true,
    ghostClass: 'sortable-ghost',
    dragClass: 'sortable-drag',
    onStart:()=>{
      draggingWorkspace=currentWsId;
      haptic('impact','medium');
    },
    onEnd:async ev=>{
      const taskId=ev.item.dataset.id,target=ev.to.dataset.col,source=ev.from?.dataset.col||target;
      const task=tasksData.find(t=>t.id===taskId);
      const restricted=boardHasFilter()||(sortPrefs[target]||'manual')!=='manual'||(sortPrefs[source]||'manual')!=='manual'||ev.to.dataset.paged==='true'||ev.from?.dataset.paged==='true';
      try {
        if(!task||!target||draggingWorkspace!==currentWsId||task.isArchived){renderBoard();return;}
        if(restricted){
          if(source===target||task.columnId===target){renderBoard();return;}
          await moveTask(taskId,target,appendRank(target,taskId),null);return;
        }
        const cards=Array.from(ev.to.querySelectorAll('.card[data-id]')).filter(c=>c.style.display!=='none');
        const idx=cards.indexOf(ev.item);
        if(idx<0){renderBoard();return;}
        const prev=idx>0?tasksData.find(t=>t.id===cards[idx-1].dataset.id)?.lexoRank:null;
        const next=idx<cards.length-1?tasksData.find(t=>t.id===cards[idx+1].dataset.id)?.lexoRank:null;
        if(prev&&next&&prev>=next){renderBoard();showToast('Tartib o‘zgargan. Qayta urinib ko‘ring.');queueBoardSync(false);return;}
        await moveTask(taskId,target,prev||null,next||null);
      } finally {
        draggingWorkspace=null;
        if(pendingBoardSync===currentWsId&&currentWsId)queueBoardSync(false);
        else pendingBoardSync=null;
      }
    }
  });
}

const BOARD_PAGE_SIZE=100;
const boardColumnPages=new Map();
let boardFilterPageScope='';
function boardFilterInputs(){
  searchQuery=(document.getElementById('search-input')?.value||'').toLowerCase().trim();
  selectedSprintFilter=document.getElementById('board-sprint-select')?.value||'';
  selectedDirectionFilter=document.getElementById('filter-direction')?.value||'';
  selectedLabelFilter=document.getElementById('filter-label')?.value||'';
  const key=JSON.stringify([sessionEpoch,currentWsId,currentFilter,searchQuery,selectedSprintFilter,selectedDirectionFilter,selectedLabelFilter]);
  if(key!==boardFilterPageScope){boardFilterPageScope=key;boardColumnPages.clear();}
}
function boardTaskMatches(task){
    let match = true;

    // Archive filter
    if (currentFilter === 'archived') {
      if (!task.isArchived) match = false;
    } else {
      if (task.isArchived) match = false;
    }

    if (match && searchQuery) {
      const hay = `${task.title || ''} ${task.publicId || ''} ${task.description || ''}`.toLowerCase();
      if (!hay.includes(searchQuery)) match = false;
    }

    if (match && selectedSprintFilter) {
      if (task.sprintId !== selectedSprintFilter) match = false;
    }

    if (match && selectedDirectionFilter) {
      if (!task.directions || !task.directions.some(d => d.id === selectedDirectionFilter)) match = false;
    }

    if (match && selectedLabelFilter) {
      if (!task.labels || !task.labels.some(l => l.id === selectedLabelFilter)) match = false;
    }

    if (match) {
      if (currentFilter === 'mine') {
        if (!currentUserId || !task.assignees || !task.assignees.some(a => a.id === currentUserId)) match = false;
      } else if (currentFilter === 'frontend') {
        const feHay = `${task.title || ''} ${task.description || ''} ${(task.directions || []).map(d => d.name).join(' ')} ${(task.labels || []).map(l => l.name).join(' ')} ${(task.assignees || []).map(a => a.name || a.fullName || '').join(' ')}`.toLowerCase();
        const isFe = ['frontend', 'ui', 'css', 'xusan'].some(k => feHay.includes(k));
        if (!isFe) match = false;
      } else if (currentFilter === 'backend') {
        const beHay = `${task.title || ''} ${task.description || ''} ${(task.directions || []).map(d => d.name).join(' ')} ${(task.labels || []).map(l => l.name).join(' ')} ${(task.assignees || []).map(a => a.name || a.fullName || '').join(' ')}`.toLowerCase();
        const isBe = ['backend', 'api', 'db', 'sql', 'server'].some(k => beHay.includes(k));
        if (!isBe) match = false;
      } else if (currentFilter === 'today') {
        const now = new Date();
        const todayStr = `${now.getFullYear()}-${String(now.getMonth() + 1).padStart(2, '0')}-${String(now.getDate()).padStart(2, '0')}`;
        const taskDate = task.dueDate ? task.dueDate.slice(0, 10) : '';
        if (taskDate !== todayStr) match = false;
      } else if (currentFilter === 'overdue') {
        if (!task.isOverdue) match = false;
      } else if (currentFilter === 'high') {
        if (task.priority !== 'HIGH' && task.priority !== 'URGENT') match = false;
      }
    }

  return match;
}
function renderBoard() {
  boardFilterInputs();
  updateHeroLiveStats();
  if (!focusTimerLoadedOnce) {
    focusTimerLoadedOnce = true;
    loadActiveFocusTimer();
  }
  const container = document.getElementById('board-container');
  if (!container) return;
  const cache=renderBoard.cache||(renderBoard.cache={scope:null,columns:new WeakMap(),cards:new WeakMap()});
  const scope=JSON.stringify([sessionEpoch,currentWsId]);
  if(cache.scope!==scope){
    container.querySelectorAll('.list').forEach(list=>window.Sortable?.get(list)?.destroy());
    container.replaceChildren();
    cache.scope=scope;
  }
  const oldCols=new Map(),oldCards=new Map(),desiredCols=[];
  for(const el of container.children){
    const list=el.querySelector('.list[data-col]');if(list)oldCols.set(list.dataset.col,el);
    for(const card of list?.querySelectorAll('.card[data-id]')||[])oldCards.set(card.dataset.id,card);
  }
  const taskIndex=new Map(tasksData.map(t=>[String(t.id),t]));

  const tasksByColumn = new Map();
  for (const task of tasksData) {
    if (!tasksByColumn.has(task.columnId)) tasksByColumn.set(task.columnId, []);
    tasksByColumn.get(task.columnId).push(task);
  }
  colsData.forEach((c, columnIndex) => {
    const colTasks = tasksByColumn.get(c.id) || [];

    const sort = sortPrefs[c.id] || 'manual';
    if (sort === 'deadline') {
      colTasks.sort((a, b) => (a.dueDate || '9999-99-99').localeCompare(b.dueDate || '9999-99-99'));
    } else if (sort === 'priority') {
      const pMap = { URGENT: 4, HIGH: 3, MEDIUM: 2, LOW: 1 };
      colTasks.sort((a, b) => (pMap[b.priority] || 0) - (pMap[a.priority] || 0));
    } else {
      colTasks.sort((a, b) => (a.lexoRank || '').localeCompare(b.lexoRank || ''));
    }

    const columnKey=JSON.stringify([c,columnIndex===0,columnIndex===colsData.length-1]);
    let colEl=oldCols.get(String(c.id));
    let rebuilt=false;
    if(!colEl||cache.columns.get(colEl)!==columnKey){
      const draft=colEl?.querySelector('.composer-input')?.value;
      const oldList=colEl?.querySelector('.list');
      if(oldList)window.Sortable?.get(oldList)?.destroy();
    const colColor = c.isDone ? '#10b981' : getColColor(c.title || c.id);
    colEl = document.createElement('div');
    colEl.className = 'col';
    colEl.dataset.tone = eclipseColumnTone(c);
    colEl.style.setProperty('--col-color', colColor);

    colEl.innerHTML = `
      <div class="col-header">
        <button type="button" class="col-header-left" title="Ustunni sozlash">
          ${c.isDone ? '<svg class="action-sticker action-sticker-done" viewBox="0 0 24 24" aria-hidden="true"><use href="#sticker-done"/></svg>' : `<span class="col-status-dot" style="background:${colColor}"></span>`}
          <span class="col-title-text"></span>
          ${c.isDone ? '<span class="col-done-badge">Yakuniy</span>' : ''}
          <span class="col-count">0</span>
        </button>
        <button type="button" class="ec-col-menu" aria-expanded="false" aria-label="Ustun amallari">•••</button>
        <div class="col-header-actions">
          <button type="button" class="col-btn ec-shift" data-shift="-1" aria-label="Ustunni chapga surish" title="Chapga surish" ${columnIndex === 0 ? 'disabled' : ''}>←</button>
          <button type="button" class="col-btn ec-shift" data-shift="1" aria-label="Ustunni o‘ngga surish" title="O‘ngga surish" ${columnIndex === colsData.length - 1 ? 'disabled' : ''}>→</button>
          <button type="button" class="col-btn col-add-task-btn" data-action="new-task" data-col-id="${c.id}" title="Ushbu ustunga vazifa qo‘shish" aria-label="Vazifa qo‘shish"><svg class="action-sticker" viewBox="0 0 24 24" aria-hidden="true"><use href="#sticker-add"/></svg></button>
          <button type="button" class="col-btn sort-btn col-sort-toggle" title="Saralash">⇅</button>
          <span class="col-actions-sep" aria-hidden="true"></span>
          <button type="button" class="col-btn sort-btn del-btn" title="Ustunni o‘chirish" aria-label="Ustunni o‘chirish">×</button>
        </div>
      </div>
      <div class="list"></div>
      <div class="col-footer">
        <div class="col-inline-composer">
          <input type="text" class="composer-input" placeholder="+ Tez vazifa yozing (Enter)..." aria-label="Tez vazifa yozish">
          <button type="button" class="composer-expand-btn" data-action="new-task" data-col-id="${c.id}" title="Batafsil oynada yaratish" aria-label="Batafsil yaratish">⤢</button>
        </div>
      </div>
    `;

    colEl.querySelector('.col-header-left').onclick = () => openColumnEditModal(c);
    const menu = colEl.querySelector('.ec-col-menu');
    colEl.querySelectorAll('.ec-shift').forEach(button => {
      button.onclick = () => shiftBoardColumn(c.id, Number(button.dataset.shift));
    });
    menu.onclick = () => {
      const open = colEl.classList.toggle('ec-menu-open');
      menu.setAttribute('aria-expanded', String(open));
    };
    colEl.querySelector('.col-title-text').textContent = c.title;
    colEl.querySelector('.col-header-left').setAttribute('aria-label','Ustun: '+c.title+' — sozlash');

    const colAddBtn = colEl.querySelector('.col-add-task-btn');
    if (colAddBtn) colAddBtn.onclick = (e) => { e.stopPropagation(); openSheet('create', null, c.id); };
    const colSortToggle = colEl.querySelector('.col-sort-toggle');
    if (colSortToggle) colSortToggle.onclick = (e) => { e.stopPropagation(); cycleSortColumn(c.id); };
    colEl.querySelector('.del-btn').onclick = (e) => { e.stopPropagation(); promptDeleteColumn(c.id); };


      colEl.querySelector('.list').dataset.col=c.id;
    const qInp = colEl.querySelector('.composer-input');
    if (qInp) qInp.onkeydown = (e) => { if (e.key === 'Enter' && !e.isComposing && e.keyCode !== 229) quickAddTask(qInp, c.id); };
    const expandBtn = colEl.querySelector('.composer-expand-btn');
    if (expandBtn) expandBtn.onclick = (e) => { e.stopPropagation(); openSheet('create', null, c.id); };


      if(draft!=null&&qInp)qInp.value=draft;
      cache.columns.set(colEl,columnKey);
      rebuilt=true;
    }
    const countEl = colEl.querySelector('.col-count');
    countEl.style.background='';countEl.style.color='';countEl.title='';delete countEl.dataset.wip;
    const activeCount=colTasks.filter(task=>!task.isArchived).length;
    countEl.dataset.activeCount=String(activeCount);
    if(c.wipLimit&&c.wipLimit>0){
      countEl.dataset.wip=c.wipLimit;
      countEl.textContent=`${activeCount}/${c.wipLimit}`;
      if(activeCount>c.wipLimit){
        countEl.style.background = '#ef4444';
        countEl.style.color = '#fff';
        countEl.title = 'WIP limitdan oshib ketdi!';
      }
    } else {
      countEl.textContent = colTasks.length;
    }

    const listEl=colEl.querySelector('.list'),desiredCards=[];
    const bounded=colTasks.length>BOARD_PAGE_SIZE;
    const matching=bounded?colTasks.filter(boardTaskMatches):colTasks;
    const lastPage=Math.max(0,Math.ceil(matching.length/BOARD_PAGE_SIZE)-1);
    const page=bounded?Math.min(boardColumnPages.get(c.id)||0,lastPage):0;
    listEl.dataset.paged=String(bounded);
    if(bounded)boardColumnPages.set(c.id,page);
    const pageTasks=bounded?matching.slice(page*BOARD_PAGE_SIZE,(page+1)*BOARD_PAGE_SIZE):colTasks;
    for(const task of pageTasks){
      const key=boardCardSignature(task,taskIndex);
      let card=oldCards.get(String(task.id));
      if(!card||cache.cards.get(card)!==key){card=createCard(task,taskIndex);cache.cards.set(card,key);}
      desiredCards.push(card);
    }
    if(!desiredCards.length){
      const placeholder=listEl.querySelector('.empty-placeholder')||document.createElement('div');
      placeholder.className='empty-placeholder';placeholder.textContent=bounded?'Filtrga mos vazifa yo‘q':'Hozircha vazifa yo‘q';desiredCards.push(placeholder);
    }
    if(bounded&&lastPage>0){
      const nav=document.createElement('nav');nav.className='board-more detail-actions';nav.setAttribute('aria-label','Ustun vazifalari sahifalari');
      const status=document.createElement('span');status.textContent=(page*BOARD_PAGE_SIZE+1)+'–'+Math.min((page+1)*BOARD_PAGE_SIZE,matching.length)+' / '+matching.length;
      for(const step of [-1,1]){
        const button=document.createElement('button');button.type='button';button.className='btn-chip-action';
        button.textContent=step<0?'Oldingi':'Keyingi';button.disabled=page+step<0||page+step>lastPage;
        button.onclick=()=>{boardColumnPages.set(c.id,page+step);renderBoard();listEl.scrollTop=0;};
        if(step===1)nav.append(status);
        nav.append(button);
      }
      desiredCards.push(nav);
    }
    countEl.dataset.matchedCount=String(bounded?matching.length:pageTasks.filter(boardTaskMatches).length);
    reconcileBoardChildren(listEl,desiredCards);
    desiredCols.push(colEl);
    if(rebuilt)colEl.dataset.pendingDrag='true';
  });

  let addColCard=container.querySelector('.add-column-card');
  if(!addColCard){
  addColCard = document.createElement('button');
  addColCard.type = 'button';
  addColCard.className = 'col add-column-card';
  addColCard.style = 'justify-content:center;align-items:center;cursor:pointer;opacity:0.75;background:transparent;border:2px dashed var(--line);min-height:180px;';
  addColCard.innerHTML = `<div style="font-weight:700;color:var(--btn-color);">+ Yangi ustun qo'shish</div>`;
  addColCard.onclick = () => promptAddColumn();

  }
  desiredCols.push(addColCard);
  const retainedCols=new Set(desiredCols);
  for(const col of container.children){
    if(!retainedCols.has(col)){
      const list=col.querySelector('.list');
      if(list)window.Sortable?.get(list)?.destroy();
    }
  }
  reconcileBoardChildren(container,desiredCols);
  for(const col of desiredCols){
    if(col.dataset.pendingDrag==='true'){delete col.dataset.pendingDrag;enableDragging(col.querySelector('.list'));}
  }
  applyFilters(true);
  window.updateProfileKpis?.();
}

function reconcileBoardChildren(parent,desired){
  const wanted=new Set(desired);
  for(const node of Array.from(parent.children))if(!wanted.has(node))node.remove();
  let next=parent.firstElementChild;
  for(const node of desired){
    if(node!==next)parent.insertBefore(node,next);
    next=node.nextElementSibling;
  }
}
function boardCardSignature(t,index){
  return JSON.stringify([t.publicId,t.title,t.priority,t.dueDate,t.isOverdue,t.totalChecklistItems,
    t.completedChecklistItems,t.loggedHours,t.estimatedHours,t.recurrenceRule,t.parentId,
    index.get(String(t.parentId))?.publicId,(t.directions||[]).map(d=>d.name),
    (t.labels||[]).map(l=>l.name),(t.assignees||[]).slice(0,3).map(a=>a.fullName||a.name)]);
}

let changingColumnOrder = false;
async function shiftBoardColumn(id, direction) {
  if (changingColumnOrder) return;
  const workspaceId = currentWsId;
  const ids = colsData.map(column => column.id);
  const from = ids.indexOf(id);
  const to = from + direction;
  if (from < 0 || to < 0 || to >= ids.length) return;
  changingColumnOrder = true;
  [ids[from], ids[to]] = [ids[to], ids[from]];
  try {
    await api(endpoints.columns(workspaceId) + '/reorder', { method: 'PATCH', body: JSON.stringify(ids) });
    if (workspaceId === currentWsId) await loadBoard(workspaceId);
  } catch {
    // api() displays the server's permission or validation error.
  } finally {
    changingColumnOrder = false;
  }
}

function eclipseColumnTone(column) {
  if (column.isDone) return 'done';
  const name = (column.title || '').toLowerCase().trim();
  if (/^(to do|todo|rejada|reja|backlog)$/.test(name)) return 'plan';
  if (/^(in progress|jarayonda|jarayon|doing)$/.test(name)) return 'active';
  // A custom column keeps its hue through renaming and reordering.
  const tones = ['violet', 'rose', 'azure'];
  return tones[Array.from(String(column.id)).reduce((sum, ch) => sum + ch.charCodeAt(0), 0) % tones.length];
}

function createCard(t,taskIndex) {
  const card = document.createElement('div');
  card.className = 'card';
  card.dataset.id = t.id;
  card.dataset.prio = t.priority || 'MEDIUM';
  card.tabIndex = 0;
  card.setAttribute('role', 'button');
  card.setAttribute('aria-label', [t.publicId, t.title].filter(Boolean).join(' · '));
  card.onkeydown = event => {
    if (event.key === 'Enter' || event.key === ' ') {
      event.preventDefault();
      openBoardTask(t,'view');
    }
  };

  let pressTimer = null;
  card.ontouchstart = () => {
    pressTimer = setTimeout(() => {
      pressTimer = null;
      haptic('impact', 'heavy');
      openBoardTask(t,'quick');
    }, 600);
  };
  card.ontouchend = card.ontouchcancel = card.ontouchmove = () => {
    if (pressTimer) clearTimeout(pressTimer);
  };
  card.oncontextmenu = (e) => {
    e.preventDefault();
    openBoardTask(t,'quick');
  };
  card.onclick = () => openBoardTask(t,'view');

  const prioMap = { URGENT: 'Shoshilinch', HIGH: 'Yuqori', MEDIUM: "O'rta", LOW: 'Past' };
  const prioLabel = prioMap[t.priority] || "O'rta";
  const prioClass = (t.priority || 'medium').toLowerCase();

  card.innerHTML = `
    <div class="card-top-row">
      <span class="task-key-badge"></span>
    </div>
    <div class="card-title"></div>
    <div class="card-meta">
      <div class="badges"></div>
      <div class="avatar-stack"></div>
    </div>
  `;

  const taskKey = card.querySelector('.task-key-badge');
  taskKey.textContent = t.publicId || 'Vazifa';

  card.querySelector('.card-title').textContent = t.title;
  const badgesEl = card.querySelector('.badges');

  const bP = document.createElement('span');
  bP.className = `badge priority ${prioClass}`;
  bP.textContent = prioLabel;
  badgesEl.appendChild(bP);

  if (t.dueDate) {
    const bD = document.createElement('span');
    bD.className = `badge date ${t.isOverdue ? 'overdue' : ''}`;
    bD.textContent = '📅 ' + t.dueDate;
    badgesEl.appendChild(bD);
  }

  if (t.totalChecklistItems && t.totalChecklistItems > 0) {
    const bChk = document.createElement('span');
    bChk.className = 'badge date';
    if (t.completedChecklistItems === t.totalChecklistItems) {
      bChk.style.background = 'var(--ok-soft)';
      bChk.style.color = 'var(--ok)';
    }
    bChk.textContent = `✓ ${t.completedChecklistItems || 0}/${t.totalChecklistItems}`;
    badgesEl.appendChild(bChk);
  }

  if (t.loggedHours > 0 || t.estimatedHours > 0) {
    const bTime = document.createElement('span');
    bTime.className = 'badge date';
    bTime.textContent = `⏱ ${t.loggedHours || 0}${t.estimatedHours ? '/' + t.estimatedHours : ''}s`;
    badgesEl.appendChild(bTime);
  }

  if (t.recurrenceRule && t.recurrenceRule !== 'NONE') {
    const bRec = document.createElement('span');
    bRec.className = 'badge date';
    bRec.textContent = `🔁 ${t.recurrenceRule}`;
    badgesEl.appendChild(bRec);
  }

  if (t.parentId) {
    const parentTask = taskIndex?taskIndex.get(String(t.parentId)):tasksData.find(pt => pt.id === t.parentId);
    const bPar = document.createElement('span');
    bPar.className = 'badge direction';
    bPar.textContent = `🔗 ${parentTask ? (parentTask.publicId || 'Sub-task') : 'Sub-task'}`;
    badgesEl.appendChild(bPar);
  }

  if (t.directions && t.directions.length) {
    t.directions.forEach(d => {
      const bDir = document.createElement('span');
      bDir.className = 'badge direction';
      bDir.textContent = d.name;
      badgesEl.appendChild(bDir);
    });
  }

  if (t.labels && t.labels.length) {
    t.labels.forEach(l => {
      const bLbl = document.createElement('span');
      bLbl.className = 'badge';
      bLbl.style.background = 'var(--sec-bg-color)';
      bLbl.style.border = '1px solid var(--line)';
      bLbl.textContent = '🏷 ' + l.name;
      badgesEl.appendChild(bLbl);
    });
  }

  const stack = card.querySelector('.avatar-stack');
  if (t.assignees && t.assignees.length > 0) {
    t.assignees.slice(0, 3).forEach(a => {
      const av = document.createElement('div');
      av.className = 'assignee-avatar';
      av.title = a.fullName || a.name;
      av.textContent = getInitials(a.fullName || a.name);
      stack.appendChild(av);
    });
  }

  return card;
}

let archiveLoadVersion = 0;
async function loadArchivedCards() {
  const workspaceId = currentWsId;
  const version = ++archiveLoadVersion;
  const boardVersion = boardLoadVersion;
  if (!workspaceId) return;
  try {
    for (let page = 0; ; page++) {
      const result = await api(endpoints.tasks(workspaceId) + '?archivedOnly=true&size=100&page=' + page);
      if (version !== archiveLoadVersion || workspaceId !== currentWsId || boardVersion !== boardLoadVersion || currentFilter !== 'archived') return;
      const batch = result?.data;
      if (!Array.isArray(batch?.content)) return;
      const known = new Set(tasksData.map(task => task.id));
      const archived = batch.content.filter(task => task.isArchived && !known.has(task.id));
      if (archived.length) {
        tasksData.push(...archived);
        renderBoard();
      }
      if (batch.last || !batch.content.length || page + 1 >= batch.totalPages) return;
    }
  } catch {
    // Keep the available cards when a later page fails.
  }
}

window.setFilter = function (el) {
  document.querySelectorAll('#main-filters .chip').forEach(chip => {
    const active = chip.dataset.filter === el.dataset.filter;
    chip.classList.toggle('active', active);
    chip.setAttribute('aria-pressed', String(active));
  });
  currentFilter = el.dataset.filter;
  archiveLoadVersion++;
  if (currentFilter === 'archived') loadArchivedCards();
  haptic('selection');
  applyFilters();
};

window.applyFilters = function (fromRender=false) {
  boardFilterInputs();
  if(!fromRender){
    const counts=new Map();
    let bounded=false;
    for(const task of tasksData){
      const n=(counts.get(task.columnId)||0)+1;counts.set(task.columnId,n);
      if(n>BOARD_PAGE_SIZE){bounded=true;break;}
    }
    if(bounded){renderBoard();return;}
  }

  const taskIndex = new Map(tasksData.map(t => [String(t.id), t]));
  document.querySelectorAll('#board-container .card').forEach(card => {
    const taskId = card.dataset.id;
    const task = taskIndex.get(taskId);
    if (!task) return;

    const match=boardTaskMatches(task);
    card.style.display = match ? 'block' : 'none';
  });

  document.querySelectorAll('#board-container .col').forEach(col => {
    const list = col.querySelector('.list');
    if (list) {
      const count = Array.from(list.children).filter(c => c.style.display !== 'none' && c.classList.contains('card')).length;
      const countBadge = col.querySelector('.col-count');
      if(countBadge){
        const active=Number(countBadge.dataset.activeCount||0);
        countBadge.textContent=countBadge.dataset.wip?active+'/'+countBadge.dataset.wip:(list.dataset.paged==='true'?countBadge.dataset.matchedCount:count);
        countBadge.setAttribute('aria-label',count+' ta ko‘rinmoqda, '+active+' ta faol');
      }
    }
  });
};

function cycleSortColumn(colId) {
  const order = ['manual', 'priority', 'deadline'];
  const labels = {
    manual: "Qo'lda (LexoRank)",
    priority: "Muhimlik bo'yicha",
    deadline: "Muddat bo'yicha",
  };
  const current = sortPrefs[colId] || 'manual';
  const next = order[(order.indexOf(current) + 1) % order.length];
  sortPrefs[colId] = next;
  boardColumnPages.delete(colId);
  storageSet('sort_prefs', JSON.stringify(sortPrefs));
  renderBoard();
  showToast('Saralash: ' + labels[next]);
}

// ===== Column Management Modals =====
window.promptAddColumn = function () {
  openCustomModal("Yangi ustun qo'shish", (body) => {
    body.innerHTML = `
      <div class="form-group">
        <label>Ustun nomi *</label>
        <input type="text" id="modal-col-title" placeholder="Masalan: Code Review yoki Testing">
      </div>
      <div class="form-group">
        <label>WIP Limit (maksimal vazifalar soni, ixtiyoriy)</label>
        <input type="number" id="modal-col-wip" min="0" placeholder="Masalan: 5">
      </div>
      <div class="form-group" style="display:flex;align-items:center;gap:8px;">
        <input type="checkbox" id="modal-col-done" style="width:18px;height:18px;">
        <label for="modal-col-done" style="margin:0;cursor:pointer;">Bu ustun yakuniy ("Bajarildi / Done") ustunmi?</label>
      </div>
      <div class="detail-actions">
        <button type="button" class="btn-action btn-soft" data-action="close-sheet">Bekor qilish</button>
        <button type="button" class="btn-action btn-primary" id="modal-col-save">Qo'shish</button>
      </div>
    `;
    const workspaceId=currentWsId,current=boardScope(),revision=sheetRevision;
    const button=body.querySelector('#modal-col-save');
    button.onclick=guardAction(button,async()=>{
      if(!current()||revision!==sheetRevision)return;
      const title = body.querySelector('#modal-col-title').value.trim();
      const isDone = body.querySelector('#modal-col-done').checked;
      const wipVal = parseInt(body.querySelector('#modal-col-wip').value, 10);
      const wipLimit = (!isNaN(wipVal) && wipVal > 0) ? wipVal : null;
      if (!title) return tgAlert("Ustun nomini kiriting");
      try {
        const res = await api(endpoints.columns(workspaceId), {
          method: 'POST',
          body: JSON.stringify({ title, isDone, wipLimit })
        });
        if(!current())return;
        if(res?.data&&!colsData.some(c=>c.id===res.data.id))colsData.push(res.data);
        if(revision===sheetRevision)closeSheet();
        renderBoard();
        populateBoardToolbarSelects();
        showToast("Ustun qo'shildi");
      } catch (e) {}
    });
  });
};

function openColumnEditModal(col) {
  openCustomModal("Ustunni sozlash", (body) => {
    body.innerHTML = `
      <div class="form-group">
        <label>Ustun nomi</label>
        <input type="text" id="modal-col-edit-title" ${col.isDefault ? 'disabled' : ''}>
        ${col.isDefault ? '<small class="hint">Standart ustun nomini o\'zgartirib bo\'lmaydi</small>' : ''}
      </div>
      <div class="form-group">
        <label>WIP Limit (0 = cheklovsiz)</label>
        <input type="number" id="modal-col-edit-wip" min="0" placeholder="Masalan: 5">
      </div>
      <div class="form-group" style="display:flex;align-items:center;gap:8px;">
        <input type="checkbox" id="modal-col-edit-done" style="width:18px;height:18px;">
        <label for="modal-col-edit-done" style="margin:0;cursor:pointer;">Yakuniy ("Done") ustun sifatida belgilash</label>
      </div>
      <div class="detail-actions">
        <button type="button" class="btn-action btn-soft" data-action="close-sheet">Yopish</button>
        <button type="button" class="btn-action btn-primary" id="modal-col-edit-save">Saqlash</button>
      </div>
    `;
    body.querySelector('#modal-col-edit-title').value = col.title || '';
    body.querySelector('#modal-col-edit-wip').value = col.wipLimit || '';
    body.querySelector('#modal-col-edit-done').checked = Boolean(col.isDone);
    const workspaceId=currentWsId,current=boardScope(),revision=sheetRevision;
    const button=body.querySelector('#modal-col-edit-save');
    button.onclick=guardAction(button,async()=>{
      if(!current()||revision!==sheetRevision)return;
      const title = body.querySelector('#modal-col-edit-title').value.trim();
      const isDone = body.querySelector('#modal-col-edit-done').checked;
      const wipRaw = body.querySelector('#modal-col-edit-wip').value.trim();
      const wipLimit = wipRaw === '' ? 0 : (parseInt(wipRaw, 10) || 0);
      try {
        const payload = col.isDefault ? { isDone, wipLimit } : { title, isDone, wipLimit };
        const res = await api(`/api/workspaces/${workspaceId}/columns/${col.id}`, {
          method: 'PATCH',
          body: JSON.stringify(payload)
        });
        if(!current())return;
        const target=colsData.find(c=>c.id===col.id);
        if(target&&res?.data){const {tasks,...metadata}=res.data;Object.assign(target,metadata);}
        if(revision===sheetRevision)closeSheet();
        renderBoard();populateBoardToolbarSelects();
        showToast("Ustun yangilandi");
      } catch (e) {}
    });
  });
}

function promptDeleteColumn(colId) {
  const wsId=currentWsId, epoch=sessionEpoch;
  if(!wsId) return;
  const colTasks = tasksData.filter(t => t.columnId === colId);
  if (colTasks.length > 0) {
    return tgAlert("Avval ushbu ustundagi vazifalarni boshqa ustunga ko'chiring yoki o'chiring.");
  }
  tgConfirm("Ushbu ustunni o'chirishni tasdiqlaysizmi?", (ok) => {
    if (!ok || epoch!==sessionEpoch || wsId!==currentWsId) return;
    api(`/api/workspaces/${wsId}/columns/${colId}`, { method: 'DELETE' })
      .then(() => {
        if(epoch!==sessionEpoch || wsId!==currentWsId) return;
        colsData = colsData.filter(c => c.id !== colId);
        renderBoard();
        populateBoardToolbarSelects();
        showToast("Ustun o'chirildi");
      })
      .catch(() => {});
  });
}

async function moveTask(taskId, targetColId, prevRank = null, nextRank = null) {
  const task = tasksData.find(t => t.id === taskId);
  if (!task) return;
  const workspaceId=currentWsId,current=boardScope();
  if(task.columnId!==targetColId&&!prevRank&&!nextRank)prevRank=appendRank(targetColId,taskId);
  try {
    const res = await api(endpoints.taskMove(workspaceId, taskId), {
      method: 'PATCH',
      body: JSON.stringify({ columnId: targetColId, prevRank, nextRank })
    });
    if(!current())return;
    if(res?.data)boardTaskUpsert(res.data);
    renderBoard();
    const col = colsData.find(c => c.id === targetColId);
    if (col?.isDone) {
      document.querySelector(`#board-container [data-id="${CSS.escape(taskId)}"]`)?.classList.add('ec-completed');
      celebrate();
    } else {
      showToast("Holat yangilandi");
    }
  } catch (e) {
    if(current())renderBoard();
  }
}

function celebrate() {
  haptic('notification', 'success');
  showToast("🎉 Barakalla! Vazifa bajarildi!");
}

async function syncTaskSprint(workspaceId, task, sprintId) {
  const previous = task.sprintId || null;
  if (previous === sprintId) return true;
  const path = endpoints.sprints(workspaceId);
  try {
    if (sprintId) {
      await api(path + '/' + sprintId + '/tasks', {
        method: 'POST', body: JSON.stringify({ taskIds: [task.id] })
      });
    } else {
      await api(path + '/' + previous + '/tasks/' + task.id, { method: 'DELETE' });
    }
    task.sprintId = sprintId;
    return true;
  } catch {
    showToast("Vazifa saqlandi. Sprintni o‘zgartirish uchun vazifani qayta oching.");
    return false;
  }
}

async function quickAddTask(inputEl, colId) {
  const title = inputEl.value.trim();
  if (!title) return;
  if (inputEl.disabled) return;
  const workspaceId=currentWsId,current=boardScope(),sprintId=selectedSprintFilter||null;
  if(!selectedSprintAllowed(sprintId)){showToast('Yopilgan yoki topilmagan sprintga vazifa yaratib bo‘lmaydi.');return;}
  inputEl.disabled=true;
  try {
    const res = await api(endpoints.tasks(workspaceId), {
      method: 'POST',
      body: JSON.stringify({
        title,
        columnId: colId,
        priority: 'MEDIUM'
      })
    });
    const sprintSaved = await syncTaskSprint(workspaceId, res.data, sprintId);
    if(!current())return;
    if(res?.data)boardTaskUpsert(res.data);
    if(!sprintSaved){const picker=document.getElementById('board-sprint-select');if(picker)picker.value='';selectedSprintFilter='';applyFilters();}
    inputEl.value = '';
    renderBoard();
    haptic('notification', 'success');
    if (sprintSaved) showToast("Vazifa yaratildi");
  } catch (e) {} finally {
    inputEl.disabled = false;
    if (inputEl.isConnected) inputEl.focus();
  }
}

// ===== Sheets & Modals (Create / Edit / View / Custom) =====
let boardTaskEdit=null;
function taskFormValues(){
  const val=id=>document.getElementById(id)?.value||'';
  const ids=selector=>[...document.querySelectorAll(selector)].map(el=>el.dataset.id).sort();
  const hours=val('f-est-hours');
  return {title:val('f-title').trim(),description:val('f-desc').trim(),priority:val('f-priority'),
    dueDate:val('f-date')||null,estimatedHours:hours!==''?Number(hours):null,
    recurrenceRule:val('f-recurrence')||'NONE',parentId:val('f-parent-task')||null,columnId:val('f-col'),
    assigneeIds:ids('#f-assignee-picker .member-avatar.active'),directionIds:ids('#f-direction-picker .tag-choice.active'),
    labelIds:ids('#f-label-picker .tag-choice.active'),sprintId:val('f-sprint')||null};
}
function canonicalTaskValues(task){
  const ids=list=>(list||[]).map(o=>String(o.id)).sort();
  return {title:(task.title||'').trim(),description:(task.description||'').trim(),priority:task.priority||'MEDIUM',
    dueDate:task.dueDate||null,estimatedHours:task.estimatedHours??null,
    recurrenceRule:task.recurrenceRule||'NONE',parentId:task.parentId||null,columnId:task.columnId||'',
    assigneeIds:ids(task.assignees),directionIds:ids(task.directions),labelIds:ids(task.labels),sprintId:task.sprintId||null};
}
function equalTaskField(a,b){return JSON.stringify(a)===JSON.stringify(b);}
function restoreBoardRelationChoices(pickerId,items,klass){
  const picker=document.getElementById(pickerId);if(!picker)return;
  for(const item of items||[]){
    if([...picker.querySelectorAll('[data-id]')].some(el=>el.dataset.id===String(item.id)))continue;
    const btn=document.createElement('button');btn.type='button';btn.className=klass+' active';
    btn.dataset.id=String(item.id);
    btn.title=(item.fullName||item.name||item.id)+' (mavjud tanlov)';
    btn.textContent=item.fullName||item.name||item.id;
    btn.setAttribute('aria-label',btn.title);btn.setAttribute('aria-pressed','true');
    btn.onclick=()=>{btn.classList.toggle('active');btn.setAttribute('aria-pressed',String(btn.classList.contains('active')));};
    picker.append(btn);
  }
}
function rememberEditTask(task){
  boardTaskEdit={id:task.id,current:taskScopeGuard(task.id),form:taskFormValues(),original:canonicalTaskValues(task)};
}
function taskScopeGuard(taskId = currentTaskId) {
  const epoch=sessionEpoch, wsId=currentWsId, revision=sheetRevision;
  return ()=>epoch===sessionEpoch && wsId===currentWsId && revision===sheetRevision && taskId===currentTaskId;
}
const pendingTaskUploads=new Set();
function hideAllSheetViews() {
  boardTaskEdit=null;
  taskFormScope=null;
  ++sheetRevision;
  ['task-form-view', 'task-detail-view', 'quick-action-view', 'custom-modal-view'].forEach(id => {
    const el = document.getElementById(id);
    if (el) el.style.display = 'none';
  });
  window._tcSheetOpen = false;
}

function pushSheetState() {
  if (!window._tcSheetOpen) {
    window._tcSheetOpen = true;
    try {
      history.pushState({ tcSheet: true }, '');
    } catch (e) {}
  }
}

function openCustomModal(titleText, renderFn) {
  haptic('impact', 'light');
  hideAllSheetViews();
  document.getElementById('sheet-title').textContent = titleText;
  const customView = document.getElementById('custom-modal-view');
  customView.innerHTML = '';
  customView.style.display = 'block';
  renderFn(customView);
  document.getElementById('sheet-overlay').classList.add('active');
  document.getElementById('bottom-sheet').classList.add('active');
  pushSheetState();
  if (isTma && tg.BackButton) {
    tg.BackButton.show();
    tg.BackButton.onClick(closeSheet);
  }
}

async function getOrFetchTask(taskId) {
  if (!taskId) return null;
  const epoch=sessionEpoch, workspaceId=currentWsId;
  let task = tasksData.find(t => t.id === taskId);
  if (!task) {
    try {
      const res = await api('/api/tasks/' + taskId);
      if(epoch!==sessionEpoch || workspaceId!==currentWsId) return null;
      task = res?.data || res;
      if(task?.workspaceId&&task.workspaceId!==workspaceId)return null;
      if (task && task.id) {
        const idx = tasksData.findIndex(t => t.id === task.id);
        if (idx >= 0) tasksData[idx] = task;
        else tasksData.push(task);
      }
    } catch (e) {
      console.warn('Failed to fetch task ' + taskId, e);
    }
  }
  return task;
}

window.openSheet = async function (mode, taskId = null, defaultColId = null) {
  const formMode=mode==='create'||mode==='edit';
  if(formMode && !requireBoardMetadata())return;
  haptic('impact', 'light');
  hideAllSheetViews();
  if(formMode){
    // The previous sheet is hidden: rebuild from the latest authoritative state
    // before restoring the task's currently selected metadata.
    populateBoardToolbarSelects(true);
    renderFormPickers();
    taskFormScope={epoch:sessionEpoch,workspaceId:currentWsId};
  }
  document.getElementById('sheet-overlay').classList.add('active');
  document.getElementById('bottom-sheet').classList.add('active');
  pushSheetState();

  const formView = document.getElementById('task-form-view');
  const detailView = document.getElementById('task-detail-view');
  const quickView = document.getElementById('quick-action-view');

  currentTaskId = taskId;
  const sheetCurrent = taskScopeGuard(taskId);
  if (isTma && tg.BackButton) {
    tg.BackButton.show();
    tg.BackButton.onClick(closeSheet);
  }

  if (mode === 'create') {
    if (isTma && tg.enableClosingConfirmation) {
      try { tg.enableClosingConfirmation(); } catch (e) {}
    }
    formView.style.display = 'block';
    document.getElementById('sheet-title').textContent = "Yangi vazifa yaratish";
    document.getElementById('f-id').value = '';
    document.getElementById('f-title').value = '';
    document.getElementById('f-desc').value = '';
    document.getElementById('f-priority').value = 'MEDIUM';
    document.getElementById('f-date').value = '';
    if (document.getElementById('f-est-hours')) document.getElementById('f-est-hours').value = '';
    if (document.getElementById('f-parent-task')) document.getElementById('f-parent-task').value = '';
    if (document.getElementById('f-recurrence')) document.getElementById('f-recurrence').value = 'NONE';
    document.getElementById('f-sprint').value = selectedSprintFilter || '';
    document.getElementById('f-col').value = defaultColId || (colsData.length > 0 ? colsData[0].id : '');

    document.querySelectorAll('#f-assignee-picker .member-avatar').forEach(a=>{a.classList.remove('active');a.setAttribute('aria-pressed','false');});
    document.querySelectorAll('#f-direction-picker .tag-choice').forEach(a=>{a.classList.remove('active');a.setAttribute('aria-pressed','false');});
    document.querySelectorAll('#f-label-picker .tag-choice').forEach(a=>{a.classList.remove('active');a.setAttribute('aria-pressed','false');});

    if (isTma && tg.MainButton) {
      tg.MainButton.text = "SAQLASH";
      tg.MainButton.show();
      tg.MainButton.offClick(saveTask);
      tg.MainButton.onClick(saveTask);
    }
  } else if (mode === 'edit') {
    const task = await getOrFetchTask(taskId);
    if (!sheetCurrent()) return;
    if (!task) return closeSheet();
    if (isTma && tg.enableClosingConfirmation) {
      try { tg.enableClosingConfirmation(); } catch (e) {}
    }
    formView.style.display = 'block';
    document.getElementById('sheet-title').textContent = "Vazifani tahrirlash";
    document.getElementById('f-id').value = task.id;
    document.getElementById('f-title').value = task.title || '';
    document.getElementById('f-desc').value = task.description || '';
    document.getElementById('f-priority').value = task.priority || 'MEDIUM';
    document.getElementById('f-date').value = task.dueDate || '';
    if (document.getElementById('f-est-hours')) document.getElementById('f-est-hours').value = task.estimatedHours != null ? task.estimatedHours : '';
    if (document.getElementById('f-parent-task')) document.getElementById('f-parent-task').value = task.parentId || '';
    if (document.getElementById('f-recurrence')) document.getElementById('f-recurrence').value = task.recurrenceRule || 'NONE';
    document.getElementById('f-sprint').value = task.sprintId || '';
    document.getElementById('f-col').value = task.columnId;

    restoreBoardRelationChoices('f-assignee-picker',task.assignees,'member-avatar');
    restoreBoardRelationChoices('f-direction-picker',task.directions,'tag-choice');
    restoreBoardRelationChoices('f-label-picker',task.labels,'tag-choice');
    if(task.parentId){const p=document.getElementById('f-parent-task');if(p&&!Array.from(p.options).some(o=>o.value===String(task.parentId)))p.appendChild(new Option('Joriy ota vazifa',task.parentId));if(p)p.value=task.parentId;}
    const assignedIds = new Set((task.assignees || []).map(a => a.id));
    // A completed sprint is intentionally absent from the create picker. Editing
    // a task already in one must not drop that association.
    const sprintSelect=document.getElementById('f-sprint');
    if(task.sprintId && ![...sprintSelect.options].some(o=>o.value===String(task.sprintId))){
      const sprint=workspaceSprints.find(item=>item.id===task.sprintId);
      sprintSelect.appendChild(new Option(sprint?.name||'Joriy sprint',task.sprintId));
      sprintSelect.value=task.sprintId;
    }
    document.querySelectorAll('#f-assignee-picker .member-avatar').forEach(a => {
      a.classList.toggle('active',assignedIds.has(a.dataset.id));a.setAttribute('aria-pressed',String(a.classList.contains('active')));
    });

    const dirIds = new Set((task.directions || []).map(d => d.id));
    document.querySelectorAll('#f-direction-picker .tag-choice').forEach(el => {
      el.classList.toggle('active',dirIds.has(el.dataset.id));el.setAttribute('aria-pressed',String(el.classList.contains('active')));
    });

    const lblIds = new Set((task.labels || []).map(l => l.id));
    document.querySelectorAll('#f-label-picker .tag-choice').forEach(el => {
      el.classList.toggle('active',lblIds.has(el.dataset.id));el.setAttribute('aria-pressed',String(el.classList.contains('active')));
    });
    rememberEditTask(task);

    if (isTma && tg.MainButton) {
      tg.MainButton.text = "O'ZGARISHLARNI SAQLASH";
      tg.MainButton.show();
      tg.MainButton.offClick(saveTask);
      tg.MainButton.onClick(saveTask);
    }
  } else if (mode === 'view') {
    const task = await getOrFetchTask(taskId);
    if (!sheetCurrent()) return;
    if (!task) return closeSheet();
    detailView.style.display = 'block';
    document.getElementById('sheet-title').textContent = "Vazifa tafsilotlari";
    document.getElementById('d-public-id').textContent = task.publicId || 'Vazifa';
    document.getElementById('d-title').textContent = task.title;
    document.getElementById('d-desc').textContent = task.description || "Tavsif kiritilmagan";

    const archiveBtn = document.getElementById('btn-archive-task');
    if (archiveBtn) {
      archiveBtn.textContent = task.isArchived ? '📤 Arxivdan chiqarish' : '📦 Arxivlash';
    }

    const dCol = document.getElementById('d-col-select');
    dCol.innerHTML = '';
    colsData.forEach(c => {
      const opt = document.createElement('option');
      opt.value = c.id;
      opt.textContent = c.title;
      dCol.appendChild(opt);
    });
    dCol.value = task.columnId;

    // Assignees list in detail view
    const assigneesBox = document.getElementById('d-assignees-list');
    assigneesBox.innerHTML = '';
    if (task.assignees && task.assignees.length) {
      task.assignees.forEach(a => {
        const chip = document.createElement('span');
        chip.className = 'badge';
        chip.style.background = 'var(--sec-bg-color)';
        chip.textContent = '👤 ' + (a.fullName || a.name);
        assigneesBox.appendChild(chip);
      });
    } else {
      assigneesBox.innerHTML = '<span class="hint">Biriktirilmagan</span>';
    }

    const dBadges = document.getElementById('d-badges');
    dBadges.innerHTML = '';

    const prioMap = { URGENT: 'Shoshilinch', HIGH: 'Yuqori', MEDIUM: "O'rta", LOW: 'Past' };
    const pb = document.createElement('span');
    pb.className = `badge priority ${(task.priority || 'medium').toLowerCase()}`;
    pb.textContent = prioMap[task.priority] || "O'rta";
    dBadges.appendChild(pb);

    if (task.dueDate) {
      const db = document.createElement('span');
      db.className = `badge date ${task.isOverdue ? 'overdue' : ''}`;
      db.textContent = '📅 ' + task.dueDate;
      dBadges.appendChild(db);
    }

    (task.directions || []).forEach(d => {
      const b = document.createElement('span');
      b.className = 'badge direction';
      b.textContent = d.name;
      dBadges.appendChild(b);
    });

    (task.labels || []).forEach(l => {
      const ls = document.createElement('span');
      ls.className = 'badge';
      ls.style.background = 'var(--sec-bg-color)';
      ls.textContent = '🏷 ' + l.name;
      dBadges.appendChild(ls);
    });

    if (isTma && tg.MainButton) tg.MainButton.hide();
    if (task.recurrenceRule && task.recurrenceRule !== 'NONE') {
      const rb = document.createElement('span');
      rb.className = 'badge date';
      rb.textContent = '🔁 ' + task.recurrenceRule;
      dBadges.appendChild(rb);
    }
    const count=document.getElementById('comments-count');if(count)count.textContent='—';
    switchDetailSubtab('checklists');
  } else if (mode === 'quick') {
    const task = await getOrFetchTask(taskId);
    if (!sheetCurrent()) return;
    if (!task) return closeSheet();
    quickView.style.display = 'block';
    document.getElementById('sheet-title').textContent = "Tezkor amallar";
    document.getElementById('qa-title').textContent = task.title;

    const sel = document.getElementById('qa-col-select');
    sel.innerHTML = `<option value="" disabled selected>Ustunga ko'chirish...</option>`;
    colsData.forEach(c => {
      const opt = document.createElement('option');
      opt.value = c.id;
      opt.textContent = c.title;
      if (c.id === task.columnId) opt.disabled = true;
      sel.appendChild(opt);
    });
  }
};

window.switchDetailSubtab = function (subtab) {
  document.querySelectorAll('.sub-tab').forEach(btn => {
    btn.classList.toggle('active', btn.dataset.subtab === subtab);
  });
  ['checklists', 'subtasks', 'worklogs', 'comments', 'attachments', 'activities'].forEach(name => {
    const panel = document.getElementById('subtab-' + name);
    if (panel) panel.style.display = name === subtab ? 'block' : 'none';
  });
  if(!currentTaskId||document.getElementById('task-detail-view')?.style.display!=='block')return;
  const id=currentTaskId;
  if(subtab==='checklists')void loadChecklists(id);
  if(subtab==='subtasks'){void loadSubtasks(id);void loadDependencies(id);}
  if(subtab==='worklogs')void loadWorklogs(id);
  if(subtab==='comments')void loadComments(id);
  if(subtab==='attachments')void loadAttachments(id);
  if(subtab==='activities')void loadActivities(id);
};

window.closeSheet = function (fromPopState = false) {
  taskFormScope=null;
  ++sheetRevision;
  currentTaskId=null;
  document.getElementById('sheet-overlay').classList.remove('active');
  document.getElementById('bottom-sheet').classList.remove('active');
  if (isTma && tg.BackButton) {
    tg.BackButton.hide();
    tg.BackButton.offClick(closeSheet);
  }
  if (isTma && tg.MainButton) {
    tg.MainButton.hide();
    tg.MainButton.offClick(saveTask);
  }
  if (isTma && tg.disableClosingConfirmation) {
    try { tg.disableClosingConfirmation(); } catch (e) {}
  }
  if (window._tcSheetOpen && !fromPopState) {
    window._tcSheetOpen = false;
    try {
      if (history.state && history.state.tcSheet) {
        history.back();
      }
    } catch (e) {}
  } else {
    window._tcSheetOpen = false;
  }
};

window.addEventListener('popstate', () => {
  const sheet = document.getElementById('bottom-sheet');
  if (sheet && sheet.classList.contains('active')) {
    closeSheet(true);
  }
});

let savingTask = false;
window.saveTask = async function () {
  if (savingTask) return;
  if(!taskFormVisible() || taskFormScope?.epoch!==sessionEpoch ||
      taskFormScope?.workspaceId!==currentWsId || !requireBoardMetadata())return;
  const workspaceId=currentWsId,current=boardScope();
  const id=document.getElementById('f-id').value,sheetCurrent=taskScopeGuard(currentTaskId);
  const values=taskFormValues();
  if(!values.columnId&&colsData.length>0)values.columnId=colsData[0].id;
  if(!values.title)return tgAlert('Vazifa sarlavhasini kiriting!');
  const sprintId=values.sprintId;delete values.sprintId;
  let payload=values,sprintChanged=true;
  const edit=id?boardTaskEdit:null;
  const live=id?tasksData.find(t=>t.id===id):null;
  if(id){
    if(!edit||edit.id!==id||!edit.current()||!live)return showErrorNotification('Vazifa oynasi eskirgan. Qayta oching.');
    payload=Object.fromEntries(Object.entries(values).filter(([key,val])=>!equalTaskField(val,edit.form[key])));
    sprintChanged=!equalTaskField(sprintId,edit.form.sprintId);
    const latest=canonicalTaskValues(live);
    const conflicts=Object.keys(payload).filter(key=>!equalTaskField(latest[key],edit.original[key])&&!equalTaskField(latest[key],payload[key]));
    if(sprintChanged&&!equalTaskField(latest.sprintId,edit.original.sprintId)&&!equalTaskField(latest.sprintId,sprintId))conflicts.push('sprint');
    if(conflicts.length)return showErrorNotification('Vazifa boshqa joyda yangilangan. O‘zgarishlarni tekshirish uchun qayta oching.');
  }
  if(sprintChanged&&!selectedSprintAllowed(sprintId,edit?.original.sprintId))return showErrorNotification('Sprint yopilgan yoki mavjud emas.');
  savingTask=true;
  if(isTma&&tg.MainButton)tg.MainButton.showProgress();
  try{
    let saved=live?{...live}:null;
    if(!id||Object.keys(payload).length){
      const path=id?endpoints.taskDetails(workspaceId,id):endpoints.tasks(workspaceId);
      const result=await api(path,{method:id?'PATCH':'POST',body:JSON.stringify(payload)});
      if(!result?.data?.id)throw Error('Vazifa saqlanganini tasdiqlab bo‘lmadi');
      saved=result.data;
    }
    const sprintSaved=sprintChanged?await syncTaskSprint(workspaceId,saved,sprintId):true;
    if(!current())return;
    boardTaskUpsert(saved);
    if(!sprintSaved){const filter=document.getElementById('board-sprint-select');if(filter)filter.value='';selectedSprintFilter='';}
    if(sprintSaved){haptic('notification','success');showToast('Muvaffaqiyatli saqlandi');}
    if(sheetCurrent())closeSheet();
    renderBoard();
    if(currentTab==='sprints')loadSprintsTab();
    if(currentTab==='mytasks')loadMyTasks();
  }catch(e){if(!e.isHandled&&current())showErrorNotification(e.message);}
  finally{savingTask=false;if(isTma&&tg.MainButton)tg.MainButton.hideProgress();}
};

window.deleteTask = async function () {
  const taskId=currentTaskId, wsId=currentWsId, epoch=sessionEpoch, current=taskScopeGuard(taskId);
  if (!taskId || !wsId) return;
  tgConfirm("Ushbu vazifani o'chirishni tasdiqlaysizmi?", async (ok) => {
    if (!ok || !current()) return;
    try {
      await api(endpoints.taskDetails(wsId, taskId), { method: 'DELETE' });
      if(epoch!==sessionEpoch || wsId!==currentWsId) return;
      tasksData = tasksData.filter(t => t.id !== taskId);
      rememberBoardChange('TASK_DELETED',{taskId});
      haptic('notification', 'success');
      showToast("Vazifa o'chirildi");
      if(current()) closeSheet();
      renderBoard();
    } catch (e) {}
  });
};

window.toggleWatchTask = async function () {
  if (!currentTaskId || !currentWsId) return;
  try {
    await api(`/api/workspaces/${currentWsId}/tasks/${currentTaskId}/watch`, { method: 'POST' });
    showToast("Kuzatuv holati yangilandi");
  } catch (e) {}
};

window.toggleArchiveTask = async function () {
  if (!currentTaskId || !currentWsId) return;
  const taskId=currentTaskId, wsId=currentWsId, epoch=sessionEpoch, current=taskScopeGuard(taskId);
  const task = tasksData.find(t => t.id === currentTaskId);
  if (!task) return;
  const endpoint = task.isArchived ? 'unarchive' : 'archive';
  try {
    const res = await api(`/api/workspaces/${wsId}/tasks/${taskId}/${endpoint}`, { method: 'POST' });
    if(epoch!==sessionEpoch || wsId!==currentWsId) return;
    if (res?.data) {
      tasksData = tasksData.map(t => t.id === taskId ? res.data : t);
    }
    showToast(task.isArchived ? "Arxivdan chiqarildi" : "Arxivlandi");
    if(current()) closeSheet();
    renderBoard();
  } catch (e) {}
};

window.moveTaskFromSelect = async function (newColId) {
  if (!currentTaskId) return;
  const task = tasksData.find(t => t.id === currentTaskId);
  if (!task || task.columnId === newColId) return;
  await moveTask(currentTaskId, newColId);
};

// ===== Task Sub-Panels: Checklists, Comments, Attachments, Activities =====
async function loadChecklists(taskId) {
  const scoped=taskScopeGuard(taskId), newest=latestRead('loadChecklists');
  const current=()=>scoped() && newest();
  if(!current()) return;
  const list = document.getElementById('checklists-list');
  const fill = document.getElementById('checklist-progress-fill');
  const txt = document.getElementById('checklist-progress-text');
  list.innerHTML = '<div class="skeleton" style="height:32px;margin-bottom:8px;"></div>';
  try {
    const res = await api(`/api/tasks/${taskId}/checklists`);
    if(!current()) return;
    const items = res?.data || [];
    list.innerHTML = '';

    const completedCount = items.filter(i => i.isCompleted).length;
    const pct = items.length ? Math.round((completedCount / items.length) * 100) : 0;
    if (fill) fill.style.width = pct + '%';
    if (txt) txt.textContent = `${completedCount}/${items.length} (${pct}%)`;

    if (!items.length) {
      list.innerHTML = `<div class="hint" style="margin-bottom:10px;">Quyi bandlar hali qo'shilmagan</div>`;
    } else {
      items.forEach(c => {
        const d = document.createElement('div');
        d.className = 'checklist-item' + (c.isCompleted ? ' completed' : '');
        d.innerHTML = `
          <input type="checkbox">
          <span class="checklist-title" style="flex:1;"></span>
          <button type="button" class="icon-btn sm" style="color:var(--danger);border:none;">×</button>
        `;
        d.querySelector('input').checked = Boolean(c.isCompleted);
        d.querySelector('input').onchange = (e) => {if(current()) toggleChecklist(c.id, e.target.checked);};
        d.querySelector('.checklist-title').textContent = c.title;
        d.querySelector('button').onclick = () => {if(current()) deleteChecklist(c.id);};
        list.appendChild(d);
      });
    }
  } catch (e) {
    if(!current()) return;
    list.innerHTML = `<div class="hint">Yuklashda xatolik</div>`;
  }
}

window.addChecklist = async function () {
  const input = document.getElementById('checklist-input');
  const title = input.value.trim();
  if (input.disabled || !title || !currentTaskId) return;
  const taskId = currentTaskId;
  const scoped=taskScopeGuard(taskId);
  input.disabled = true;
  try {
    await api(`/api/tasks/${currentTaskId}/checklists`, {
      method: 'POST',
      body: JSON.stringify({ title })
    });
    if (scoped()) {
      input.value = '';
      loadChecklists(taskId);
    }
  } catch (e) {}
  input.disabled = false;
};

async function toggleChecklist(itemId, isCompleted) {
  const taskId=currentTaskId, scoped=taskScopeGuard(taskId);
  try {
    await api(`/api/tasks/${currentTaskId}/checklists/${itemId}`, {
      method: 'PUT',
      body: JSON.stringify({ isCompleted })
    });
    if(scoped()) loadChecklists(taskId);
  } catch (e) {
    if(scoped()) loadChecklists(taskId);
  }
}

async function deleteChecklist(itemId) {
  const taskId=currentTaskId, scoped=taskScopeGuard(taskId);
  try {
    await api(`/api/tasks/${currentTaskId}/checklists/${itemId}`, { method: 'DELETE' });
    if(scoped()) loadChecklists(taskId);
  } catch (e) {}
}

async function loadSubtasks(taskId) {
  const scoped=taskScopeGuard(taskId), newest=latestRead('loadSubtasks');
  const current=()=>scoped() && newest();
  if(!current()) return;
  const list = document.getElementById('subtasks-list');
  const countEl = document.getElementById('subtasks-count');
  if (!list) return;
  list.innerHTML = '<div class="skeleton" style="height:32px;margin-bottom:8px;"></div>';
  try {
    const res = await api(`/api/workspaces/${currentWsId}/tasks/${taskId}/subtasks`);
    if(!current()) return;
    const subtasks = res?.data || [];
    if (countEl) countEl.textContent = subtasks.length;
    list.innerHTML = '';
    if (!subtasks.length) {
      list.innerHTML = '<div class="hint" style="margin-bottom:8px;">Hozircha ostki vazifalar (sub-tasks) yo‘q</div>';
      return;
    }
    subtasks.forEach(st => {
      const row = document.createElement('div');
      row.className = 'checklist-item';
      row.style.cursor = 'pointer';
      const col = colsData.find(c => c.id === st.columnId);
      row.innerHTML = `
        <span class="task-key-badge">${escapeHtmlText(st.publicId || 'SUB')}</span>
        <span style="flex:1;font-weight:700;">${escapeHtmlText(st.title)}</span>
        <span class="badge date">${escapeHtmlText(col ? col.title : 'Ustun')}</span>
      `;
      row.onclick = () => {if(current()) openSheet('view', st.id);};
      list.appendChild(row);
    });
  } catch (e) {
    if(!current()) return;
    list.innerHTML = '<div class="hint">Ostki vazifalarni yuklashda xatolik</div>';
  }
}

window.addSubtask = async function () {
  const inp = document.getElementById('subtask-input');
  const title = inp?.value.trim();
  if (!title || !currentTaskId || !currentWsId) return;
  const parentTask = tasksData.find(t => t.id === currentTaskId);
  const colId = parentTask ? parentTask.columnId : (colsData[0] && colsData[0].id);
  if (!colId) return;
  const taskId=currentTaskId, scoped=taskScopeGuard(taskId);
  inp.disabled = true;
  try {
    const res = await api(endpoints.tasks(currentWsId), {
      method: 'POST',
      body: JSON.stringify({
        title,
        columnId: colId,
        parentId: currentTaskId,
        priority: 'MEDIUM'
      })
    });
    if(!scoped()) return;
    if (res?.data && !tasksData.some(task => task.id === res.data.id)) tasksData.push(res.data);
    inp.value = '';
    showToast("Ostki vazifa yaratildi");
    loadSubtasks(currentTaskId);
    renderBoard();
  } catch (e) {} finally { inp.disabled = false; }
};

async function loadWorklogs(taskId) {
  const scoped=taskScopeGuard(taskId), newest=latestRead('loadWorklogs');
  const current=()=>scoped() && newest();
  if(!current()) return;
  const list = document.getElementById('worklogs-list');
  const totalEl = document.getElementById('worklogs-total');
  if (!list) return;
  list.innerHTML = '<div class="skeleton" style="height:32px;margin-bottom:8px;"></div>';
  try {
    const res = await api(`/api/workspaces/${currentWsId}/tasks/${taskId}/worklogs`);
    if(!current()) return;
    const logs = res?.data || [];
    const totalHours = logs.reduce((acc, w) => acc + (w.hours || 0), 0);
    if (totalEl) totalEl.textContent = `${Math.round(totalHours * 100) / 100}s`;
    list.innerHTML = '';
    if (!logs.length) {
      list.innerHTML = '<div class="hint" style="margin-bottom:8px;">Hali ish vaqti (worklog) qayd etilmagan</div>';
      return;
    }
    logs.forEach(w => {
      const row = document.createElement('div');
      row.className = 'checklist-item';
      row.innerHTML = `
        <span class="points-badge">⏱ ${w.hours} soat</span>
        <div style="flex:1;min-width:0;">
          <div style="font-weight:700;font-size:13px;">${escapeHtmlText(w.description || 'Ish bajarildi')}</div>
          <div class="hint" style="font-size:11px;">👤 ${escapeHtmlText(w.userName || 'A’zo')} • 📅 ${escapeHtmlText(w.workDate || '')}</div>
        </div>
      `;
      list.appendChild(row);
    });
  } catch (e) {
    if(!current()) return;
    list.innerHTML = '<div class="hint">Vaqt tarixini yuklashda xatolik</div>';
  }
}

window.addWorklog = async function () {
  const hrsInp = document.getElementById('worklog-hours-input');
  const descInp = document.getElementById('worklog-desc-input');
  const hours = parseFloat(hrsInp?.value || '');
  const description = descInp?.value.trim() || '';
  if (!hours || hours <= 0 || !currentTaskId || !currentWsId) {
    return tgAlert("Sarflangan soatni (0 dan katta) kiriting");
  }
  const taskId=currentTaskId, scoped=taskScopeGuard(taskId);
  hrsInp.disabled = true;
  try {
    await api(`/api/workspaces/${currentWsId}/tasks/${currentTaskId}/worklogs`, {
      method: 'POST',
      body: JSON.stringify({ hours, description })
    });
    if(!scoped()) return;
    hrsInp.value = '';
    if (descInp) descInp.value = '';
    const task = tasksData.find(t => t.id === currentTaskId);
    if (task) task.loggedHours = Math.round(((task.loggedHours || 0) + hours) * 100) / 100;
    showToast("Ish vaqti saqlandi ⏱");
    loadWorklogs(currentTaskId);
    renderBoard();
  } catch (e) {} finally { hrsInp.disabled = false; }
};

async function loadComments(taskId) {
  const scoped=taskScopeGuard(taskId), newest=latestRead('loadComments');
  const current=()=>scoped() && newest();
  if(!current()) return;
  const list = document.getElementById('comments-list');
  const count = document.getElementById('comments-count');
  list.innerHTML = '<div class="skeleton" style="height:40px;margin-bottom:8px;"></div>';
  try {
    const res = await api(endpoints.comments(taskId) + '?size=50');
    if(!current()) return;
    const comments = res?.data?.content || res?.data || [];
    count.textContent = comments.length;
    list.innerHTML = '';
    if (!comments.length) {
      list.innerHTML = `<div class="hint" style="text-align:center;padding:12px;">Hali izohlar yo'q</div>`;
    } else {
      comments.forEach(c => {
        const div = document.createElement('div');
        div.className = 'comment';
        div.innerHTML = `
          <div class="comment-avatar"></div>
          <div class="comment-content">
            <div class="comment-author"><span class="c-name"></span><span class="c-del" style="cursor:pointer;color:var(--danger);"></span></div>
            <div class="comment-text"></div>
          </div>
        `;
        div.querySelector('.comment-avatar').textContent = getInitials(c.authorFullName || c.authorName);
        div.querySelector('.c-name').textContent = c.authorFullName || c.authorName || 'Foydalanuvchi';
        div.querySelector('.comment-text').textContent = c.content;
        if (c.authorId === currentUserId) {
          const delEl = div.querySelector('.c-del');
          delEl.textContent = "O'chirish";
          delEl.onclick = async () => {
        if(!current()) return;
            await api(`/api/tasks/${taskId}/comments/${c.id}`, { method: 'DELETE' });
            loadComments(taskId);
          };
        }
        list.appendChild(div);
      });
    }
    list.scrollTop = list.scrollHeight;
  } catch (e) {
    if(!current()) return;
    list.innerHTML = `<div class="hint">Izohlarni yuklashda xatolik</div>`;
  }
}

window.addComment = async function () {
  const input = document.getElementById('comment-input');
  const text = input.value.trim();
  if (!text || !currentTaskId) return;
  const taskId=currentTaskId, scoped=taskScopeGuard(taskId);
  input.disabled = true;
  try {
    await api(endpoints.comments(currentTaskId), {
      method: 'POST',
      body: JSON.stringify({ content: text })
    });
    if(!scoped()) return;
    input.value = '';
    loadComments(currentTaskId);
  } catch (e) {} finally { input.disabled = false; }
};

async function loadAttachments(taskId) {
  const scoped=taskScopeGuard(taskId), newest=latestRead('loadAttachments');
  const current=()=>scoped() && newest();
  if(!current()) return;
  const list = document.getElementById('attachments-list');
  if (!list) return;
  list.innerHTML = '<div class="hint">Yuklanmoqda...</div>';
  try {
    const res = await api(`/api/tasks/${taskId}/attachments`);
    if(!current()) return;
    const files = res?.data || [];
    list.innerHTML = '';
    if (!files.length) {
      list.innerHTML = '<div class="hint">Biriktirilgan fayllar yo\'q</div>';
      return;
    }
    files.forEach(f => {
      const row = document.createElement('div');
      row.className = 'checklist-item';
      row.innerHTML = `
        <span style="flex:1;font-weight:600;overflow:hidden;text-overflow:ellipsis;">📎 <span class="f-name"></span></span>
        <button type="button" class="btn-chip-action dl-btn">Yuklab olish</button>
        <button type="button" class="icon-btn sm del-btn" style="color:var(--danger);border:none;">×</button>
      `;
      row.querySelector('.f-name').textContent = f.fileName || 'fayl';
      row.querySelector('.dl-btn').onclick = () => {if(current()) downloadTaskAttachment(f.id, f.fileName || 'fayl');};
      row.querySelector('.del-btn').onclick = async () => {
        if(!current()) return;
        await api(`/api/attachments/${f.id}`, { method: 'DELETE' });
        loadAttachments(taskId);
      };
      list.appendChild(row);
    });
  } catch (e) {
    if(!current()) return;
    list.innerHTML = '<div class="hint">Fayllarni yuklashda xatolik</div>';
  }
}

async function downloadTaskAttachment(attachmentId, fileName) {
  try {
    const headers = {};
    if (token) headers['Authorization'] = 'Bearer ' + token;
    else if (isTma && tg.initData) headers['X-Telegram-Init-Data'] = tg.initData;
    const res = await fetch(`${API}/api/attachments/${attachmentId}/download`, { headers });
    if (!res.ok) throw new Error('Yuklab olishda xatolik: ' + res.status);
    const blob = await res.blob();
    const url = URL.createObjectURL(blob);
    const a = document.createElement('a');
    a.href = url;
    a.download = fileName || 'attachment';
    document.body.appendChild(a);
    a.click();
    setTimeout(() => {
      document.body.removeChild(a);
      URL.revokeObjectURL(url);
    }, 300);
  } catch (e) {
    tgAlert(e.message || 'Faylni yuklab olishda xatolik');
  }
}

window.uploadTaskAttachment = async function () {
  const fileInp = document.getElementById('attachment-file-input');
  if (!fileInp || !fileInp.files.length || !currentTaskId) {
    return tgAlert("Avval faylni tanlang");
  }
  const taskId=currentTaskId, current=taskScopeGuard(taskId);
  const uploadKey=sessionEpoch+':'+currentWsId+':'+taskId+':'+sheetRevision;
  const file=fileInp.files[0];
  if(pendingTaskUploads.has(uploadKey)) return;
  if(file.size>10*1024*1024) return tgAlert("Fayl 10 MB dan katta.");
  const fd = new FormData();
  fd.append('file', file);
  pendingTaskUploads.add(uploadKey);
  try {
    await api(`/api/tasks/${taskId}/attachments`, { method: 'POST', body: fd });
    if(!current()) return;
    if(fileInp.files[0]===file) fileInp.value = '';
    showToast("Fayl yuklandi");
    loadAttachments(taskId);
  } catch (e) {} finally { pendingTaskUploads.delete(uploadKey); }
};

async function loadActivities(taskId) {
  const scoped=taskScopeGuard(taskId), newest=latestRead('loadActivities');
  const current=()=>scoped() && newest();
  if(!current()) return;
  const list = document.getElementById('activities-list');
  if (!list) return;
  list.innerHTML = '<div class="hint">Yuklanmoqda...</div>';
  try {
    const res = await api(`/api/tasks/${taskId}/activities?size=30`);
    if(!current()) return;
    const acts = res?.data?.content || res?.data || [];
    list.innerHTML = '';
    if (!acts.length) {
      list.innerHTML = '<div class="hint">Tarix mavjud emas</div>';
      return;
    }
    acts.forEach(a => {
      const row = document.createElement('div');
      row.style = 'padding:8px 0;border-bottom:1px solid var(--line);font-size:12.5px;';
      const b = document.createElement('strong');
      b.textContent = (a.userFullName || a.userName || 'Tizim') + ': ';
      const sp = document.createElement('span');
      sp.textContent = `${a.actionType} (${a.oldValue || '—'} → ${a.newValue || '—'})`;
      row.appendChild(b);
      row.appendChild(sp);
      list.appendChild(row);
    });
  } catch (e) {
    if(!current()) return;
    list.innerHTML = '<div class="hint">Tarixni yuklashda xatolik</div>';
  }
}

// ===== Tab Navigation =====
window.switchTab = function (tabId) {
  if (tabId === 'games' && document.getElementById('nav-item-games')?.style.display === 'none') return;
  document.querySelectorAll('.tab-content').forEach(c => { c.style.display = 'none'; });
  document.querySelectorAll('.tab-btn, .nav-item').forEach(b => {
    b.classList.toggle('active', b.dataset.tab === tabId);
  });
  const target = document.getElementById('tab-' + tabId);
  if (target) target.style.display = 'flex';
  currentTab = tabId;
  haptic('selection');

  if (tabId !== 'games' && window.ChoyGames && window.ChoyGames.destroyCurrent) {
    window.ChoyGames.destroyCurrent();
  }

  if (tabId === 'sprints') loadSprintsTab();
  if (tabId === 'mytasks') loadMyTasks();
  if (tabId === 'chat') loadChatTab();
  if (tabId === 'stats') loadStats();
  if (tabId === 'workspace') loadWorkspaceSettingsTab();
  if (tabId === 'profile') renderProfileTab();
  if (tabId === 'admin') loadAdminDashboard();
  if (tabId === 'games' && window.ChoyGames) window.ChoyGames.init();
};

function gamesMenuEnabled() {
  return (readPreference('tc_games_enabled') ?? readPreference('choy_enable_games')) === '1';
}

window.toggleGamesMenu = function (forcedState) {
  const desktopBtn = document.getElementById('nav-item-games');
  const mobileBtn = document.getElementById('mobile-tab-games');
  const currentlyHidden = desktopBtn ? (desktopBtn.style.display === 'none') : true;
  const show = typeof forcedState === 'boolean' ? forcedState : currentlyHidden;

  if (desktopBtn) desktopBtn.style.display = show ? 'flex' : 'none';
  if (mobileBtn) mobileBtn.style.display = show ? 'flex' : 'none';

  try {
    const s = show ? '1' : '0';
    localStorage.setItem('choy_enable_games', s);
    localStorage.setItem('tc_games_enabled', s);
  } catch (e) {}

  const gamesSwitch = document.getElementById('toggle-games-menu-switch');
  if (gamesSwitch) gamesSwitch.checked = show;

  const profileButton = document.getElementById('profile-games-menu-toggle');
  if (profileButton) {
    profileButton.classList.toggle('primary', show);
    profileButton.textContent = show ? 'Yashirish' : 'Ko‘rsatish';
  }

  if (!show && currentTab === 'games') {
    window.switchTab('board');
  }
  showToast(show ? "🎮 Choyxona Arcade menyuga qo'shildi!" : "🙈 Choyxona Arcade menyudan yashirildi");
  haptic('impact', 'medium');
};

(function initGamesVisibility() {
  try {
    const enabled = gamesMenuEnabled();
    const d = document.getElementById('nav-item-games');
    const m = document.getElementById('mobile-tab-games');
    if (d) d.style.display = enabled ? 'flex' : 'none';
    if (m) m.style.display = enabled ? 'flex' : 'none';
  } catch (e) {}
})();

// ===== TAB 2: SPRINTS & BACKLOG =====
window.loadSprintsTab = async function (page = 0) {
  if (!currentWsId) return;
  const wsId = currentWsId;
  const current = latestRead('sprints');
  const container = document.getElementById('sprints-container');
  container.innerHTML = '<div class="skeleton card" style="height:100px;margin-bottom:12px;"></div>';

  try {
    const [sprintsRes, backlogRes] = await Promise.all([
      api(endpoints.sprints(wsId)),
      api(endpoints.backlog(wsId) + '&page=' + page)
    ]);
    if (!current() || currentWsId !== wsId) return;
    workspaceSprints = sprintsRes?.data || [];
    const backlogData = backlogRes?.data || {};
    const backlogTasks = backlogData.tasks?.content || backlogData.tasks || [];

    container.innerHTML = '';

    // Render Sprints
    if (!workspaceSprints.length) {
      const emptyCard = document.createElement('div');
      emptyCard.className = 'section-card';
      emptyCard.innerHTML = `<div class="hint">Hali sprintlar yaratilmagan. "+ Yangi Sprint" tugmasi orqali birinchi sprintni boshlang.</div>`;
      container.appendChild(emptyCard);
    } else {
      workspaceSprints.forEach(s => {
        const sc = document.createElement('div');
        sc.className = 'section-card';
        sc.innerHTML = `
          <div class="section-card-header">
            <div class="section-card-title">
              <span>🏃‍♂️</span>
              <span class="s-name"></span>
              <span class="status-pill ${s.status}">${s.status}</span>
            </div>
            <div style="display:flex;gap:6px;flex-wrap:wrap;" class="s-actions"></div>
          </div>
          <p class="hint s-goal" style="margin-bottom:10px;"></p>
          <div style="display:flex;gap:14px;font-size:12.5px;color:var(--hint-color);">
            <span>📋 Vazifalar: <strong>${s.taskCount || 0}</strong></span>
            <span>⚡ Story Points: <strong>${s.totalStoryPoints || 0} SP</strong></span>
            <span>📅 ${s.startDate || '—'} → ${s.endDate || '—'}</span>
          </div>
        `;
        sc.querySelector('.s-name').textContent = s.name;
        sc.querySelector('.s-goal').textContent = s.goal || 'Maqsad kiritilmagan';

        const acts = sc.querySelector('.s-actions');
        if (s.status === 'PLANNED') {
          const btnStart = document.createElement('button');
          btnStart.className = 'btn-chip-action primary';
          btnStart.textContent = '▶ Sprintni boshlash';
          btnStart.onclick = guardAction(btnStart, async () => {
            if (wsId !== currentWsId) return;
            await api(`/api/workspaces/${wsId}/sprints/${s.id}/start`, { method: 'POST' });
            showToast('Sprint boshlandi!');
            if (wsId !== currentWsId) return;
            loadSprintsTab(page);
            loadBoard(currentWsId);
          });
          acts.appendChild(btnStart);
        }
        if (s.status === 'ACTIVE') {
          const btnComp = document.createElement('button');
          btnComp.className = 'btn-chip-action primary';
          btnComp.textContent = '✓ Sprintni yakunlash';
          btnComp.onclick = guardAction(btnComp, async () => {
            if (wsId !== currentWsId) return;
            await api(`/api/workspaces/${wsId}/sprints/${s.id}/complete`, {
              method: 'POST',
              body: JSON.stringify({})
            });
            showToast('Sprint yakunlandi!');
            if (wsId !== currentWsId) return;
            loadSprintsTab(page);
            loadBoard(currentWsId);
          });
          acts.appendChild(btnComp);
        }

        const btnViewBoard = document.createElement('button');
        btnViewBoard.className = 'btn-chip-action';
        btnViewBoard.textContent = "Doskada ko'rish";
        btnViewBoard.onclick = () => {
          selectedSprintFilter = s.id;
          const sprintSel = document.getElementById('board-sprint-select');
          if (sprintSel) sprintSel.value = s.id;
          switchTab('board');
          applyFilters();
        };
        acts.appendChild(btnViewBoard);

        const btnDel = document.createElement('button');
        btnDel.className = 'btn-chip-action';
        btnDel.style.color = 'var(--danger)';
        btnDel.textContent = "O'chirish";
        btnDel.onclick = () => {
          tgConfirm("Sprintni o'chirasizmi? (Vazifalar backlogga qaytadi)", async (ok) => {
            if (!ok || wsId !== currentWsId) return;
            await guardAction(btnDel, async () => {
              await api(`/api/workspaces/${wsId}/sprints/${s.id}`, { method: 'DELETE' });
              if (wsId !== currentWsId) return;
              loadSprintsTab(page);
              loadBoard(wsId);
            })();
          });
        };
        acts.appendChild(btnDel);

        container.appendChild(sc);
      });
    }

    // Render Backlog Section
    const backlogCard = document.createElement('div');
    backlogCard.className = 'section-card';
    backlogCard.innerHTML = `
      <div class="section-card-header">
        <div class="section-card-title">📦 Backlog (${backlogData.totalTasks ?? backlogTasks.length} ta vazifa)</div>
        <button type="button" class="btn-chip-action primary" id="btn-backlog-new">+ Backlogga vazifa</button>
      </div>
      <div class="backlog-list"></div>
    `;
    backlogCard.querySelector('#btn-backlog-new').onclick = () => openSheet('create');
    const bList = backlogCard.querySelector('.backlog-list');

    const openSprints = workspaceSprints.filter(s => s.status !== 'COMPLETED');
    if (!backlogTasks.length) {
      bList.innerHTML = `<div class="hint">Backlog bo'sh. Barcha vazifalar sprintlarga taqsimlangan.</div>`;
    } else {
      backlogTasks.forEach(t => {
        const row = document.createElement('div');
        row.className = 'checklist-item';
        row.style.justifyContent = 'space-between';
        row.innerHTML = `
          <div style="min-width:0;flex:1;cursor:pointer;" class="b-info">
            <span class="task-key-badge" style="margin-right:6px;">${t.publicId || 'TASK'}</span>
            <strong class="b-title"></strong>
          </div>
          <div style="display:flex;gap:6px;align-items:center;" class="b-move"></div>
        `;
        row.querySelector('.b-title').textContent = t.title;
        row.querySelector('.b-info').onclick = () => openSheet('view', t.id);

        if (openSprints.length) {
          const sel = document.createElement('select');
          sel.className = 'compact-select';
          sel.innerHTML = `<option value="">Sprintga biriktirish...</option>`;
          openSprints.forEach(sp => {
            const opt = document.createElement('option');
            opt.value = sp.id;
            opt.textContent = sp.name;
            sel.appendChild(opt);
          });
          sel.onchange = guardAction(sel, async () => {
            if (wsId !== currentWsId) return;
            if (!sel.value) return;
            await api(`/api/workspaces/${wsId}/sprints/${sel.value}/tasks`, {
              method: 'POST',
              body: JSON.stringify({ taskIds: [t.id] })
            });
            showToast("Vazifa sprintga qo'shildi");
            if (wsId !== currentWsId) return;
            loadSprintsTab(page);
            loadBoard(currentWsId);
          });
          row.querySelector('.b-move').appendChild(sel);
        }
        bList.appendChild(row);
      });
    }
    pageButtons(backlogCard, page, backlogData.totalPages, loadSprintsTab);
    container.appendChild(backlogCard);
  } catch (e) {
    if (!current() || currentWsId !== wsId) return;
    container.innerHTML = `<div class="empty-placeholder">Sprintlarni yuklashda xatolik: ${escapeHtmlText(e.message)}</div>`;
  }
};

window.openSprintModal = function () {
  openCustomModal("Yangi Sprint yaratish", (body) => {
    body.innerHTML = `
      <div class="form-group">
        <label>Sprint nomi *</label>
        <input type="text" id="sp-name" placeholder="Masalan: Sprint 14 — Backend Optimization">
      </div>
      <div class="form-group">
        <label>Sprint maqsadi (Goal)</label>
        <textarea id="sp-goal" rows="2" placeholder="Ushbu sprintda nimaga erishamiz?"></textarea>
      </div>
      <div class="form-row">
        <div class="form-group">
          <label>Boshlanish sanasi</label>
          <input type="date" id="sp-start">
        </div>
        <div class="form-group">
          <label>Tugash sanasi</label>
          <input type="date" id="sp-end">
        </div>
      </div>
      <div class="detail-actions">
        <button type="button" class="btn-action btn-soft" data-action="close-sheet">Bekor qilish</button>
        <button type="button" class="btn-action btn-primary" id="sp-save">Yaratish</button>
      </div>
    `;
    const save = body.querySelector('#sp-save');
    const wsId = currentWsId;
    save.onclick = guardAction(save, async () => {
      if (currentWsId !== wsId) return;
      const name = body.querySelector('#sp-name').value.trim();
      const goal = body.querySelector('#sp-goal').value.trim();
      const startDate = body.querySelector('#sp-start').value || null;
      const endDate = body.querySelector('#sp-end').value || null;
      if (!name) return tgAlert("Sprint nomini kiriting");
      try {
        await api(endpoints.sprints(currentWsId), {
          method: 'POST',
          body: JSON.stringify({ name, goal, startDate, endDate })
        });
        if (currentWsId !== wsId) return;
        closeSheet();
        showToast("Sprint yaratildi");
        loadSprintsTab();
        loadBoard(currentWsId);
      } catch (e) {}
    });
  });
};

// ===== TAB 3: MY TASKS =====
window.loadMyTasks = async function (page = 0) {
  const current = latestRead('mytasks');
  const container = document.getElementById('mytasks-container');
  container.innerHTML = '<div class="skeleton card" style="height:65px;margin-bottom:10px;"></div>';

  try {
    const res = await api('/api/users/me/tasks?size=100&sort=createdAt,desc&sort=id,asc&page=' + page);
    if (!current()) return;
    const tasks = res?.data?.content || res?.data || [];

    const myTasks = tasks.map(t => {
      const ws = allWorkspaces.find(w => w.id === t.workspaceId);
      return { ...t, wsTitle: ws ? (ws.title || ws.name) : "Loyiha" };
    });

    if (!myTasks.length && page > 0) return loadMyTasks(page - 1);
    if (!myTasks.length) {
      container.innerHTML = `<div class="empty-placeholder"><div style="font-size:36px;margin-bottom:10px;">☕</div>Sizga biriktirilgan faol vazifalar yo'q.</div>`;
      return;
    }

    const groups = { overdue: [], today: [], thisWeek: [], later: [], noDate: [] };
    const today = new Date();
    today.setHours(0, 0, 0, 0);
    const nextWeek = new Date(today);
    nextWeek.setDate(today.getDate() + 7);

    myTasks.forEach(t => {
      if (t.isOverdue) { groups.overdue.push(t); return; }
      if (!t.dueDate) { groups.noDate.push(t); return; }
      const due = new Date(t.dueDate);
      if (due < today) groups.overdue.push(t);
      else if (due.getTime() === today.getTime()) groups.today.push(t);
      else if (due < nextWeek) groups.thisWeek.push(t);
      else groups.later.push(t);
    });

    container.innerHTML = '';
    const renderGroup = (list, title, icon) => {
      if (!list.length) return;
      const g = document.createElement('div');
      g.className = 'section-card';
      g.innerHTML = `<div class="section-card-title" style="margin-bottom:10px;">${icon} <span class="g-t"></span> (${list.length})</div>`;
      g.querySelector('.g-t').textContent = title;
      list.forEach(t => {
        const card = createCard(t);
        const wsChip = document.createElement('div');
        wsChip.style = 'font-size:11px;color:var(--hint-color);margin-bottom:4px;font-weight:600;';
        wsChip.textContent = '📁 ' + t.wsTitle;
        card.insertBefore(wsChip, card.firstChild);
        card.onclick = async () => {
          if (currentWsId !== t.workspaceId) {
            await selectWorkspace(t.workspaceId);
            if (currentWsId === t.workspaceId && current()) openSheet('view', t.id);
          } else {
            openSheet('view', t.id);
          }
        };
        g.appendChild(card);
      });
      container.appendChild(g);
    };

    renderGroup(groups.overdue, "Muddati o'tgan", "🔴");
    renderGroup(groups.today, "Bugun bajarilishi kerak", "📅");
    renderGroup(groups.thisWeek, "Shu haftada", "🟡");
    renderGroup(groups.later, "Keyinroq", "🟢");
    renderGroup(groups.noDate, "Muddatsiz vazifalar", "⚪");
    pageButtons(container, page, res.data?.totalPages, loadMyTasks);
  } catch (e) {
    if (!current()) return;
    container.innerHTML = `<div class="empty-placeholder">Xatolik: ${escapeHtmlText(e.message)}</div>`;
  }
};

// ===== TAB 4: REAL-TIME TEAM CHAT =====
const chatDrafts=new Map(), chatSending=new Set();
function chatDraftKey(){return sessionEpoch+':'+currentUserId+':'+chatScope();}
function saveChatDraft(){
  const input=document.getElementById('chat-msg-input');
  if(!input)return;
  const draft={raw:input.value,reply:chatReplyToId,text:document.getElementById('chat-reply-text')?.textContent||''};
  if(draft.raw||draft.reply)chatDrafts.set(chatDraftKey(),draft); else chatDrafts.delete(chatDraftKey());
}
function restoreChatDraft(){
  const draft=chatDrafts.get(chatDraftKey());
  const input=document.getElementById('chat-msg-input');
  if(input){input.value=draft?.raw||'';input.disabled=chatSending.has(chatDraftKey());}
  chatReplyToId=draft?.reply||null;
  const banner=document.getElementById('chat-reply-banner');
  if(banner)banner.style.display=chatReplyToId?'flex':'none';
  const text=document.getElementById('chat-reply-text');
  if(text)text.textContent=draft?.text||'';
}
function chatScope() {
  return chatChannel + ':' + (activeChatPartner?.id || '');
}

function resetChat() {
  reads.delete('messages');
  cancelChatReply();
  const box=document.getElementById('chat-messages-box');
  if(box){box.replaceChildren();delete box.dataset.nextOlderPage;}
  const input = document.getElementById('chat-msg-input');
  if (input) input.value = '';
}

window.switchChatChannel = function (channel) {
  const changed=channel!==chatChannel;
  if(changed){saveChatDraft();resetChat();}
  chatChannel = channel === 'direct' ? 'direct' : 'public';
  document.querySelectorAll('[data-action="chat-channel"]').forEach(btn => {
    btn.classList.toggle('active', btn.dataset.channel === chatChannel);
  });
  if (chatChannel === 'public') {
    activeChatPartner = null;
    document.getElementById('chat-room-title').textContent = 'Umumiy Jamoa Chati';
    document.getElementById('chat-room-subtitle').textContent = "Barcha jamoa a'zolari uchun ochiq kanal";
  }
  if(changed)restoreChatDraft();
  loadChatTab();
};

window.openAddContactModal = function () {
  openCustomModal("Yangi kontakt qo'shish", (body) => {
    body.innerHTML = `
      <div class="form-group">
        <label>Foydalanuvchi logini (@username) yoki emaili *</label>
        <input type="text" id="contact-username-input" placeholder="Masalan: elshod yoki elshod@mail.com">
      </div>
      <div class="detail-actions">
        <button type="button" class="btn-action btn-soft" data-action="close-sheet">Bekor qilish</button>
        <button type="button" class="btn-action btn-primary" id="btn-save-contact">Qo'shish</button>
      </div>
    `;
    body.querySelector('#btn-save-contact').onclick = async () => {
      const usernameOrEmail = body.querySelector('#contact-username-input').value.trim();
      if (!usernameOrEmail) return tgAlert("Login yoki emailni kiriting");
      try {
        await api('/api/contacts', {
          method: 'POST',
          body: JSON.stringify({ usernameOrEmail })
        });
        closeSheet();
        showToast("Kontakt muvaffaqiyatli qo'shildi!");
        loadChatTab();
      } catch (e) {}
    };
  });
};

window.loadChatTab = async function (loadMessages=true) {
  const current = latestRead('chat');
  const usersListEl = document.getElementById('chat-users-list');
  const msgBox = document.getElementById('chat-messages-box');
  const addContactBtn = document.getElementById('btn-add-contact');
  if (!usersListEl || !msgBox) return;
  const sidebar=usersListEl.closest('.chat-sidebar');if(sidebar)sidebar.dataset.channel=chatChannel;

  if (chatChannel === 'public') {
    if (addContactBtn) addContactBtn.style.display = 'none';
    usersListEl.innerHTML = `
      <div style="padding:16px 12px;color:var(--hint-color);font-size:12px;line-height:1.5;text-align:center;">
        <span style="font-size:24px;display:block;margin-bottom:6px;">💬</span>
        <strong>Umumiy jamoa xonasi</strong><br><br>
        Ushbu xonadagi barcha xabarlar barcha jamoa a’zolari uchun ochiq.<br><br>
        Shaxsiy yozishmalar uchun yuqoridagi <b>Shaxsiy xabar</b> tugmasini bosing.
      </div>
    `;
    if(loadMessages) await loadChatMessages();
    return;
  }

  // Direct channel (Contacts list)
  if (addContactBtn) addContactBtn.style.display = 'inline-flex';

  try {
    const [contactsRes, convsRes] = await Promise.all([
      api('/api/contacts'),
      api('/api/chat/conversations')
    ]);
    if (!current() || chatChannel !== 'direct') return;
    const contacts = contactsRes?.data || [];
    const convs = convsRes?.data || [];
    const contactIds=new Set(contacts.map(u=>u.id)), users=new Map(contacts.map(u=>[u.id,u]));
    convs.forEach(c=>{if(c.user?.id&&!users.has(c.user.id))users.set(c.user.id,c.user)});
    const chatUsers=[...users.values()];
    const unreadMap = {};
    convs.forEach(c => {
      if (c.user?.id) unreadMap[c.user.id] = c.unreadCount || 0;
    });

    usersListEl.innerHTML = '';
    if (!chatUsers.length) {
      usersListEl.innerHTML = `
        <div style="padding:16px 12px;text-align:center;color:var(--hint-color);font-size:12px;line-height:1.4;">
          <span style="font-size:24px;display:block;margin-bottom:6px;">👥</span>
          Hozircha kontaktlar yo'q.<br><br>
          Yuqoridagi <b>+ Kontakt</b> tugmasi orqali do'stlaringizni login nomi bo'yicha qo'shing!
        </div>
      `;
      if (!activeChatPartner) {
        msgBox.innerHTML = '<div class="empty-placeholder">+ Kontakt orqali do\'stingizni qo\'shing va suhbatni boshlang</div>';
        return;
      }
    }

    chatUsers.forEach(u => {
      const item = document.createElement('div');
      item.className = 'chat-user-item' + (activeChatPartner && activeChatPartner.id === u.id ? ' active' : '');
      const unread = unreadMap[u.id] || 0;
      const statusText = u.online ? 'Online' : formatLastSeen(u.lastSeenAt);
      item.innerHTML = `
        <div class="assignee-avatar" style="margin-left:0;">${getInitials(u.fullName || u.name)}</div>
        <div style="min-width:0;flex:1;">
          <div class="u-name" style="font-size:13px;display:flex;align-items:center;justify-content:space-between;">
            <span class="uname-text" style="white-space:nowrap;overflow:hidden;text-overflow:ellipsis;"></span>
            <button type="button" class="del-contact-btn" title="Kontaktni o'chirish" style="background:none;border:none;color:var(--hint-color);font-size:14px;cursor:pointer;padding:0 4px;">×</button>
          </div>
          <div class="hint" style="font-size:11px;display:flex;align-items:center;gap:4px;">
            <span class="online-dot ${u.online ? 'online' : ''}"></span>
            <span style="white-space:nowrap;overflow:hidden;text-overflow:ellipsis;">${statusText}</span>
          </div>
        </div>
        ${unread > 0 ? `<span class="badge-pill">${unread}</span>` : ''}
      `;
      item.querySelector('.uname-text').textContent = [u.fullName || u.name, authFlow.number(u.accountNumber)].filter(Boolean).join(' · ');

      if(!contactIds.has(u.id))item.querySelector('.del-contact-btn').remove();
      else item.querySelector('.del-contact-btn').onclick = (e) => {
        e.stopPropagation();
        tgConfirm("Ushbu kontaktni ro'yxatdan o'chirmoqchimisiz?", async (ok) => {
          if (!ok) return;
          try {
            await api('/api/contacts/' + u.id, { method: 'DELETE' });
            showToast("Kontakt o'chirildi");
            if (activeChatPartner && activeChatPartner.id === u.id) activeChatPartner = null;
            loadChatTab();
          } catch (err) {}
        });
      };

      item.onclick = () => {
        const changed=activeChatPartner?.id!==u.id;
        if(changed){saveChatDraft();resetChat();}
        activeChatPartner = u;
        chatChannel = 'direct';
        if(changed)restoreChatDraft();
        document.querySelectorAll('[data-action="chat-channel"]').forEach(btn => {
          btn.classList.toggle('active', btn.dataset.channel === 'direct');
        });
        document.getElementById('chat-room-title').textContent = u.fullName || u.name;
        document.getElementById('chat-room-subtitle').textContent = '@' + u.name + (u.online ? ' • Online' : (' • ' + formatLastSeen(u.lastSeenAt)));
        api(`/api/chat/direct/${u.id}/read-all`, { method: 'POST' }).catch(() => {});
        loadChatTab();
      };
      usersListEl.appendChild(item);
    });

    if(loadMessages) await loadChatMessages();
  } catch (e) {
    if(!current()||chatChannel!=='direct')return;
    usersListEl.innerHTML='<div class="hint" role="alert">Suhbatlar ro‘yxatini yuklashda xatolik.</div>';
    const retry=document.createElement('button');retry.className='btn-chip-action';retry.textContent='Qayta urinish';retry.onclick=()=>loadChatTab();usersListEl.append(retry);
    if(loadMessages&&activeChatPartner)await loadChatMessages();
  }
};

function formatChatMessageContent(raw) {
  if (!raw) return '';
  let escaped = String(raw)
    .replace(/&/g, '&amp;')
    .replace(/</g, '&lt;')
    .replace(/>/g, '&gt;')
    .replace(/"/g, '&quot;')
    .replace(/'/g, '&#39;');

  escaped = escaped.replace(/```(?:[a-zA-Z0-9]+)?\n?([\s\S]*?)```/g, function(match, code) {
    return `<pre class="chat-code-block" data-action="copy-code" title="Nusxalash uchun bosing"><code>${code}</code></pre>`;
  });

  escaped = escaped.replace(/`([^`\n]+)`/g, function(match, code) {
    return `<code class="chat-inline-code" data-action="copy-code" title="Nusxalash uchun bosing">${code}</code>`;
  });

  escaped = escaped.replace(/\b([A-Z0-9]{2,10}-\d+)\b/g, function(match, key) {
    return `<span class="chat-task-tag" data-action="open-task-by-key" data-task-key="${key}" title="Vazifani ochish">#${key}</span>`;
  });

  return escaped;
}

async function loadChatMessages(page = 0) {
  const current = latestRead('messages');
  const scope = chatScope();
  const msgBox = document.getElementById('chat-messages-box');
  if (!msgBox) return;

  if (chatChannel === 'direct' && !activeChatPartner) {
    msgBox.innerHTML = `<div class="empty-placeholder">Chap ro'yxatdan suhbatdoshni tanlang</div>`;
    return;
  }

  try {
    const url = chatChannel === 'public'
      ? '/api/chat/public?size=40'
      : `/api/chat/direct/${activeChatPartner.id}?size=40`;
    const res = await api(url + '&page=' + page);
    if (!current() || scope !== chatScope()) return;
    const messages = (res?.data?.content || res?.data || []).slice().reverse();
    const height=msgBox.scrollHeight, beforeTop=msgBox.scrollTop, atBottom=height-beforeTop-msgBox.clientHeight<=72;
    const previous=[...msgBox.querySelectorAll('[data-message-id]')], top=msgBox.getBoundingClientRect().top;
    const anchor=previous.find(n=>n.getBoundingClientRect().bottom>top), anchorId=anchor?.dataset.messageId, anchorOffset=anchor?anchor.getBoundingClientRect().top-top:0;
    const nextPage=page?page+1:Math.max(1,Number(msgBox.dataset.nextOlderPage)||1);
    msgBox.dataset.nextOlderPage=String(nextPage);
    const older = document.createDocumentFragment();
    if(!page){
      const ids=new Set(messages.map(m=>String(m.id)));
      const overlap=previous.findIndex(n=>ids.has(n.dataset.messageId));
      const retained=messages.length?previous.slice(0,overlap<0?previous.length:overlap):[];
      msgBox.replaceChildren(...retained);
    }
    msgBox.querySelector('[data-older]')?.remove();
    if (nextPage < res.data?.totalPages) {
      const more = document.createElement('button');
      more.type = 'button';
      more.className = 'btn-chip-action';
      more.dataset.older = 'true';
      more.textContent = 'Avvalgi xabarlar';
      more.onclick = guardAction(more, () => loadChatMessages(nextPage));
      older.append(more);
    }
    if (page && !messages.length) return;
    if (!messages.length) {
      msgBox.innerHTML = `<div class="empty-placeholder">Hali xabarlar yo'q. Birinchi bo'lib yozing!</div>`;
      return;
    }

    messages.forEach(m => {
      if (page && msgBox.querySelector('[data-message-id="' + CSS.escape(m.id) + '"]')) return;
      const isMine = m.senderId === currentUserId;
      const bubble = document.createElement('div');
      bubble.className = 'chat-bubble' + (isMine ? ' mine' : '');

      const timeStr = m.createdAt ? new Date(m.createdAt).toLocaleTimeString([], { hour: '2-digit', minute: '2-digit' }) : '';
      bubble.innerHTML = `
        <div class="chat-bubble-header">
          <span class="cb-author"></span>
          <span>${timeStr}</span>
        </div>
        <div class="cb-reply-slot"></div>
        <div class="cb-content" style="white-space:pre-wrap;word-break:break-word;"></div>
        <div class="chat-reactions-bar"></div>
      `;
      bubble.querySelector('.cb-author').textContent = isMine ? 'Siz' : (m.senderFullName || m.senderName || 'Foydalanuvchi');
      bubble.querySelector('.cb-content').innerHTML = formatChatMessageContent(m.content);

      if (m.replyTo) {
        const rq = document.createElement('div');
        rq.className = 'chat-reply-quote';
        rq.textContent = `${m.replyTo.senderName || ''}: ${m.replyTo.content || ''}`;
        bubble.querySelector('.cb-reply-slot').appendChild(rq);
      }

      const rBar = bubble.querySelector('.chat-reactions-bar');
      ['👍', '❤️', '🔥'].forEach(emoji => {
        const count = (m.reactions || []).filter(r => r.emoji === emoji).length;
        const btn = document.createElement('button');
        btn.className = 'react-btn';
        btn.textContent = `${emoji}${count ? ' ' + count : ''}`;
        btn.onclick = async (e) => {
          e.stopPropagation();
          await api(`/api/chat/${m.id}/reactions`, {
            method: 'POST',
            body: JSON.stringify({ emoji })
          });
          loadChatMessages();
        };
        rBar.appendChild(btn);
      });

      const replyBtn = document.createElement('button');
      replyBtn.className = 'react-btn';
      replyBtn.textContent = '↩ Javob';
      replyBtn.onclick = () => {
        chatReplyToId = m.id;
        document.getElementById('chat-reply-banner').style.display = 'flex';
        document.getElementById('chat-reply-text').textContent = `Javob: ${m.content.substring(0, 50)}`;
        document.getElementById('chat-msg-input').focus();
      };
      rBar.appendChild(replyBtn);

      if (isMine) {
        const delBtn = document.createElement('button');
        delBtn.className = 'react-btn';
        delBtn.style.color = 'var(--danger)';
        delBtn.textContent = '🗑';
        delBtn.onclick = async () => {
          await api(`/api/chat/messages/${m.id}`, { method: 'DELETE' });
          if(scope===chatScope()){bubble.remove();loadChatMessages();}
        };
        rBar.appendChild(delBtn);
      }

      bubble.dataset.messageId = m.id;
      older.append(bubble);
    });
    if(page)msgBox.prepend(older);else msgBox.append(older);
    const more=msgBox.querySelector('[data-older]');if(more)msgBox.prepend(more);
    if(!page&&(atBottom||!previous.length))msgBox.scrollTop=msgBox.scrollHeight;
    else {
      const nextAnchor=anchorId&&msgBox.querySelector('[data-message-id="'+CSS.escape(anchorId)+'"]');
      msgBox.scrollTop=nextAnchor?msgBox.scrollTop+nextAnchor.getBoundingClientRect().top-msgBox.getBoundingClientRect().top-anchorOffset:beforeTop+(page?msgBox.scrollHeight-height:0);
    }
  } catch (e) {
    if (!current() || scope !== chatScope()) return;
    if (e.status === 403 || e.status === 404) resetChat();
  }
}

window.cancelChatReply = function () {
  chatReplyToId = null;
  const banner = document.getElementById('chat-reply-banner');
  if (banner) banner.style.display = 'none';
};

window.sendChatMessage = async function () {
  const inp = document.getElementById('chat-msg-input');
  const raw=inp.value, content=raw.trim(), replyToId=chatReplyToId, epoch=sessionEpoch, draftKey=chatDraftKey();
  if (inp.disabled || !content) return;
  const scope = chatScope();
  if (chatChannel === 'direct' && !activeChatPartner) {
    return tgAlert("Avval suhbatdoshni tanlang");
  }
  inp.disabled = true;chatSending.add(draftKey);
  try {
    if (chatChannel === 'public') {
      await api('/api/chat/public', {
        method: 'POST',
        body: JSON.stringify({ content, replyToId })
      });
    } else {
      await api('/api/chat/direct', {
        method: 'POST',
        body: JSON.stringify({ recipientId: activeChatPartner.id, content, replyToId })
      });
    }
    if(epoch!==sessionEpoch)return;
    const saved=chatDrafts.get(draftKey);if(saved?.raw===raw&&saved.reply===replyToId)chatDrafts.delete(draftKey);
    if(scope!==chatScope())return;
    if(inp.value===raw&&chatReplyToId===replyToId){inp.value='';cancelChatReply();}
    await loadChatMessages();
  } catch (e) {
    if (!e.isHandled) showErrorNotification(e.message);
  } finally {
    chatSending.delete(draftKey);
    if(epoch===sessionEpoch&&scope===chatScope()){inp.disabled=false;if(currentTab==='chat')inp.focus();}
  }
};

// ===== TAB 5: ANALYTICS, VELOCITY & CSV EXPORT =====
function statsWorkspaceId(){
  const selected=document.getElementById('stats-ws')?.value;
  return [selected,currentWsId].find(id=>id&&allWorkspaces.some(w=>w.id===id))||null;
}
function statsStatus(container,message,retry){
  container.replaceChildren();
  const label=document.createElement('div');label.className='hint';label.textContent=message;label.role='status';
  container.append(label);
  if(retry){const btn=document.createElement('button');btn.type='button';btn.className='btn-action btn-soft';btn.textContent='Qayta urinish';btn.onclick=guardAction(btn,retry);container.append(btn);}
}
window.loadStats = async function () {
  const latest=latestRead('stats'), wsId=statsWorkspaceId();
  const current=()=>latest()&&wsId===statsWorkspaceId()&&currentTab==='stats';
  const container=document.getElementById('stats-container');
  if(!container)return;
  if(!wsId){
    statsStatus(container,'Ish maydoni hali tanlanmagan yoki yuklanmagan.',async()=>{await loadWorkspacesList();if(currentTab==='stats')await loadStats();});
    return;
  }
  container.replaceChildren();
  const makeSlot=(parent=container)=>{const slot=document.createElement('div');slot.setAttribute('aria-live','polite');parent.append(slot);return slot;};
  const overviewSlot=makeSlot();
  const chartRow=document.createElement('div');chartRow.className='analytics-two-col';container.append(chartRow);
  const donutSlot=makeSlot(chartRow), prioritySlot=makeSlot(chartRow);
  const detailSlot=makeSlot(), velocitySlot=makeSlot(), reportSlot=makeSlot(), activitySlot=makeSlot();
  const state={report:{pending:true},columns:{pending:true},velocity:{pending:true},activity:{pending:true}};
  const validNumber=n=>typeof n==='number'&&Number.isFinite(n)&&n>=0;
  const validReport=r=>!!r&&[r.totalTasks,r.doneTasks,r.todoTasks,r.inProgressTasks,r.completionPercentage].every(validNumber)&&Array.isArray(r.workload);
  function renderOverview(){
    if(!current())return;
    const rep=state.report.data, hasCols=Array.isArray(state.columns.data);
    if(!rep&&!hasCols){
      donutSlot.replaceChildren();
      statsStatus(overviewSlot,state.report.pending||state.columns.pending?'Asosiy statistika yuklanmoqda…':'Qisman ma’lumot: asosiy statistika yuklanmadi.',state.report.pending||state.columns.pending?null:async()=>{await Promise.allSettled([loadReport(),loadColumns()])});
      return;
    }
    const cols=state.columns.data||[],allTasks=cols.flatMap(c=>(c.tasks||[]).filter(t=>!t.isArchived));
    const doneColIds=new Set(cols.filter(c=>c.isDone===true).map(c=>c.id));
    const firstColId=cols.find(c=>!c.isDone)?.id;
    const total=rep?rep.totalTasks:allTasks.length;
    const completed=rep?rep.doneTasks:allTasks.filter(t=>doneColIds.has(t.columnId)).length;
    const notStarted=rep?rep.todoTasks:allTasks.filter(t=>firstColId&&t.columnId===firstColId&&!doneColIds.has(t.columnId)).length;
    const inProgress=rep?rep.inProgressTasks:Math.max(0,total-completed-notStarted);
    const overdue=hasCols?allTasks.filter(t=>t.isOverdue&&!doneColIds.has(t.columnId)).length:'—';
    const pct=rep?Math.round(rep.completionPercentage):(total?Math.round(completed/total*100):0);
    const totalHours=hasCols?Math.round(allTasks.reduce((sum,t)=>sum+(t.loggedHours||0),0)*10)/10:'—';
    overviewSlot.innerHTML = `
      <div class="stats-grid">
        <div class="stat-card">
          <div class="stat-num" data-count="${total}">${total}</div>
          <div class="stat-label">Jami vazifalar</div>
        </div>
        <div class="stat-card">
          <div class="stat-num" style="color:var(--ok);">${completed} <span style="font-size:15px">(${pct}%)</span></div>
          <div class="stat-label">Bajarilgan vazifalar</div>
        </div>
        <div class="stat-card">
          <div class="stat-num" style="color:var(--btn-color);">${inProgress}</div>
          <div class="stat-label">Jarayonda (Faol)</div>
        </div>
        <div class="stat-card">
          <div class="stat-num" style="color:var(--gold-deep);">${notStarted}</div>
          <div class="stat-label">Boshlanmagan (Rejada)</div>
        </div>
        <div class="stat-card">
          <div class="stat-num" style="color:var(--terracotta);">${overdue}</div>
          <div class="stat-label">Muddati o‘tgan</div>
        </div>
        <div class="stat-card">
          <div class="stat-num">${totalHours==='—'?totalHours:totalHours+' soat'}</div>
          <div class="stat-label">Qayd etilgan ish vaqti</div>
        </div>
      </div>

    `;

    donutSlot.replaceChildren();

    // 1. SVG Donut Chart: Vazifalar holati bo'yicha ulush
    const donutCard = document.createElement('div');
    donutCard.className = 'chart-section';
    donutCard.style.marginBottom = '0';
    const r = 54;
    const circum = 2 * Math.PI * r;
    const safeTotal = Math.max(total, 1);
    const segDone = (completed / safeTotal) * circum;
    const segProg = (inProgress / safeTotal) * circum;
    const segTodo = (notStarted / safeTotal) * circum;

    donutCard.innerHTML = `
      <div class="chart-title"><span>Vazifalar holati ulushi</span><span class="points-badge">${pct}% Bajarildi</span></div>
      <div class="donut-layout">
        <svg class="donut-svg" viewBox="0 0 140 140">
          <circle cx="70" cy="70" r="${r}" fill="none" stroke="var(--sec-bg-color)" stroke-width="16"/>
          <circle cx="70" cy="70" r="${r}" fill="none" stroke="var(--ok)" stroke-width="16"
            stroke-dasharray="${segDone} ${circum}" stroke-dashoffset="0" transform="rotate(-90 70 70)"/>
          <circle cx="70" cy="70" r="${r}" fill="none" stroke="var(--btn-color)" stroke-width="16"
            stroke-dasharray="${segProg} ${circum}" stroke-dashoffset="${-segDone}" transform="rotate(-90 70 70)"/>
          <circle cx="70" cy="70" r="${r}" fill="none" stroke="var(--gold)" stroke-width="16"
            stroke-dasharray="${segTodo} ${circum}" stroke-dashoffset="${-(segDone + segProg)}" transform="rotate(-90 70 70)"/>
          <text x="70" y="66" text-anchor="middle" fill="currentColor" font-size="22" font-weight="800">${pct}%</text>
          <text x="70" y="84" text-anchor="middle" fill="var(--hint-color)" font-size="10" font-weight="700">SAMARADORLIK</text>
        </svg>
        <div class="donut-legend">
          <div class="legend-row"><span class="legend-left"><span class="legend-swatch" style="background:var(--ok)"></span>Bajarildi</span><strong>${completed}</strong></div>
          <div class="legend-row"><span class="legend-left"><span class="legend-swatch" style="background:var(--btn-color)"></span>Jarayonda</span><strong>${inProgress}</strong></div>
          <div class="legend-row"><span class="legend-left"><span class="legend-swatch" style="background:var(--gold)"></span>Boshlanmagan</span><strong>${notStarted}</strong></div>
          <div class="legend-row"><span class="legend-left"><span class="legend-swatch" style="background:var(--terracotta)"></span>Muddati o‘tgan</span><strong>${overdue}</strong></div>
        </div>
      </div>
    `;
    donutSlot.appendChild(donutCard);


    const stamp=document.createElement('div');stamp.className='hint';
    stamp.textContent='Ma’lumot olindi: '+new Date(rep?state.report.timestamp:state.columns.timestamp).toLocaleTimeString([], {hour:'2-digit',minute:'2-digit'});
    overviewSlot.prepend(stamp);
  }
  function renderReport(){
    if(!current())return;
    const rep=state.report.data;
    if(!rep){
      statsStatus(reportSlot,state.report.pending?'Jamoa hisoboti yuklanmoqda…':'Qisman ma’lumot: Jamoa hisoboti hozircha mavjud emas.',state.report.pending?null:loadReport);
      return;
    }
    reportSlot.replaceChildren();
    // 5. Workload List
    const workloadSection = document.createElement('div');
    workloadSection.className = 'chart-section';
    workloadSection.innerHTML = `<div class="chart-title"><span>Jamoa a’zolari samaradorligi</span></div><div class="workload-list"></div>`;
    const workloadList = workloadSection.querySelector('.workload-list');
    const workloads = rep?.workload || [];

    if (workloads.length) {
      workloads.forEach(w => {
        const totW = w.totalAssignedTasks || 0;
        const doneW = w.completedTasks || 0;
        const wPct = totW > 0 ? Math.round((doneW / totW) * 100) : 0;
        const item = document.createElement('div');
        item.className = 'workload-item';
        item.innerHTML = `
          <div class="assignee-avatar" style="margin-left:0;">${escapeHtmlText(getInitials(w.userFullName || w.userName))}</div>
          <div style="flex:1;min-width:0;">
            <div class="wl-name"></div>
            <div class="horiz-bar-track" style="height:6px;margin-top:4px;"><div class="horiz-bar-fill" style="width:${wPct}%;background:var(--ok)"></div></div>
          </div>
          <div class="wl-count">${doneW} / ${totW} (${wPct}%)</div>
        `;
        item.querySelector('.wl-name').textContent = w.userFullName || w.userName;
        workloadList.appendChild(item);
      });
    } else {
      workloadList.innerHTML = '<div class="hint">Hozircha a’zolarga vazifalar biriktirilmagan</div>';
    }
    reportSlot.appendChild(workloadSection);


  }
  function renderColumns(){
    if(!current())return;
    if(!Array.isArray(state.columns.data)){
      prioritySlot.replaceChildren();
      statsStatus(detailSlot,state.columns.pending?'Ustunlar va ish vaqti yuklanmoqda…':'Qisman ma’lumot: ustunlar va ish vaqti yuklanmadi.',state.columns.pending?null:loadColumns);
      return;
    }
    detailSlot.replaceChildren();
    prioritySlot.replaceChildren();
    const cols=state.columns.data,allTasks=cols.flatMap(c=>(c.tasks||[]).filter(t=>!t.isArchived)),total=allTasks.length;
    // 2. Priority Breakdown Horizontal Bars
    const prioCounts = { URGENT: 0, HIGH: 0, MEDIUM: 0, LOW: 0 };
    allTasks.forEach(t => {
      const p = t.priority || 'MEDIUM';
      prioCounts[p] = (prioCounts[p] || 0) + 1;
    });
    const prioCard = document.createElement('div');
    prioCard.className = 'chart-section';
    prioCard.style.marginBottom = '0';
    prioCard.innerHTML = `<div class="chart-title"><span>Ustuvorlik bo‘yicha taqsimot</span></div><div class="horiz-bar-list"></div>`;
    const pList = prioCard.querySelector('.horiz-bar-list');
    [
      { key: 'URGENT', label: '🔥 Shoshilinch (Urgent)', color: 'var(--terracotta)' },
      { key: 'HIGH', label: '🔴 Yuqori (High)', color: '#DC2626' },
      { key: 'MEDIUM', label: '🟡 O‘rtacha (Medium)', color: 'var(--gold-deep)' },
      { key: 'LOW', label: '🟢 Past (Low)', color: 'var(--ok)' }
    ].forEach(item => {
      const cnt = prioCounts[item.key] || 0;
      const w = total > 0 ? Math.round((cnt / total) * 100) : 0;
      const row = document.createElement('div');
      row.className = 'horiz-bar-item';
      row.innerHTML = `
        <div class="horiz-bar-top"><span>${item.label}</span><span>${cnt} ta (${w}%)</span></div>
        <div class="horiz-bar-track"><div class="horiz-bar-fill" style="width:${w}%;background:${item.color}"></div></div>
      `;
      pList.appendChild(row);
    });
    prioritySlot.appendChild(prioCard);

    // 3. Column distribution chart
    const chartSection = document.createElement('div');
    chartSection.className = 'chart-section';
    chartSection.innerHTML = `<div class="chart-title"><span>Ustunlar bo‘yicha yuklama va WIP holati</span></div><div class="bar-chart"></div>`;
    const barChart = chartSection.querySelector('.bar-chart');
    const maxTasks = Math.max(...cols.map(c => c.tasks ? c.tasks.length : 0), 1);

    cols.forEach(c => {
      const count = c.tasks ? c.tasks.filter(t => !t.isArchived).length : 0;
      const h = Math.max((count / maxTasks) * 100, 6);
      const isOverWip = c.wipLimit && c.wipLimit > 0 && count > c.wipLimit;
      const barCol = document.createElement('div');
      barCol.className = 'bar-col';
      barCol.innerHTML = `
        <div class="bar-val" style="${isOverWip ? 'color:var(--terracotta)' : ''}">${c.wipLimit ? `${count}/${c.wipLimit}` : count}</div>
        <div class="bar" style="height:${h}%;background:${isOverWip ? 'var(--terracotta)' : getColColor(c.title)};"></div>
        <div class="bar-label"></div>
      `;
      barCol.querySelector('.bar-label').textContent = c.title;
      barChart.appendChild(barCol);
    });
    detailSlot.appendChild(chartSection);


  }
  function renderVelocity(){
    if(!current())return;
    const velocityRes=state.velocity.data;
    if(!velocityRes){statsStatus(velocitySlot,state.velocity.pending?'Sprint tezligi yuklanmoqda…':'Qisman ma’lumot: sprint tezligi yuklanmadi.',state.velocity.pending?null:loadVelocity);return;}
    velocitySlot.replaceChildren();
    if(!velocityRes.data.sprints.length){statsStatus(velocitySlot,'Sprint hisoboti hali bo‘sh.');return;}
    // 4. Sprint Velocity chart
    const velocities = velocityRes?.data?.sprints || [];
    if (velocities.length > 0) {
      const velSec = document.createElement('div');
      velSec.className = 'chart-section';
      velSec.innerHTML = `<div class="chart-title"><span>Sprint Velocity (Yopilgan Story Pointlar)</span></div><div class="bar-chart"></div>`;
      const vChart = velSec.querySelector('.bar-chart');
      const maxSp = Math.max(...velocities.map(v => v.completedStoryPoints || 0), 1);
      velocities.forEach(v => {
        const sp = v.completedStoryPoints || 0;
        const h = Math.max((sp / maxSp) * 100, 6);
        const bc = document.createElement('div');
        bc.className = 'bar-col';
        bc.innerHTML = `
          <div class="bar-val">${sp} SP</div>
          <div class="bar" style="height:${h}%;background:var(--ok);"></div>
          <div class="bar-label"></div>
        `;
        bc.querySelector('.bar-label').textContent = v.sprintName;
        vChart.appendChild(bc);
      });
      velocitySlot.appendChild(velSec);
    }


  }
  function renderActivities(){
    if(!current())return;
    const activitiesRes=state.activity.data;
    if(!activitiesRes){statsStatus(activitySlot,state.activity.pending?'Harakatlar tarixi yuklanmoqda…':'Qisman ma’lumot: harakatlar tarixi yuklanmadi.',state.activity.pending?null:loadActivity);return;}
    activitySlot.replaceChildren();
    if(!(activitiesRes.data.content||activitiesRes.data).length){statsStatus(activitySlot,'Hozircha harakatlar tarixi bo‘sh.');return;}
    // 6. Recent Workspace Activity Feed
    const acts = activitiesRes?.data?.content || activitiesRes?.data || [];
    if (acts.length > 0) {
      const actSec = document.createElement('div');
      actSec.className = 'chart-section';
      actSec.innerHTML = `<div class="chart-title"><span>So‘nggi harakatlar tarixi (Audit Trail)</span></div><div class="workload-list"></div>`;
      const aList = actSec.querySelector('.workload-list');
      acts.slice(0, 8).forEach(a => {
        const row = document.createElement('div');
        row.className = 'workload-item';
        row.innerHTML = `
          <div class="assignee-avatar" style="margin-left:0;">${escapeHtmlText(getInitials(a.userFullName || a.userName || 'T'))}</div>
          <div style="flex:1;min-width:0;font-size:13px;">
            <strong>${escapeHtmlText(a.userFullName || a.userName || 'Tizim')}</strong>
            <span class="hint"> • ${escapeHtmlText(a.actionType || '')}</span>
            <div class="hint" style="font-size:11.5px;">${escapeHtmlText(a.oldValue || '—')} → ${escapeHtmlText(a.newValue || '—')}</div>
          </div>
        `;
        aList.appendChild(row);
      });
      activitySlot.appendChild(actSec);
    }

  }
  async function request(key,path,validate,render){
    if(!current())return;
    const pending={pending:true};state[key]=pending;render();
    let data;
    try{data=validate(await api(path,{silent:true}));}catch{}
    if(!current()||state[key]!==pending)return;
    state[key]={pending:false,data,timestamp:Date.now()};render();
  }
  const loadReport=()=>request('report','/api/workspaces/'+wsId+'/reports/summary',r=>validReport(r?.data)?r.data:null,()=>{renderOverview();renderReport();});
  const loadColumns=()=>request('columns',endpoints.columns(wsId),r=>Array.isArray(r?.data)?r.data:null,()=>{renderOverview();renderColumns();});
  const loadVelocity=()=>request('velocity','/api/workspaces/'+wsId+'/sprints/velocity',r=>Array.isArray(r?.data?.sprints)?r:null,renderVelocity);
  const loadActivity=()=>request('activity','/api/workspaces/'+wsId+'/activities?size=8',r=>Array.isArray(r?.data?.content||r?.data)?r:null,renderActivities);
  await Promise.allSettled([loadReport(),loadColumns(),loadVelocity(),loadActivity()]);
};

// ===== Live Pomodoro / Focus Timer & Task Dependencies & PDF Export =====
let activeFocusTimer = null;
let focusTimerInterval = null;
let focusTimerLoadedOnce = false;

async function loadActiveFocusTimer() {
  try {
    const res = await api('/api/timers/active');
    activeFocusTimer = res?.data || null;
    renderActiveFocusTimerBanner();
  } catch (e) {}
}

function renderActiveFocusTimerBanner() {
  const banner = document.getElementById('active-timer-banner');
  const titleEl = document.getElementById('active-timer-title');
  const clockEl = document.getElementById('active-timer-clock');
  if (!banner) return;

  if (focusTimerInterval) {
    clearInterval(focusTimerInterval);
    focusTimerInterval = null;
  }

  if (!activeFocusTimer || !activeFocusTimer.taskId) {
    banner.style.display = 'none';
    return;
  }

  banner.style.display = 'flex';
  const code = activeFocusTimer.taskPublicId ? `[${activeFocusTimer.taskPublicId}] ` : '';
  if (titleEl) titleEl.textContent = `🍅 Fokus: ${code}${activeFocusTimer.taskTitle || 'Vazifa'}`;

  let elapsed = Number(activeFocusTimer.elapsedSeconds || 0);
  const targetMin = Number(activeFocusTimer.targetMinutes || 25);

  const updateTick = () => {
    const mm = String(Math.floor(elapsed / 60)).padStart(2, '0');
    const ss = String(elapsed % 60).padStart(2, '0');
    if (clockEl) clockEl.textContent = `⏱ ${mm}:${ss} / ${targetMin}:00 daq`;
    elapsed += 1;
  };
  updateTick();
  focusTimerInterval = setInterval(updateTick, 1000);
}

window.startFocusTimerForCurrentTask = async function () {
  if (!currentTaskId) return;
  try {
    const res = await api('/api/timers/start', {
      method: 'POST',
      body: JSON.stringify({ taskId: currentTaskId, targetMinutes: 25 })
    });
    activeFocusTimer = res?.data || null;
    renderActiveFocusTimerBanner();
    haptic('notification', 'success');
    showToast("🍅 25 daqiqalik Fokus taymeri boshlandi!");
  } catch (e) {}
};

window.stopActiveFocusTimer = async function () {
  try {
    const res = await api('/api/timers/stop', { method: 'POST' });
    const dto = res?.data;
    activeFocusTimer = null;
    renderActiveFocusTimerBanner();
    haptic('notification', 'success');
    showToast(`⏱ Taymer to'xtatildi (+${dto?.loggedHoursAdded || 0} soat yozildi)`);
    if (currentWsId) loadBoard(currentWsId);
    if (currentTaskId) loadWorklogs(currentTaskId);
  } catch (e) {}
};
window.stopFocusTimer = window.stopActiveFocusTimer;

async function loadDependencies(taskId) {
  const scoped=taskScopeGuard(taskId), newest=latestRead('loadDependencies');
  const current=()=>scoped() && newest();
  if(!current()) return;
  const list = document.getElementById('dependencies-list');
  if (!list) return;
  list.innerHTML = '<div class="hint">Yuklanmoqda...</div>';
  try {
    const res = await api(`/api/tasks/${taskId}/dependencies`);
    if(!current()) return;
    const data = res?.data || { blocked: false, blockedBy: [], blocking: [] };
    list.innerHTML = '';

    const blockedBy = data.blockedBy || [];
    const blocking = data.blocking || [];

    if (!blockedBy.length && !blocking.length) {
      list.innerHTML = '<div class="hint" style="margin-bottom:6px;">Bog‘liqliklar (Blocker) biriktirilmagan</div>';
      return;
    }

    blockedBy.forEach(dep => {
      const row = document.createElement('div');
      row.className = 'checklist-item';
      const statusIcon = dep.blockerCompleted ? '✅' : '⛔';
      row.innerHTML = `
        <span class="task-key-badge">${statusIcon} ${escapeHtmlText(dep.blockerPublicId || 'TASK')}</span>
        <span style="flex:1;font-size:12.5px;font-weight:600;">Kutmoqda: ${escapeHtmlText(dep.blockerTitle || '')}</span>
        <button type="button" class="icon-btn sm del-dep" style="color:var(--danger);border:none;">×</button>
      `;
      row.querySelector('.del-dep').onclick = async () => {
        if(!current()) return;
        await api(`/api/tasks/${taskId}/dependencies/${dep.id}`, { method: 'DELETE' });
        loadDependencies(taskId);
      };
      list.appendChild(row);
    });

    blocking.forEach(dep => {
      const row = document.createElement('div');
      row.className = 'checklist-item';
      row.innerHTML = `
        <span class="task-key-badge">🔗 ${escapeHtmlText(dep.blockedPublicId || 'TASK')}</span>
        <span style="flex:1;font-size:12.5px;">Bloklayapti: ${escapeHtmlText(dep.blockedTitle || '')}</span>
        <button type="button" class="icon-btn sm del-dep" style="color:var(--danger);border:none;">×</button>
      `;
      row.querySelector('.del-dep').onclick = async () => {
        if(!current()) return;
        await api(`/api/tasks/${taskId}/dependencies/${dep.id}`, { method: 'DELETE' });
        loadDependencies(taskId);
      };
      list.appendChild(row);
    });
  } catch (e) {
    if(!current()) return;
    list.innerHTML = '<div class="hint">Bog‘liqliklarni yuklashda xatolik</div>';
  }
}

window.addTaskDependency = async function () {
  const inp = document.getElementById('dependency-input');
  const code = inp?.value.trim();
  if (!code || !currentTaskId) return;
  const taskId=currentTaskId, scoped=taskScopeGuard(taskId);
  inp.disabled = true;
  try {
    await api(`/api/tasks/${currentTaskId}/dependencies`, {
      method: 'POST',
      body: JSON.stringify({ blockerTaskIdOrCode: code })
    });
    if(!scoped()) return;
    inp.value = '';
    showToast("Bog'liqlik qo'shildi 🔗");
    loadDependencies(currentTaskId);
  } catch (e) {} finally { inp.disabled = false; }
};

window.exportWorkspacePdf = async function () {
  const wsId = document.getElementById('stats-ws')?.value || currentWsId;
  if (!wsId) return;
  try {
    const headers = {};
    if (token) headers['Authorization'] = 'Bearer ' + token;
    else if (isTma && tg.initData) headers['X-Telegram-Init-Data'] = tg.initData;
    const res = await fetch(`${API}/api/workspaces/${wsId}/export/daily-report.pdf`, { headers });
    if (!res.ok) throw new Error('PDF hisobotni yuklab olishda xatolik');
    const blob = await res.blob();
    const url = URL.createObjectURL(blob);
    const a = document.createElement('a');
    a.href = url;
    a.download = `daily_report_${wsId}.pdf`;
    document.body.appendChild(a);
    a.click();
    setTimeout(() => {
      document.body.removeChild(a);
      URL.revokeObjectURL(url);
    }, 300);
    showToast("📄 PDF hisobot yuklab olindi!");
  } catch (e) {
    tgAlert(e.message || 'PDF yuklab olishda xatolik');
  }
};

window.exportWorkspaceCsv = async function () {
  const wsId = document.getElementById('stats-ws')?.value || currentWsId;
  if (!wsId) return;
  try {
    const csvText = await api(`/api/workspaces/${wsId}/export/csv`);
    const blob = new Blob([csvText], { type: 'text/csv;charset=utf-8;' });
    const url = URL.createObjectURL(blob);
    const a = document.createElement('a');
    a.href = url;
    a.download = `workspace_${wsId}_tasks.csv`;
    document.body.appendChild(a);
    a.click();
    document.body.removeChild(a);
    URL.revokeObjectURL(url);
    showToast("CSV fayl yuklab olindi!");
  } catch (e) {}
};

// ===== TAB 6: WORKSPACE SETTINGS, TEAM, INVITES, LABELS, DIRECTIONS & PROFILE =====
window.loadWorkspaceSettingsTab = async function () {
  const container = document.getElementById('workspace-settings-container');
  if (!container) return;
  container.innerHTML = '<div class="skeleton card" style="height:120px;margin-bottom:12px;"></div>';

  try {
    const [myInvitesRes, membersRes, wsInvitesRes, labelsRes, dirsRes] = await Promise.all([
      api('/api/invitations/me').catch(() => ({ data: [] })),
      currentWsId ? api(endpoints.members(currentWsId)).catch(() => ({ data: [] })) : Promise.resolve({ data: [] }),
      currentWsId ? api(`/api/workspaces/${currentWsId}/invites`).catch(() => ({ data: [] })) : Promise.resolve({ data: [] }),
      currentWsId ? api(endpoints.labels(currentWsId)).catch(() => ({ data: [] })) : Promise.resolve({ data: [] }),
      currentWsId ? api(endpoints.directions(currentWsId)).catch(() => ({ data: [] })) : Promise.resolve({ data: [] })
    ]);

    const myInvites = myInvitesRes?.data || [];
    const members = membersRes?.data || [];
    const wsInvites = wsInvitesRes?.data || [];
    workspaceLabels = labelsRes?.data || [];
    workspaceDirections = dirsRes?.data || [];

    container.innerHTML = '';

    // 1. Incoming Personal Invitations (if any)
    if (myInvites.length > 0) {
      const myInvCard = document.createElement('div');
      myInvCard.className = 'section-card';
      myInvCard.innerHTML = `<div class="section-card-title" style="margin-bottom:10px;">📨 Sizga kelgan taklifnomalar (${myInvites.length})</div><div class="my-inv-list"></div>`;
      const listEl = myInvCard.querySelector('.my-inv-list');
      myInvites.forEach(inv => {
        const row = document.createElement('div');
        row.className = 'checklist-item';
        row.innerHTML = `
          <div style="flex:1;">
            <strong class="inv-ws"></strong>
            <div class="hint">Taklif qiluvchi: <span class="inv-sender"></span> • Rol: ${inv.role}</div>
          </div>
          <button type="button" class="btn-chip-action primary acc-btn">Qabul qilish</button>
          <button type="button" class="btn-chip-action rej-btn" style="color:var(--danger);">Rad etish</button>
        `;
        row.querySelector('.inv-ws').textContent = inv.workspaceTitle || 'Loyiha';
        row.querySelector('.inv-sender').textContent = inv.senderName || 'Admin';
        row.querySelector('.acc-btn').onclick = async () => {
          await api(`/api/invitations/by-id/${inv.id}/accept`, { method: 'POST' });
          showToast("Taklifnoma qabul qilindi!");
          await loadWorkspacesList(inv.workspaceId);
          loadWorkspaceSettingsTab();
        };
        row.querySelector('.rej-btn').onclick = async () => {
          await api(`/api/invitations/by-id/${inv.id}/reject`, { method: 'POST' });
          showToast("Taklifnoma rad etildi");
          loadWorkspaceSettingsTab();
        };
        listEl.appendChild(row);
      });
      container.appendChild(myInvCard);
    }

    // 2. Team Members & Invite Section
    if (currentWsId) {
      const teamCard = document.createElement('div');
      teamCard.className = 'section-card';
      teamCard.innerHTML = `
        <div class="section-card-header">
          <div class="section-card-title">👥 Loyiha a'zolari va Taklifnomalar</div>
          <div style="display:flex;gap:6px;">
            <button type="button" class="btn-chip-action" id="btn-gen-invite-link">🔗 Havola olish</button>
          </div>
        </div>
        <div class="form-row" style="margin-bottom:14px;">
          <input type="text" id="invite-user-input" placeholder="Login yoki email kiriting (masalan: ali yoki ali@mail.com)" style="flex:2;padding:9px 12px;border-radius:10px;border:1px solid var(--line);background:var(--sec-bg-color);">
          <select id="invite-role-select" class="compact-select">
            <option value="MEMBER" selected>MEMBER</option>
            <option value="ADMIN">ADMIN</option>
            <option value="VIEWER">VIEWER</option>
          </select>
          <button type="button" class="btn-action btn-primary" id="btn-send-invite">Taklif qilish</button>
        </div>
        <div id="invite-link-box" style="display:none;margin-bottom:12px;padding:10px;border-radius:10px;background:var(--accent-soft);font-size:12.5px;"></div>
        <div class="members-list"></div>
      `;

      teamCard.querySelector('#btn-send-invite').onclick = async () => {
        const usernameOrEmail = teamCard.querySelector('#invite-user-input').value.trim();
        const role = teamCard.querySelector('#invite-role-select').value;
        if (!usernameOrEmail) return tgAlert("Login yoki email kiriting");
        try {
          await api(`/api/workspaces/${currentWsId}/invites`, {
            method: 'POST',
            body: JSON.stringify({ usernameOrEmail, role })
          });
          showToast("Taklif yuborildi!");
          loadWorkspaceSettingsTab();
        } catch (e) {}
      };

      teamCard.querySelector('#btn-gen-invite-link').onclick = async () => {
        try {
          const res = await api(`/api/workspaces/${currentWsId}/invites/link/regenerate`, {
            method: 'POST',
            body: JSON.stringify({ role: 'MEMBER', durationDays: 7 })
          });
          const data = res?.data;
          const link = data?.telegramMiniappLink || data?.telegramInviteLink || data?.inviteLink;
          const box = teamCard.querySelector('#invite-link-box');
          box.style.display = 'block';
          box.textContent = `Taklif havolasi (nusxa olindi): ${link}`;
          fallbackCopy(link);
        } catch (e) {}
      };

      const mList = teamCard.querySelector('.members-list');
      members.forEach(m => {
        const row = document.createElement('div');
        row.className = 'checklist-item';
        row.innerHTML = `
          <div class="assignee-avatar" style="margin-left:0;">${getInitials(m.fullName || m.name)}</div>
          <div style="flex:1;">
            <strong class="m-name"></strong>
            <div class="hint">@${m.name} • Rol: ${m.role}</div>
          </div>
        `;
        row.querySelector('.m-name').textContent = [m.fullName || m.name, authFlow.number(m.accountNumber)].filter(Boolean).join(' · ');
        if (m.role !== 'OWNER' && m.id !== currentUserId) {
          const roleSel = document.createElement('select');
          roleSel.className = 'compact-select';
          roleSel.style.marginRight = '6px';
          ['ADMIN', 'MEMBER', 'VIEWER'].forEach(r => {
            const opt = document.createElement('option');
            opt.value = r;
            opt.textContent = r;
            if (m.role === r) opt.selected = true;
            roleSel.appendChild(opt);
          });
          roleSel.onchange = async () => {
            try {
              await api(`/api/workspaces/${currentWsId}/members/${m.id}`, {
                method: 'PATCH',
                body: JSON.stringify({ role: roleSel.value })
              });
              showToast("A'zo roli yangilandi: " + roleSel.value);
              loadWorkspaceSettingsTab();
            } catch (err) {
              roleSel.value = m.role;
            }
          };
          row.appendChild(roleSel);

          const rmBtn = document.createElement('button');
          rmBtn.className = 'btn-chip-action';
          rmBtn.style.color = 'var(--danger)';
          rmBtn.textContent = 'Chiqarish';
          rmBtn.onclick = async () => {
            await api(`/api/workspaces/${currentWsId}/members/${m.id}`, { method: 'DELETE' });
            loadWorkspaceSettingsTab();
          };
          row.appendChild(rmBtn);
        }
        mList.appendChild(row);
      });

      wsInvites.forEach(inv => {
        const row = document.createElement('div');
        row.className = 'checklist-item';
        row.innerHTML = `
          <div style="flex:1;">
            <strong>⏳ Kutilayotgan taklif (${inv.type})</strong>
            <div class="hint">${inv.receiverEmail || 'Havola'} • Rol: ${inv.role}</div>
          </div>
          <button type="button" class="btn-chip-action" style="color:var(--danger);">Bekor qilish</button>
        `;
        row.querySelector('button').onclick = async () => {
          await api(`/api/workspaces/${currentWsId}/invites/${inv.id}`, { method: 'DELETE' });
          loadWorkspaceSettingsTab();
        };
        mList.appendChild(row);
      });

      container.appendChild(teamCard);

      // 3. Labels & Directions Management
      const metaCard = document.createElement('div');
      metaCard.className = 'section-card';
      metaCard.innerHTML = `
        <div class="section-card-title" style="margin-bottom:12px;">🏷 Teglar (Labels) va Yo'nalishlar (Directions)</div>
        <div class="form-row" style="margin-bottom:14px;">
          <div>
            <label class="sidebar-label">Yo'nalishlar (Backend, Frontend, QA...)</label>
            <div id="settings-dirs-list" class="badges" style="margin-bottom:8px;"></div>
            <div style="display:flex;gap:6px;">
              <input type="text" id="new-dir-name" placeholder="Yangi yo'nalish nomi..." style="flex:1;padding:7px 10px;border-radius:8px;border:1px solid var(--line);background:var(--sec-bg-color);">
              <button type="button" class="btn-chip-action primary" id="btn-add-dir">+</button>
            </div>
          </div>
          <div>
            <label class="sidebar-label">Teglar (Labels)</label>
            <div id="settings-lbls-list" class="badges" style="margin-bottom:8px;"></div>
            <div style="display:flex;gap:6px;">
              <input type="text" id="new-lbl-name" placeholder="Yangi teg nomi..." style="flex:1;padding:7px 10px;border-radius:8px;border:1px solid var(--line);background:var(--sec-bg-color);">
              <button type="button" class="btn-chip-action primary" id="btn-add-lbl">+</button>
            </div>
          </div>
        </div>
      `;

      const dirsBox = metaCard.querySelector('#settings-dirs-list');
      workspaceDirections.forEach(d => {
        const sp = document.createElement('span');
        sp.className = 'badge direction';
        sp.style.cursor = 'pointer';
        sp.textContent = `${d.name} ×`;
        sp.onclick = async () => {
          await api(`/api/workspaces/${currentWsId}/directions/${d.id}`, { method: 'DELETE' });
          loadWorkspaceSettingsTab();
          loadBoard(currentWsId);
        };
        dirsBox.appendChild(sp);
      });

      const lblsBox = metaCard.querySelector('#settings-lbls-list');
      workspaceLabels.forEach(l => {
        const sp = document.createElement('span');
        sp.className = 'badge';
        sp.style = 'background:var(--sec-bg-color);border:1px solid var(--line);cursor:pointer;';
        sp.textContent = `🏷 ${l.name} ×`;
        sp.onclick = async () => {
          await api(`/api/workspaces/${currentWsId}/labels/${l.id}`, { method: 'DELETE' });
          loadWorkspaceSettingsTab();
          loadBoard(currentWsId);
        };
        lblsBox.appendChild(sp);
      });

      metaCard.querySelector('#btn-add-dir').onclick = async () => {
        const name = metaCard.querySelector('#new-dir-name').value.trim();
        if (!name) return;
        await api(endpoints.directions(currentWsId), { method: 'POST', body: JSON.stringify({ name, color: '#3B82F6' }) });
        loadWorkspaceSettingsTab();
        loadBoard(currentWsId);
      };

      metaCard.querySelector('#btn-add-lbl').onclick = async () => {
        const name = metaCard.querySelector('#new-lbl-name').value.trim();
        if (!name) return;
        await api(endpoints.labels(currentWsId), { method: 'POST', body: JSON.stringify({ name, color: 'BLUE' }) });
        loadWorkspaceSettingsTab();
        loadBoard(currentWsId);
      };

      container.appendChild(metaCard);
    }

    // 4. User Profile, Password & Telegram Bot Link Card
    const profCard = document.createElement('div');
    profCard.className = 'section-card';
    profCard.innerHTML = '<div class="section-card-header"><div class="section-card-title">👤 Shaxsiy profil va Xavfsizlik</div></div><button type="button" class="btn-action btn-primary" id="team-open-profile">Profilga o‘tish</button>';
    profCard.querySelector('#team-open-profile').onclick=()=>switchTab('profile');
    container.appendChild(profCard);

    // 5. Calendar Sync (iCal / Google Calendar) & Telegram Group Integration Card
    const calGroupCard = document.createElement('div');
    calGroupCard.className = 'section-card';
    const currentWsObj = (allWorkspaces || []).find(w => w.id === currentWsId);
    const wsPrefix = currentWsObj?.keyPrefix || currentWsId || 'LOY';
    calGroupCard.innerHTML = `
      <div class="section-card-title" style="margin-bottom:10px;">📆 Kalendar Sinxronizatsiyasi va 👥 Telegram Guruh</div>
      <div class="hint" style="margin-bottom:10px;">Barcha muddatli vazifalaringizni Google Calendar, Apple Calendar yoki Outlook bilan jonli sinxronlang:</div>
      <div style="display:flex;gap:8px;flex-wrap:wrap;margin-bottom:14px;">
        <button type="button" class="btn-chip-action primary" id="btn-get-ical">🔗 iCal (.ics) havolani nusxalash</button>
        <button type="button" class="btn-chip-action" id="btn-open-gcal">📅 Google Calendar'ga qo'shish</button>
      </div>
      <div id="ical-url-box" style="display:none;margin-bottom:12px;padding:10px;border-radius:10px;background:var(--sec-bg-color);font-size:12px;word-break:break-all;"></div>
      <div style="padding-top:12px;border-top:1px solid var(--line);">
        <strong>👥 Telegram Guruh (Supergroup Topics) ulash:</strong>
        <div class="hint" style="margin-top:4px;">Botni jamoa Telegram guruhiga qo'shing va guruh ichida <code>/link_group ${escapeHtmlText(wsPrefix)}</code> buyrug'ini yuboring. Shundan so'ng guruhda <code>/task</code>, <code>#task</code> va <code>/leaderboard</code> ishlaydi!</div>
      </div>
    `;
    calGroupCard.querySelector('#btn-get-ical').onclick = async () => {
      try {
        const res = await api('/api/users/me/calendar-link');
        const link = res?.data?.icsUrl;
        if (link) {
          const box = calGroupCard.querySelector('#ical-url-box');
          box.style.display = 'block';
          box.textContent = link;
          fallbackCopy(link);
          showToast("iCal (.ics) havola nusxalandi!");
        }
      } catch (e) {}
    };
    calGroupCard.querySelector('#btn-open-gcal').onclick = async () => {
      try {
        const res = await api('/api/users/me/calendar-link');
        const gurl = res?.data?.googleCalendarUrl;
        if (gurl) window.open(gurl, '_blank');
      } catch (e) {}
    };
    container.appendChild(calGroupCard);
  } catch (e) {
    container.innerHTML = `<div class="empty-placeholder">Yuklashda xatolik: ${escapeHtmlText(e.message)}</div>`;
  }
};

// ===== TAB 7: DEDICATED PROFILE & DEVELOPER HUB =====
// All self-profile writes share one session-scoped editor. The draft belongs to
// this authenticated account, never to a workspace, theme or replaced DOM node.
let profileState = null;
let profileViewState = null;
const profileFields = {fullName:'prof-fullname-input', name:'prof-name-input'};
function profileValues(user) {
  return {fullName:user?.fullName ?? user?.name ?? '',name:user?.name ?? ''};
}
function activeProfileState() {
  if (!profileState || profileState.epoch !== sessionEpoch || profileState.userId !== currentUserId) {
    const base = profileValues(currentUser);
    profileState = {epoch:sessionEpoch,userId:currentUserId,base,draft:{...base},read:0,
      status:'idle',mutation:null,security:null,error:'',notice:''};
  }
  return profileState;
}
function profileStateCurrent(state) {
  return Boolean(token && state===profileState && state.epoch===sessionEpoch && state.userId===currentUserId);
}
function captureProfileDraft(state) {
  if(profileViewState!==state)return;
  for(const [key,id] of Object.entries(profileFields)){
    const el=document.getElementById(id);
    if(el)state.draft[key]=el.value;
  }
}
function applyProfileRead(state, data) {
  captureProfileDraft(state);
  const next = profileValues(data);
  for(const key of Object.keys(profileFields)){
    if(state.draft[key]===state.base[key])state.draft[key]=next[key];
  }
  state.base=next;
  currentUser=data;
  updateSidebarUser();
}
function profileCanWrite(state) {
  return profileStateCurrent(state)&&state.status==='ready'&&!state.mutation;
}
function profileCanUnlink(state) {
  const security=state.security;
  return Boolean(currentUser?.telegramLinked===true && security &&
    (security.channels.includes('GMAIL') ||
      (currentUser.credentialsConfigured===true && security.enabled===false)));
}
function profileErrorText(error) {
  return error?.status===409 ? 'Profil yangilanmadi yoki bu login band. Ma’lumotlarni tekshirib qayta urinib ko‘ring.'
    : error?.status===403 || error?.message==='AUTH' ? 'Ruxsat tasdiqlanmadi. Qayta kiring yoki profilni yangilang.'
    : 'So‘rov bajarilmadi. Internetni tekshirib, qayta urinib ko‘ring.';
}
function profileKpis() {
  const ws=(typeof allWorkspaces!=='undefined'?allWorkspaces:[]).find(w=>w.id===currentWsId);
  const scope=ws?.title||ws?.name||'Joriy ish maydoni';
  // The board loader exposes the last successful, scoped snapshot. During
  // loading/failure we show unavailable values, not fabricated zeros.
  const ready=Boolean(currentWsId && (
    typeof window.profileBoardKnown==='function' ? window.profileBoardKnown()
      : typeof boardMetadataReady==='function' ? boardMetadataReady()
      : typeof currentMobileBoardMetadata==='function'
        && currentMobileBoardMetadata(currentWsId,boardLoadVersion)
        && boardMetadataState?.status==='ready'));
  if(!ready)return {scope,known:false,assigned:'—',done:'—',remaining:'—'};
  const columns=new Map(colsData.map(c=>[c.id,c]));
  const ownTasks=(tasksData||[]).filter(t=>!t.isArchived &&
    (!t.workspaceId||t.workspaceId===currentWsId) && columns.has(t.columnId) &&
    (t.assignees||[]).some(a=>a.id===currentUserId));
  const done=ownTasks.filter(t=>columns.get(t.columnId)?.isDone===true).length;
  return {scope,known:true,assigned:ownTasks.length,done,remaining:ownTasks.length-done};
}
window.updateProfileKpis=function(){
  if(currentTab!=='profile')return;
  const kpi=profileKpis();
  for(const [id,val] of Object.entries({'profile-kpi-scope':kpi.scope,'profile-kpi-assigned':kpi.assigned,
    'profile-kpi-done':kpi.done,'profile-kpi-remaining':kpi.remaining,
    'profile-kpi-known':kpi.known?'Joriy ish maydonining arxivlanmagan vazifalari.':'Doska ma’lumotlari hali tasdiqlanmagan.'})){
      const el=document.getElementById(id);if(el)el.textContent=String(val);
  }
};
window.openProfileMineBoard=function(){
  if(!currentWsId)return;
  switchTab('board');
  const chip=document.querySelector('#main-filters [data-filter="mine"]');
  if(chip)setFilter(chip);
};
function redrawProfilePreferences(){
  if(currentTab!=='profile')return;
  const state=activeProfileState();
  captureProfileDraft(state);
  renderProfileView(state);
}
window.renderProfileTab = async function () {
  const state=activeProfileState();
  if(!profileStateCurrent(state) || !document.getElementById('profile-container'))return;
  captureProfileDraft(state);
  if(state.mutation){renderProfileView(state);return;}
  const read=++state.read;
  state.status='loading';
  state.security=null;
  state.error='';
  renderProfileView(state);
  try {
    const {data}=await api('/api/me',{silent:true});
    if(!profileStateCurrent(state)||read!==state.read)return;
    if(!data||String(data.id)!==String(state.userId))throw new Error('AUTH');
    applyProfileRead(state,data);
    renderProfileView(state);
    // Verified channels cannot be inferred from the legacy email field.
    if(data.telegramLinked===true){
      try {
        const {data:security}=await api('/api/v2/auth/2fa',{silent:true});
        if(!profileStateCurrent(state)||read!==state.read)return;
        if(security&&typeof security.enabled==='boolean'&&Array.isArray(security.channels))state.security=security;
      } catch {}
    }
    if(!profileStateCurrent(state)||read!==state.read)return;
    captureProfileDraft(state);
    state.status='ready';
    renderProfileView(state);
    if(currentTab==='profile'&&currentUser?.credentialsConfigured===false)authFlow.remind();
  } catch(error) {
    if(!profileStateCurrent(state)||read!==state.read)return;
    captureProfileDraft(state);
    state.status='error';
    state.error=profileErrorText(error);
    renderProfileView(state);
  }
};
function renderProfileView(state) {
  const container=document.getElementById('profile-container');
  if(!container||currentTab!=='profile'||!profileStateCurrent(state))return;
  profileViewState=state;
  const displayName=escapeHtmlText(currentUser?.fullName||currentUser?.name||'Foydalanuvchi');
  const username=escapeHtmlText(currentUser?.name||'user');
  const initials=escapeHtmlText(getInitials(currentUser?.fullName||currentUser?.name||'Foydalanuvchi'));
  const currentTheme=document.documentElement.getAttribute('data-theme')||'light';
  const isAnimDisabled=localStorage.getItem('tc_anim_disabled')==='1';
  const isGamesEnabled=gamesMenuEnabled();
  const kpi=profileKpis();
  const writable=profileCanWrite(state);
  const disabled=writable?'':' disabled';
  const unlinkAllowed=writable&&profileCanUnlink(state);
  const unlinkHint=state.security
    ? 'Telegramni uzishdan oldin boshqa kirish usulini tasdiqlang: Gmail’ni ulang yoki parolni sozlang. Ikki bosqichli himoya yoqilgan bo‘lsa, Gmail kerak.'
    : 'Kirish usullari tasdiqlanmadi. Profilni yangilang.';
  // A fully known snapshot is required before credential or identity mutations.
  const statusText=state.status==='loading'?'Profil ma’lumotlari yangilanmoqda…'
    : state.status==='error'?'Profil ma’lumotlari yangilanmadi. Ko‘rsatilgan eski ma’lumotlar tasdiqlanmagan.'
    : state.mutation?'So‘rov bajarilmoqda…':state.notice;
  container.innerHTML = `
    <!-- Card 1: Identity & Role Badge -->
    <div class="profile-card">
      <div id="profile-status" role="status" aria-live="polite" aria-atomic="true">
        <span>${escapeHtmlText(statusText)}</span>
        ${state.error?'<span class="hint"> '+escapeHtmlText(state.error)+'</span>':''}
        ${state.status==='error'||(state.status==='ready'&&!state.mutation)
          ? '<button type="button" class="btn-chip-action" data-action="retry-profile">'+(state.status==='error'?'Qayta urinish':'Yangilash')+'</button>':''}
      </div>
      <div class="profile-card-header">
        <div class="profile-card-title">👤 Shaxsiy Ma’lumotlar va Rol</div>
        <span class="badge" style="background:var(--accent-soft);color:var(--btn-color);font-weight:700;">${escapeHtmlText(currentUser?.role || 'MEMBER')}</span>
      </div>
      <div style="display:flex;align-items:center;gap:14px;">
        <div class="assignee-avatar lg" style="font-size:22px;width:56px;height:56px;">${initials}</div>
        <div style="min-width:0;flex:1;">
          <h3 style="margin:0;font-size:17px;overflow:hidden;text-overflow:ellipsis;white-space:nowrap;">${displayName}</h3>
          <div class="hint" style="font-size:13px;">@${username} ${authFlow.number(currentUser?.accountNumber)}</div>
        </div>
      </div>
      <div class="form-row">
        <div class="form-group" style="flex:1;">
          <label for="prof-fullname-input">To‘liq ism</label>
          <input type="text" id="prof-fullname-input" autocomplete="name" value="${escapeHtmlText(state.draft.fullName)}"${state.mutation?' readonly':''} style="padding:8px 11px;border-radius:8px;border:1px solid var(--line);background:var(--sec-bg-color);width:100%;">
        </div>
        <div class="form-group" style="flex:1;">
          <label for="prof-name-input">Foydalanuvchi nomi</label>
          <input type="text" id="prof-name-input" autocomplete="username" value="${escapeHtmlText(state.draft.name)}"${state.mutation?' readonly':''} style="padding:8px 11px;border-radius:8px;border:1px solid var(--line);background:var(--sec-bg-color);width:100%;">
        </div>
      </div>
      <div style="display:flex;align-items:center;justify-content:space-between;flex-wrap:wrap;gap:8px;padding-top:10px;border-top:1px solid var(--line);">
        <div>
          <span style="font-size:12.5px;font-weight:700;">✈️ Telegram Bot:</span>
          <span class="hint" style="font-size:12px;">${currentUser?.telegramLinked ? '✅ Ulangan' : '❌ Ulanmagan'}</span>
        </div>
        <div class="profile-action-row">
          ${currentUser?.telegramLinked 
            ? '<button type="button" class="btn-chip-action" style="color:var(--danger);" data-action="unlink-telegram"'+(unlinkAllowed?'':' disabled aria-describedby="profile-unlink-hint"')+'>Telegramni uzish</button>'
            : '<button type="button" class="btn-chip-action primary" data-action="link-telegram"'+disabled+'>🔗 Botga ulash</button>'
          }
          ${isTma && currentUser?.telegramLinked ? `
            <button type="button" class="btn-chip-action" data-action="add-telegram-account"${disabled}>Akkaunt qo‘shish</button>
            <button type="button" class="btn-chip-action" data-action="switch-telegram-account"${disabled}>Akkauntni almashtirish</button>
          ` : ''}
          <button type="button" class="btn-action btn-primary" data-action="save-profile"${disabled} style="padding:6px 14px;font-size:12.5px;">Saqlash</button>
        </div>
      </div>
      ${currentUser?.telegramLinked===true&&!profileCanUnlink(state)?'<div class="hint" id="profile-unlink-hint">'+escapeHtmlText(unlinkHint)+'</div>':''}
    </div>

    <div class="profile-card">
      <button type="button" class="btn-action btn-primary" data-action="auth-flow" data-step="settings"${disabled}>${authFlow.t('Akkaunt xavfsizligi','Account security')}</button>
      <button type="button" class="btn-action" data-action="auth-flow" data-step="devices"${disabled}>${authFlow.t('Faol qurilmalar','Active devices')}</button>
      ${currentUser?.credentialsConfigured === false ? '<button type="button" class="btn-action" data-action="auth-flow" data-step="setup"'+disabled+'>' + authFlow.t('Foydalanuvchi nomi va parolni o‘rnating','Set your username and password') + '</button>' : ''}
    </div>

    <!-- Card 2: Personal Productivity KPIs -->
    <div class="profile-card">
      <div class="profile-card-header">
        <div class="profile-card-title">📊 Shaxsiy Unumdorlik Ko‘rsatkichlari</div>
        <span class="badge" style="background:var(--gold-soft);color:var(--gold-deep);font-weight:700;" id="profile-kpi-scope">${escapeHtmlText(kpi.scope)}</span>
      </div>
      <div class="hint" id="profile-kpi-known">${kpi.known?'Joriy ish maydonining arxivlanmagan vazifalari.':'Doska ma’lumotlari hali tasdiqlanmagan.'}</div>
      <div class="profile-kpi-grid">
        <div class="hero-kpi-chip" style="text-align:center;padding:12px 8px;">
          <div id="profile-kpi-assigned" class="kpi-chip-val" style="color:var(--btn-color);font-size:22px;">${kpi.assigned}</div>
          <div class="kpi-chip-lbl" style="font-size:11px;">Menga biriktirilgan</div>
        </div>
        <div class="hero-kpi-chip" style="text-align:center;padding:12px 8px;">
          <div id="profile-kpi-done" class="kpi-chip-val" style="color:var(--ok);font-size:22px;">${kpi.done}</div>
          <div class="kpi-chip-lbl" style="font-size:11px;">Bajarilgan</div>
        </div>
        <div class="hero-kpi-chip" style="text-align:center;padding:12px 8px;">
          <div id="profile-kpi-remaining" class="kpi-chip-val" style="color:var(--warn);font-size:22px;">${kpi.remaining}</div>
          <div class="kpi-chip-lbl" style="font-size:11px;">Bajarilmagan</div>
        </div>
      </div>
      <div style="display:flex;flex-direction:column;gap:8px;margin-top:6px;">
        <button type="button" class="btn-action btn-soft" data-action="tab" data-tab="mytasks" style="width:100%;justify-content:center;">📋 Mening barcha vazifalarimga o‘tish</button>
        <button type="button" class="btn-chip-action" data-action="profile-board-mine"${currentWsId?'':' disabled'} style="width:100%;justify-content:center;height:34px;">🎯 Doskada faqat mening vazifalarimni ko‘rish</button>
      </div>
    </div>

    <!-- Card 3: Interface & Personal Preferences -->
    <div class="profile-card">
      <div class="profile-card-header">
        <div class="profile-card-title">🎨 Dizayn va Ko‘rinish Sozlamalari</div>
      </div>
      <div>
        <div class="sidebar-label">Mavzuni tanlang</div>
        <div class="theme-cards-grid">
          ${Object.entries(appThemes).map(([name, theme]) => `
            <button type="button" class="theme-card ${currentTheme === name ? 'active' : ''}" data-action="set-theme" data-theme-val="${name}" aria-pressed="${currentTheme === name}">
              <span class="theme-swatch ${name}" aria-hidden="true"></span>
              <span class="theme-title">${theme.label}</span>
            </button>`).join('')}
        </div>
      </div>
      ${currentTheme === 'eclipse' ? Object.entries(eclipseOptions).map(([key, label]) => `
        <label class="ec-option"><span>${label}</span>
          <input type="checkbox" data-eclipse-option="${key}" ${document.documentElement.getAttribute('data-eclipse-' + key) === 'on' ? 'checked' : ''}>
        </label>`).join('') : `
      <div class="setting-toggle-row lunar-hide">
        <div>
          <strong style="font-size:13px;">✦ 3D Vitrina & Piyola</strong>
          <div class="hint" style="font-size:11px;">Bosh sahifadagi 3D vitrinani ko‘rsatish yoki mini-dock rejimiga yig‘ish</div>
        </div>
        <button type="button" class="btn-chip-action" data-action="toggle-hero" style="height:32px;">Almashtirish</button>
      </div>
      <div class="setting-toggle-row">
        <div>
          <strong style="font-size:13px;">${currentTheme === 'lunar' ? 'Oy foni animatsiyasi' : '🍵 Piyola va fon animatsiyalari'}</strong>
          <div class="hint" style="font-size:11px;">${currentTheme === "lunar" ? "Asteroid va ufq nurining harakatini boshqarish" : "Resurslarni tejash uchun 3D aylanish va choy bug‘i harakatini to‘xtatish"}</div>
        </div>
        <button type="button" class="btn-chip-action ${isAnimDisabled ? '' : 'primary'}" data-action="toggle-tea-animation" style="height:32px;">
          ${isAnimDisabled ? 'O‘chirilgan' : 'Yoqilgan'}
        </button>
      </div>`}
      ${typeof Mobile==='undefined'? `
      <div class="setting-toggle-row">
        <div>
          <strong style="font-size:13px;">🎮 Choyxona Arcade menyusi</strong>
          <div class="hint" style="font-size:11px;">O‘yinlar bo‘limini navigatsiya menyusida ko‘rsatish</div>
        </div>
        <button type="button" id="profile-games-menu-toggle" class="btn-chip-action ${isGamesEnabled ? 'primary' : ''}" data-action="toggle-games-menu" style="height:32px;">
          ${isGamesEnabled ? 'Yashirish' : 'Ko‘rsatish'}
        </button>
      </div>` : ''}
    </div>

    <!-- Card 4: Security & Developer Tools -->
    <div class="profile-card">
      <div class="profile-card-header">
        <div class="profile-card-title">🛡 Xavfsizlik va Dasturchi Vositalari</div>
      </div>
      <div style="display:flex;flex-direction:column;gap:10px;">
        <button type="button" class="btn-chip-action" data-action="open-change-password"${disabled}${currentUser?.credentialsConfigured===false?' disabled':''} style="height:38px;justify-content:flex-start;padding:0 14px;">
          🔒 Parolni o‘zgartirish (Change Password)
        </button>
        <button type="button" class="btn-chip-action" data-action="clear-local-cache"${state.mutation?' disabled':''} style="height:38px;justify-content:flex-start;padding:0 14px;">
          🧹 Lokal keshni tozalash va qayta yuklash
        </button>
        <button type="button" class="btn-chip-action" data-action="logout" style="height:38px;justify-content:flex-start;padding:0 14px;color:var(--danger);border-color:rgba(239,68,68,0.3);">
          🚪 Chiqish (Tizimdan chiqish)
        </button>
      </div>
    </div>
  `;

  for(const [key,id] of Object.entries(profileFields)){
    const el=document.getElementById(id);
    if(el)el.oninput=()=>{if(profileStateCurrent(state)&&profileViewState===state)state.draft[key]=el.value;};
  }
  container.setAttribute('aria-busy',String(state.status==='loading'||Boolean(state.mutation)));
}
// The existing credential-setup flow also updates the username. Merge its
// server response without discarding the user's unrelated profile draft.
window.applyProfileUsernameChange=function(data,epoch){
  if(epoch!==sessionEpoch||!token||!data||String(data.id)!==String(currentUserId))return false;
  const state=activeProfileState();
  captureProfileDraft(state);
  ++state.read;
  currentUser={...currentUser,...data};
  state.base=profileValues(currentUser);
  state.draft.name=state.base.name;
  updateSidebarUser();
  if(currentTab==='profile'){renderProfileView(state);void renderProfileTab();}
  return true;
};
window.saveProfileData=async function(){
  const state=activeProfileState();
  if(!profileCanWrite(state))return;
  captureProfileDraft(state);
  const payload={};
  for(const key of Object.keys(profileFields)){
    const value=state.draft[key].trim();
    if(value!==state.base[key])payload[key]=value;
  }
  if(!Object.keys(payload).length){state.notice='O‘zgarish yo‘q.';state.error='';renderProfileView(state);return;}
  state.mutation='save';++state.read;state.error='';state.notice='';
  renderProfileView(state);
  try{
    const {data}=await api('/api/users/me',{method:'PATCH',body:JSON.stringify(payload),silent:true},false);
    if(!profileStateCurrent(state))return;
    if(!data||String(data.id)!==String(state.userId)){
      state.status='error';throw new Error('INVALID_RESPONSE');
    }
    currentUser={...currentUser,...data};
    state.base=profileValues(currentUser);state.draft={...state.base};
    updateSidebarUser();
    state.notice='Profil saqlandi.';
  }catch(error){
    if(profileStateCurrent(state))state.error=profileErrorText(error);
  }finally{
    if(profileStateCurrent(state)){state.mutation=null;renderProfileView(state);}
  }
};

window.changeTelegramAccount = async function (add, button) {
  if (!isTma || button.disabled || (add && !window.confirm('Yangi akkaunt yaratilsinmi?'))) return;
  button.disabled = true;
  try {
    const session = add ? (await api(telegramAuth + '/accounts', {
      method: 'POST', body: JSON.stringify({ initData: tg.initData })
    }, false)).data : await miniAppLogin();
    await storeSession(session);
    location.reload();
  } catch (error) {
    if (error.message !== 'AUTH' && !error.isHandled) showErrorNotification(error.message);
  } finally {
    button.disabled = false;
  }
};

window.linkTelegramAccount=async function(){
  const state=activeProfileState();
  if(!profileCanWrite(state)||currentUser?.telegramLinked)return;
  captureProfileDraft(state);state.mutation='link';++state.read;state.error='';state.notice='';
  renderProfileView(state);
  let refresh=false;
  try{
    if(isTma){
      await api('/api/users/me/telegram',{method:'POST',body:JSON.stringify({initData:tg.initData}),silent:true},false);
      if(!profileStateCurrent(state))return;
      refresh=true;state.notice='Telegram akkauntga ulandi.';
    }else{
      const {data}=await api('/api/users/me/telegram-link-token',{silent:true},false);
      if(!profileStateCurrent(state))return;
      if(data?.link){
        if(typeof Mobile!=='undefined'&&Mobile.open)await Mobile.open(data.link);
        else window.open(data.link,'_blank','noopener');
      }else if(data?.token)fallbackCopy('/start '+data.token);
      else throw new Error('INVALID_RESPONSE');
      state.notice='Botda ulanishni tasdiqlang, so‘ng profilni yangilang.';
    }
  }catch(error){if(profileStateCurrent(state))state.error=profileErrorText(error);}
  finally{
    if(profileStateCurrent(state)){state.mutation=null;renderProfileView(state);if(refresh)await renderProfileTab();}
  }
};
window.unlinkTelegramAccount=async function(){
  const state=activeProfileState();
  if(!profileCanWrite(state)||!profileCanUnlink(state))return;
  captureProfileDraft(state);state.mutation='unlink';++state.read;state.error='';state.notice='';
  renderProfileView(state);
  let refresh=false;
  try{
    const confirmed=await new Promise(resolve=>tgConfirm('Telegram hisobini uzishni tasdiqlaysizmi?',resolve));
    if(!confirmed||!profileStateCurrent(state)||!profileCanUnlink(state))return;
    await api('/api/users/me/telegram',{method:'DELETE',silent:true},false);
    if(!profileStateCurrent(state))return;
    currentUser={...currentUser,telegramLinked:false};state.security=null;
    state.notice='Telegram hisobi uzildi.';refresh=true;
  }catch(error){if(profileStateCurrent(state)){state.error=profileErrorText(error);state.security=null;}}
  finally{
    if(profileStateCurrent(state)){state.mutation=null;renderProfileView(state);if(refresh)await renderProfileTab();}
  }
};
window.toggleTeaAnimationPreference = function () {
  const enabled = document.documentElement.dataset.eclipseMotion === 'off';
  setEclipseOption('motion', enabled);
  showToast(enabled ? 'Animatsiyalar yoqildi' : 'Animatsiyalar o‘chirildi');
  haptic('impact', 'light');
  if (currentTab === 'profile') redrawProfilePreferences();
};

window.clearLocalCache = function () {
  browserSession.purge();
  showToast("🧹 Lokal kesh tozalandi!");
  haptic('notification', 'success');
  setTimeout(() => location.reload(), 400);
};

window.copyCodeSnippet = async function (el) {
  const code = el.innerText || el.textContent;
  if (!code) return;
  try {
    await navigator.clipboard.writeText(code);
    showToast("Nusxalandi! 📋");
    haptic('notification', 'success');
  } catch (err) {
    showToast("Nusxalandi: " + code.substring(0, 20));
  }
};

window.openTaskByKey = function (taskKey) {
  if (!taskKey) return;
  const key = taskKey.toUpperCase().replace(/^#/, '');
  const found = (tasksData || []).find(t => (t.publicId || '').toUpperCase() === key);
  if (found) {
    openSheet('view', found.id);
  } else {
    showToast(`Vazifa topilmadi: ${key}`);
  }
};

window.sendQuickDevMsg = function (msg) {
  if (!msg) return;
  const inp = document.getElementById('chat-msg-input');
  if (inp) {
    inp.value = (inp.value ? inp.value + ' ' : '') + msg;
    inp.focus();
  }
};

// ===== Workspace Create Modal & Notifications Drawer =====
window.openWorkspaceModal = function () {
  openCustomModal("Yangi loyiha (Workspace) yaratish", (body) => {
    body.innerHTML = `
      <div class="form-group">
        <label>Loyiha nomi *</label>
        <input type="text" id="ws-modal-title" placeholder="Masalan: Mobile Banking App">
      </div>
      <div class="form-group">
        <label>Qisqacha tavsif</label>
        <textarea id="ws-modal-desc" rows="2" placeholder="Loyiha maqsadi..."></textarea>
      </div>
      <div class="detail-actions">
        <button type="button" class="btn-action btn-soft" data-action="close-sheet">Bekor qilish</button>
        <button type="button" class="btn-action btn-primary" id="ws-modal-save">Yaratish</button>
      </div>
    `;
    body.querySelector('#ws-modal-save').onclick = async () => {
      const title = body.querySelector('#ws-modal-title').value.trim();
      const description = body.querySelector('#ws-modal-desc').value.trim();
      if (!title) return tgAlert("Loyiha nomini kiriting");
      try {
        const res = await api(endpoints.workspaces, {
          method: 'POST',
          body: JSON.stringify({ title, description, bgColor: '#4f46e5', initDefaultColumns: true })
        });
        closeSheet();
        showToast("Yangi loyiha yaratildi!");
        await loadWorkspacesList(res?.data?.id);
      } catch (e) {}
    };
  });
};

async function refreshNotificationsBadge() {
  try {
    const res = await api('/api/notifications?size=30');
    const items = res?.data?.content || res?.data || [];
    const unread = items.filter(n => !n.read).length;
    const badge = document.getElementById('notif-badge');
    if (badge) {
      badge.style.display = unread > 0 ? 'grid' : 'none';
      badge.textContent = unread > 99 ? '99+' : unread;
    }
  } catch (e) {}
}

window.openNotificationsModal = async function () {
  openCustomModal("Bildirishnomalar", async (body) => {
    body.innerHTML = '<div class="hint">Yuklanmoqda...</div>';
    try {
      const res = await api('/api/notifications?size=30');
      const items = res?.data?.content || res?.data || [];
      body.innerHTML = `
        <div style="display:flex;justify-content:flex-end;margin-bottom:10px;">
          <button type="button" class="btn-chip-action" id="btn-read-all-notifs">✓ Barchasini o'qilgan qilish</button>
        </div>
        <div id="notifs-list-box" style="max-height:360px;overflow-y:auto;"></div>
      `;
      body.querySelector('#btn-read-all-notifs').onclick = async () => {
        await api('/api/notifications/read-all', { method: 'PUT' });
        refreshNotificationsBadge();
        openNotificationsModal();
      };
      const listBox = body.querySelector('#notifs-list-box');
      if (!items.length) {
        listBox.innerHTML = '<div class="empty-placeholder">Bildirishnomalar yo\'q</div>';
        return;
      }
      items.forEach(n => {
        const row = document.createElement('div');
        row.className = 'checklist-item';
        row.style.opacity = n.read ? '0.65' : '1';
        row.innerHTML = `
          <div style="flex:1;">
            <strong class="n-title"></strong>
            <div class="hint n-msg"></div>
          </div>
        `;
        row.querySelector('.n-title').textContent = n.title || 'Xabar';
        row.querySelector('.n-msg').textContent = n.message || '';
        row.onclick = async () => {
          if (!n.read) {
            await api(`/api/notifications/${n.id}/read`, { method: 'PUT' });
            refreshNotificationsBadge();
          }
          if (n.referenceId && tasksData.some(t => t.id === n.referenceId)) {
            openSheet('view', n.referenceId);
          }
        };
        listBox.appendChild(row);
      });
    } catch (e) {
      body.innerHTML = '<div class="hint">Xatolik yuz berdi</div>';
    }
  });
};

// ===== Share & Clipboard =====
window.shareTask = function () {
  if (!currentTaskId) return;
  const currentTask = tasksData.find(t => t.id === currentTaskId);
  const taskTitle = currentTask ? currentTask.title : 'Vazifa';
  const url = botUsername
    ? `https://t.me/${botUsername}?start=task_${currentTaskId}`
    : `${location.origin}/app/?task=${currentTaskId}`;

  haptic('selection');

  if (isTma && tg.switchInlineQuery) {
    try {
      tg.switchInlineQuery(`task_${currentTaskId}`, ['users', 'groups', 'channels']);
      return;
    } catch (e) {}
  }

  if (isTma && tg.openTelegramLink) {
    try {
      const shareUrl = `https://t.me/share/url?url=${encodeURIComponent(url)}&text=${encodeURIComponent(taskTitle)}`;
      tg.openTelegramLink(shareUrl);
      return;
    } catch (e) {}
  }

  if (navigator.share) {
    navigator.share({
      title: taskTitle,
      text: `Vazifa: ${taskTitle}`,
      url: url
    }).catch(() => fallbackCopy(url));
    return;
  }

  fallbackCopy(url);
};

function fallbackCopy(text) {
  if (navigator.clipboard && navigator.clipboard.writeText) {
    navigator.clipboard.writeText(text).then(() => showToast('Havola nusxalandi!')).catch(() => {});
    return;
  }
  const el = document.createElement('textarea');
  el.value = text;
  document.body.appendChild(el);
  el.select();
  try {
    document.execCommand('copy');
    showToast('Havola nusxalandi!');
  } catch (e) {}
  document.body.removeChild(el);
}

// ===== Real-Time WebSocket Client (STOMP 1.2) =====
let ws = null;
let stompReady = false;
let wasConnected = false;
let draggingWorkspace = null;
let pendingBoardSync = null;
let syncTimer;
let pendingBoardMetadata=false;
function queueBoardSync(metadata=true){
  if(!token||!currentWsId)return;
  if(pendingBoardSync!==currentWsId)pendingBoardMetadata=false;
  pendingBoardSync=currentWsId;pendingBoardMetadata=pendingBoardMetadata||metadata;
  clearTimeout(syncTimer);
  syncTimer=setTimeout(()=>{
    if(draggingWorkspace||!pendingBoardSync)return;
    const id=pendingBoardSync;
    if(activeBoardRead?.ws===id&&activeBoardRead.current())return;
    const refreshMetadata=pendingBoardMetadata;
    pendingBoardSync=null;pendingBoardMetadata=false;
    if(token&&currentWsId===id)void loadBoard(id,{reuseMetadata:!refreshMetadata});
  },120);
}

let wsSubscribedWsId = null;
let wsHeartbeatTimer = null;
let wsReconnectTimer = null;
let wsReconnectAttempts = 0;
let wsIntentionallyClosed = false;
let wsAuthFailed = false;


function disconnectWebSocket() {
  wsIntentionallyClosed = true;
  stompReady = false;
  wsSubscribedWsId = pendingBoardSync = null;
  clearTimeout(syncTimer);
  stopWsHeartbeat();
  if (wsReconnectTimer) {
    clearTimeout(wsReconnectTimer);
    wsReconnectTimer = null;
  }
  if (ws) {
    try { ws.close(); } catch (e) {}
    ws = null;
  }
}

window.promptLogout = function () {
  tgConfirm("Haqiqatan ham hisobingizdan chiqmoqchimisiz?", (ok) => {
    if (ok) window.logout();
  });
};

window.openChangePasswordModal = function () {
  openCustomModal("Parolni o'zgartirish", (body) => {
    const epoch=sessionEpoch;
    const revision=sheetRevision;
    body.innerHTML = `
      <div class="form-group">
        <label for="cp-old-pass">Joriy parol</label>
        <input type="password" id="cp-old-pass" placeholder="••••••••" autocomplete="current-password">
      </div>
      <div class="form-group">
        <label for="cp-new-pass">Yangi parol (kamida 8 ta belgi, bosh harf va raqam) *</label>
        <input type="password" id="cp-new-pass" placeholder="••••••••" autocomplete="new-password">
      </div>
      <div class="form-group">
        <label for="cp-confirm-pass">Yangi parolni takrorlang *</label>
        <input type="password" id="cp-confirm-pass" placeholder="••••••••" autocomplete="new-password">
      </div>
      <div class="detail-actions">
        <button type="button" class="btn-action btn-soft" data-action="close-sheet">Bekor qilish</button>
        <button type="button" class="btn-action btn-primary" id="btn-submit-change-pass">Parolni saqlash</button>
      </div>
    `;
    const submit=body.querySelector('#btn-submit-change-pass');
    submit.onclick = async () => {
      if(submit.disabled||epoch!==sessionEpoch||revision!==sheetRevision)return;
      const oldPassword = body.querySelector('#cp-old-pass').value;
      const newPassword = body.querySelector('#cp-new-pass').value;
      const confirmPassword = body.querySelector('#cp-confirm-pass').value;

      if (!oldPassword) return tgAlert('Joriy parolni kiriting.');
      if (!authFlow.validNewPassword(newPassword)) {
        return tgAlert('Kamida 8 ta belgi, bosh harf va raqam kiriting. Chegara 72 bayt.');
      }
      if (newPassword !== confirmPassword) {
        return tgAlert("Yangi parollar bir-biriga mos kelmadi");
      }

      submit.disabled=true;
      try {
        await api('/api/users/me/change-password', {
          method: 'POST',
          body: JSON.stringify({ oldPassword, newPassword }), silent:true
        },false);
        if(epoch===sessionEpoch)await window.logout("passwordChanged");
      } catch (e) {
        if(epoch===sessionEpoch&&revision===sheetRevision)tgAlert(profileErrorText(e));
      } finally {
        if(epoch===sessionEpoch&&revision===sheetRevision)submit.disabled=false;
      }
    };
  });
};

window.logout = async function (reason) {
  if (!token) return;
  ++sessionEpoch;
  chatDrafts.clear();chatSending.clear();
  ++boardLoadVersion;
  disconnectWebSocket();
  token = null;
  currentUser = currentUserId = currentWsId = null;
  clearBoardData();
  closeSheet();
  document.getElementById('app-shell').hidden = true;
  let next = reason==='passwordChanged'?'#passwordChanged':'#login';
  try { await browserSession.logout(); }
  catch { if(reason!=='passwordChanged')next = '#logoutFailed'; }
  // A fragment change alone retains the signed-in DOM and event handlers.
  history.replaceState(null, '', '/app/' + next);
  location.reload();
};

function updateLiveIndicator(status) {
  const el = document.getElementById('live-indicator');
  if (!el) return;
  el.className = 'live-indicator ' + status;
  const txt = el.querySelector('.live-text');
  if (txt) {
    if (status === 'connected') txt.textContent = 'Jonli';
    else if (status === 'connecting') txt.textContent = 'Ulanmoqda';
    else txt.textContent = 'Oflayn';
  }
}

function initWebSocket() {
  if (!token) return;
  wsIntentionallyClosed = false;
  if (ws && (ws.readyState === WebSocket.OPEN || ws.readyState === WebSocket.CONNECTING)) {
    return;
  }

  const proto = location.protocol === 'https:' ? 'wss:' : 'ws:';
  const wsUrl = `${proto}//${location.host}/ws`;

  try {
    updateLiveIndicator('connecting');
    const socket = new WebSocket(wsUrl);
    ws = socket;

    ws.onopen = () => {
      if (ws !== socket) return;
      const connectFrame = `CONNECT\naccept-version:1.2,1.1,1.0\nheart-beat:10000,10000\nAuthorization:Bearer ${token}\n\n\0`;
      ws.send(connectFrame);
    };

    ws.onmessage = (event) => {
      if (ws !== socket) return;
      const data = event.data;
      if (typeof data !== 'string') return;

      if (data.startsWith('CONNECTED')) {
        if (stompReady) return;
        stompReady = true;
        wsReconnectAttempts = 0;
        if (wasConnected) {
          queueBoardSync();
          if (currentTab === 'chat') loadChatMessages();
          refreshNotificationsBadge();
        }
        wasConnected = true;
        updateLiveIndicator('connected');
        startWsHeartbeat();
        if (currentWsId) subscribeWsWorkspace(currentWsId);
        // Subscribe to public chat, events and personal notifications
        ws.send(`SUBSCRIBE\nid:sub-pub-chat\ndestination:/topic/public-chat\n\n\0`);
        ws.send(`SUBSCRIBE\nid:sub-pub-chat-events\ndestination:/topic/public-chat-events\n\n\0`);
        ws.send(`SUBSCRIBE\nid:sub-user-chat\ndestination:/user/queue/private-chat\n\n\0`);
        ws.send(`SUBSCRIBE\nid:sub-user-chat-events\ndestination:/user/queue/chat-events\n\n\0`);
        ws.send(`SUBSCRIBE\nid:sub-user-notif\ndestination:/user/queue/notifications\n\n\0`);
      } else if (data.startsWith('ERROR')) {
        if (data.toLowerCase().includes('unauthorized') || data.toLowerCase().includes('token')) {
          wsAuthFailed = true;
          try { ws.close(); } catch (e) {}
        }
      } else if (data.startsWith('MESSAGE')) {
        const bodyIndex = data.indexOf('\n\n');
        if (bodyIndex !== -1) {
          const body = data.substring(bodyIndex + 2).replace(/\0$/, '');
          try {
            const eventObj = JSON.parse(body);
            handleRealTimeEvent(eventObj, data);
          } catch (err) {}
        }
      }
    };

    ws.onclose = () => {
      if (ws !== socket) return;
      stopWsHeartbeat();
      stompReady = false;
      wsSubscribedWsId = null;
      updateLiveIndicator('disconnected');
      if (!wsIntentionallyClosed) scheduleWsReconnect(wsAuthFailed);
    };

    ws.onerror = () => {
      if (ws !== socket) return;
      try { ws.close(); } catch (e) {}
    };
  } catch (e) {
    scheduleWsReconnect();
  }
}

function startWsHeartbeat() {
  stopWsHeartbeat();
  wsHeartbeatTimer = setInterval(() => {
    if (ws && ws.readyState === WebSocket.OPEN) ws.send('\n');
  }, 15000);
}

function stopWsHeartbeat() {
  if (wsHeartbeatTimer) {
    clearInterval(wsHeartbeatTimer);
    wsHeartbeatTimer = null;
  }
}

function scheduleWsReconnect(forcedDueToAuth = false) {
  if (wsReconnectTimer || wsIntentionallyClosed) return;
  wsReconnectAttempts++;
  const delay = Math.min(1000 * Math.pow(1.5, wsReconnectAttempts), 15000);
  wsReconnectTimer = setTimeout(async () => {
    wsReconnectTimer = null;
    if (wsIntentionallyClosed) return;
    if (forcedDueToAuth || isTokenExpiredOrNear(token)) {
      try {
        await refreshAuthToken();
        wsAuthFailed = false;
      } catch (err) {
        if(token&&!wsIntentionallyClosed)scheduleWsReconnect(true);
        return;
      }
    }
    if (token && !wsIntentionallyClosed) initWebSocket();
  }, delay);
}

function subscribeWsWorkspace(wsId) {
  if (!stompReady || !ws || ws.readyState !== WebSocket.OPEN || !wsId || wsSubscribedWsId === wsId) return;
  if (wsSubscribedWsId && wsSubscribedWsId !== wsId) {
    ws.send(`UNSUBSCRIBE\nid:sub-ws-${wsSubscribedWsId}\n\n\0`);
  }
  wsSubscribedWsId = wsId;
  ws.send(`SUBSCRIBE\nid:sub-ws-${wsId}\ndestination:/topic/workspace/${wsId}\n\n\0`);
}

function handleRealTimeEvent(ev, rawFrame = '') {
  const destination=rawFrame.split(/\r?\n\r?\n/,1)[0].match(/^destination:([^\r\n]+)$/m)?.[1]||'';
  const isPublic=['/topic/public-chat','/topic/public-chat-events'].includes(destination);
  const isPrivate=/^\/(?:user\/)?queue\/(?:private-chat|chat-events)(?:-user[^/]*)?$/.test(destination);
  if(isPublic||isPrivate){
    if(currentTab!=='chat')return;
    const d=ev?.data||ev||{}, partner=activeChatPartner?.id;
    const node=d.messageId&&document.querySelector('[data-message-id="'+CSS.escape(d.messageId)+'"]');
    const direct=partner&&(d.senderId===currentUserId&&d.recipientId===partner||d.senderId===partner&&d.recipientId===currentUserId||node||d.readBy===partner&&d.conversationWith===currentUserId);
    const matches=isPublic?chatChannel==='public':chatChannel==='direct'&&direct;
    if(matches){if(ev?.type==='MESSAGE_DELETED'&&node)node.remove();loadChatMessages();}
    if(isPrivate&&chatChannel==='direct')loadChatTab(false);
    return;
  }
  if (rawFrame.includes('/queue/notifications')) {
    refreshNotificationsBadge();
    return;
  }
  if (!ev || !ev.type) return;
  if (ev.workspaceId && currentWsId && ev.workspaceId !== currentWsId) return;

  const type=ev.type,data=ev.data;
  if(['TASK_CREATED','TASK_UPDATED','TASK_MOVED','TASK_DELETED'].includes(type))rememberBoardChange(type,data,ev.workspaceId||currentWsId);
  if(draggingWorkspace||document.querySelector('.sortable-ghost'))return queueBoardSync(!/^(TASK_|CHECKLIST_|COMMENT_|WORKLOG_|ATTACHMENT_|DEPENDENCY_)/.test(type));

  switch (type) {
    case 'TASK_CREATED':
      if (data && data.id && !tasksData.some(t => t.id === data.id)) {
        tasksData.push(data);
        renderBoard();
      }
      break;
    case 'TASK_UPDATED':
    case 'TASK_MOVED':
      if (data && data.id) {
        const idx = tasksData.findIndex(t => t.id === data.id);
        if (idx !== -1) tasksData[idx] = { ...tasksData[idx], ...data };
        else tasksData.push(data);
        renderBoard();
      }
      break;
    case 'TASK_DELETED':
      {
        const deletedId = data?.taskId || data?.id || (typeof data === 'string' ? data : null);
        if (deletedId) {
          tasksData = tasksData.filter(t => t.id !== deletedId);
          renderBoard();
          if (currentTaskId === deletedId) closeSheet();
        }
      }
      break;
    default:
      if(currentWsId)queueBoardSync(!/^(CHECKLIST_|COMMENT_|WORKLOG_|ATTACHMENT_|DEPENDENCY_|COLUMN_)/.test(type));
      break;
  }
}

// ===== Interactive 3D Hero Parallax Controller (Pointer + Touch + Reduced Motion Aware + 60fps Lerp Physics) =====
(function initHero3DParallax() {
  try {
    const saved = localStorage.getItem('tc_hero_collapsed') || localStorage.getItem('choy_hero_collapsed');
    const heroEl = document.getElementById('hero-showcase');
    const dockEl = document.getElementById('hero-mini-dock');
    // Default to COLLAPSED (Mini-dock mode) for 85% Kanban board space unless explicitly opened ('0')
    const shouldCollapse = saved !== '0';
    if (shouldCollapse) {
      if (heroEl) heroEl.classList.add('is-collapsed', 'collapsed');
      if (dockEl) {
        dockEl.classList.add('visible');
        dockEl.style.display = 'flex';
      }
    } else {
      if (heroEl) heroEl.classList.remove('is-collapsed', 'collapsed');
      if (dockEl) {
        dockEl.classList.remove('visible');
        dockEl.style.display = 'none';
      }
    }
  } catch (e) {}

  const reduced = matchMedia('(prefers-reduced-motion: reduce)');
  const motionOff = () => reduced.matches || document.documentElement.classList.contains('no-animations')
    || document.documentElement.dataset.eclipseMotion === 'off';

  function bindStageParallax(viewportId, sceneId) {
    const vp = document.getElementById(viewportId);
    const sc = document.getElementById(sceneId);
    if (!vp || !sc) return;

    let targetRx = 6;
    let targetRy = -8;
    let targetSx = 0;
    let targetSy = 0;
    let targetGlintX = 50;
    let targetGlintY = 50;

    let currentRx = 6;
    let currentRy = -8;
    let currentSx = 0;
    let currentSy = 0;
    let currentGlintX = 50;
    let currentGlintY = 50;

    let rafId = null;
    function stopIfReduced() {
      if (!motionOff()) return false;
      cancelAnimationFrame(rafId);
      rafId = null;
      for (const key of ['rx','ry','sx','sy','glint-x','glint-y']) sc.style.removeProperty('--' + key);
      return true;
    }
    reduced.addEventListener('change', stopIfReduced);
    new MutationObserver(stopIfReduced).observe(document.documentElement, {
      attributes:true, attributeFilter:['class','data-eclipse-motion']
    });

    function lerp(start, end, factor) {
      return start + (end - start) * factor;
    }

    function animate() {
      if (stopIfReduced()) return;
      currentRx = lerp(currentRx, targetRx, 0.12);
      currentRy = lerp(currentRy, targetRy, 0.12);
      currentSx = lerp(currentSx, targetSx, 0.12);
      currentSy = lerp(currentSy, targetSy, 0.12);
      currentGlintX = lerp(currentGlintX, targetGlintX, 0.12);
      currentGlintY = lerp(currentGlintY, targetGlintY, 0.12);

      sc.style.setProperty('--rx', currentRx.toFixed(2) + 'deg');
      sc.style.setProperty('--ry', currentRy.toFixed(2) + 'deg');
      sc.style.setProperty('--sx', currentSx.toFixed(1) + 'px');
      sc.style.setProperty('--sy', currentSy.toFixed(1) + 'px');
      sc.style.setProperty('--glint-x', currentGlintX.toFixed(1) + '%');
      sc.style.setProperty('--glint-y', currentGlintY.toFixed(1) + '%');

      const diff = Math.abs(targetRx - currentRx) + Math.abs(targetRy - currentRy);
      if (diff > 0.01 || Math.abs(targetSx - currentSx) + Math.abs(targetSy - currentSy) > 0.01) {
        rafId = requestAnimationFrame(animate);
      } else {
        rafId = null;
      }
    }

    function scheduleFrame() {
      if (!motionOff() && !rafId) {
        rafId = requestAnimationFrame(animate);
      }
    }

    function updateTargetFromClient(clientX, clientY) {
      if (motionOff()) return;
      const rect = vp.getBoundingClientRect();
      if (!rect.width || !rect.height) return;
      const nx = ((clientX - rect.left) / rect.width) - 0.5;
      const ny = ((clientY - rect.top) / rect.height) - 0.5;

      targetRy = Math.max(-18, Math.min(18, nx * 28));
      targetRx = Math.max(-14, Math.min(14, -ny * 22 + 5));
      targetSx = -nx * 14;
      targetSy = -ny * 10;
      targetGlintX = Math.max(10, Math.min(90, 50 + nx * 60));
      targetGlintY = Math.max(10, Math.min(90, 50 + ny * 60));

      scheduleFrame();
    }

    function resetTarget() {
      targetRx = 6;
      targetRy = -8;
      targetSx = 0;
      targetSy = 0;
      targetGlintX = 50;
      targetGlintY = 50;
      scheduleFrame();
    }

    vp.addEventListener('pointermove', (e) => {
      updateTargetFromClient(e.clientX, e.clientY);
    }, { passive: true });
    vp.addEventListener('pointerleave', resetTarget, { passive: true });
    vp.addEventListener('touchmove', (e) => {
      if (e.touches && e.touches[0]) {
        updateTargetFromClient(e.touches[0].clientX, e.touches[0].clientY);
      }
    }, { passive: true });
    for (const event of ['touchend','touchcancel','pointercancel']) {
      vp.addEventListener(event, resetTarget, { passive: true });
    }
  }

  bindStageParallax('hero-3d-viewport', 'hero-3d-scene');

})();

// ===== SuperAdmin Platform Dashboard & Operations =====
let currentAdminSubtab = 'users';

function formatUptime(seconds) {
  if (!seconds || seconds <= 0) return '0 daq';
  const d = Math.floor(seconds / 86400);
  const h = Math.floor((seconds % 86400) / 3600);
  const m = Math.floor((seconds % 3600) / 60);
  const parts = [];
  if (d > 0) parts.push(d + ' kun');
  if (h > 0) parts.push(h + ' soat');
  if (m > 0 || parts.length === 0) parts.push(m + ' daq');
  return parts.join(' ');
}

window.loadAdminDashboard = async function () {
  const kpiWrap = document.getElementById('admin-kpi-container');
  if (!kpiWrap) return;

  try {
    const res = await api('/api/admin/dashboard');
    const d = res?.data || {};
    const uptimeStr = formatUptime(d.uptimeSeconds);

    kpiWrap.innerHTML = `
      <div class="admin-kpi-card">
        <div class="kpi-label">Foydalanuvchilar</div>
        <div class="kpi-val">${d.totalUsers || 0}</div>
        <div class="kpi-sub">🤖 Telegram: ${d.telegramLinkedUsers || 0} ta</div>
      </div>
      <div class="admin-kpi-card">
        <div class="kpi-label">Ish maydonlari</div>
        <div class="kpi-val">${d.totalWorkspaces || 0}</div>
        <div class="kpi-sub">📎 Fayllar: ${d.totalAttachments || 0} ta</div>
      </div>
      <div class="admin-kpi-card">
        <div class="kpi-label">Jami vazifalar</div>
        <div class="kpi-val">${d.totalTasks || 0}</div>
        <div class="kpi-sub">✅ ${d.completedTasks || 0} / ⏳ ${d.openTasks || 0}</div>
      </div>
      <div class="admin-kpi-card">
        <div class="kpi-label">Tizim & Xotira</div>
        <div class="kpi-val">${d.jvmUsedMemoryMb || 0} / ${d.jvmMaxMemoryMb || 0} MB</div>
        <div class="kpi-sub">⏱ Uptime: ${uptimeStr} • ${d.botStatus || 'BOT'}</div>
      </div>
    `;
  } catch (e) {
    kpiWrap.innerHTML = `<div class="hint">Ko'rsatkichlarni yuklashda xatolik: ${escapeHtmlText(e.message)}</div>`;
  }

  switchAdminSubtab(currentAdminSubtab);
};

window.switchAdminSubtab = function (subtab) {
  currentAdminSubtab = subtab;
  document.querySelectorAll('.admin-subtab-btn').forEach(btn => {
    btn.classList.toggle('active', btn.dataset.subtab === subtab);
  });
  document.querySelectorAll('.admin-subpanel').forEach(panel => {
    panel.style.display = panel.id === ('admin-panel-' + subtab) ? 'block' : 'none';
  });

  if (subtab === 'users') loadAdminUsers();
  if (subtab === 'workspaces') loadAdminWorkspaces();
  if (subtab === 'audit') loadAdminAuditLogs();
  if (subtab === 'jobs') loadAdminJobs();
};

window.searchAdminUsers = function () {
  const query = document.getElementById('admin-user-search')?.value || '';
  loadAdminUsers(query);
};

window.loadAdminUsers = async function (search = '') {
  const listEl = document.getElementById('admin-users-list');
  if (!listEl) return;
  listEl.innerHTML = '<div class="skeleton card" style="height:80px;margin-bottom:8px;"></div>';

  try {
    const res = await api('/api/admin/users?size=50&search=' + encodeURIComponent(search));
    const users = res?.data?.content || [];
    if (!users.length) {
      listEl.innerHTML = '<div class="hint" style="text-align:center;padding:20px;">Foydalanuvchilar topilmadi</div>';
      return;
    }

    listEl.innerHTML = '';
    users.forEach(u => {
      const item = document.createElement('div');
      item.className = 'admin-row-item';
      item.innerHTML = `
        <div class="admin-row-info">
          <div class="admin-row-title">
            <span>${escapeHtml(u.fullName || u.name)}</span>
            <span class="admin-badge ${u.role === 'ADMIN' ? 'admin' : ''}">${u.role}</span>
            ${u.telegramLinked ? '<span class="admin-badge tg">🤖 TG</span>' : ''}
          </div>
          <div class="admin-row-meta">
            @${escapeHtml(u.name)} • ${escapeHtml(u.email)} • 🏢 ${u.workspaceCount} ta workspace
          </div>
        </div>
        <div style="display:flex;gap:6px;">
          <button type="button" class="btn-action btn-soft sm role-btn" title="Rolni almashtirish">
            ${u.role === 'ADMIN' ? 'Oddiy a\'zo qilish' : 'Admin qilish'}
          </button>
          <button type="button" class="icon-btn sm del-user-btn" style="color:var(--danger);" title="O'chirish">🗑</button>
        </div>
      `;

      item.querySelector('.role-btn').onclick = () => {
        const nextRole = u.role === 'ADMIN' ? 'USER' : 'ADMIN';
        toggleAdminUserRole(u.id, nextRole);
      };

      item.querySelector('.del-user-btn').onclick = () => {
        deleteAdminUser(u.id, u.fullName || u.name);
      };

      listEl.appendChild(item);
    });
  } catch (e) {
    listEl.innerHTML = `<div class="hint">Foydalanuvchilarni yuklashda xatolik: ${escapeHtmlText(e.message)}</div>`;
  }
};

window.toggleAdminUserRole = async function (userId, newRole) {
  try {
    await api('/api/admin/users/' + userId + '/role', {
      method: 'PUT',
      body: JSON.stringify({ role: newRole })
    });
    showToast("Foydalanuvchi roli yangilandi");
    haptic('notification', 'success');
    loadAdminUsers(document.getElementById('admin-user-search')?.value || '');
    loadAdminDashboard();
  } catch (e) {
    showToast("Rolni yangilashda xatolik: " + e.message);
  }
};

window.deleteAdminUser = function (userId, userName) {
  tgConfirm(`${userName} foydalanuvchisini tizimdan o'chirishni tasdiqlaysizmi?`, async (ok) => {
    if (!ok) return;
    try {
      await api('/api/admin/users/' + userId, { method: 'DELETE' });
      showToast("Foydalanuvchi o'chirildi");
      haptic('notification', 'success');
      loadAdminUsers(document.getElementById('admin-user-search')?.value || '');
      loadAdminDashboard();
    } catch (e) {
      showToast("O'chirishda xatolik: " + e.message);
    }
  });
};

window.searchAdminWorkspaces = function () {
  const query = document.getElementById('admin-ws-search')?.value || '';
  loadAdminWorkspaces(query);
};

window.loadAdminWorkspaces = async function (search = '') {
  const listEl = document.getElementById('admin-workspaces-list');
  if (!listEl) return;
  listEl.innerHTML = '<div class="skeleton card" style="height:80px;margin-bottom:8px;"></div>';

  try {
    const res = await api('/api/admin/workspaces?size=50&search=' + encodeURIComponent(search));
    const wss = res?.data?.content || [];
    if (!wss.length) {
      listEl.innerHTML = '<div class="hint" style="text-align:center;padding:20px;">Ish maydonlari topilmadi</div>';
      return;
    }

    listEl.innerHTML = '';
    wss.forEach(w => {
      const item = document.createElement('div');
      item.className = 'admin-row-item';
      item.innerHTML = `
        <div class="admin-row-info">
          <div class="admin-row-title">${escapeHtml(w.name || 'Loyiha')}</div>
          <div class="admin-row-meta">
            Egasi: <strong>${escapeHtml(w.ownerName || 'Noma\'lum')}</strong> • 👥 ${w.memberCount} a'zo • 📋 ${w.taskCount} vazifa
          </div>
        </div>
        <div>
          <button type="button" class="icon-btn sm del-ws-btn" style="color:var(--danger);" title="O'chirish">🗑</button>
        </div>
      `;

      item.querySelector('.del-ws-btn').onclick = () => {
        deleteAdminWorkspace(w.id, w.name);
      };

      listEl.appendChild(item);
    });
  } catch (e) {
    listEl.innerHTML = `<div class="hint">Ish maydonlarini yuklashda xatolik: ${escapeHtmlText(e.message)}</div>`;
  }
};

window.deleteAdminWorkspace = function (wsId, wsTitle) {
  tgConfirm(`${wsTitle} ish maydonini tizimdan o'chirishni tasdiqlaysizmi?`, async (ok) => {
    if (!ok) return;
    try {
      await api('/api/admin/workspaces/' + wsId, { method: 'DELETE' });
      showToast("Ish maydoni o'chirildi");
      haptic('notification', 'success');
      loadAdminWorkspaces(document.getElementById('admin-ws-search')?.value || '');
      loadAdminDashboard();
    } catch (e) {
      showToast("O'chirishda xatolik: " + e.message);
    }
  });
};

function formatAuditTime(isoStr) {
  if (!isoStr) return '';
  try {
    const d = new Date(isoStr);
    return d.toLocaleString([], { month: 'short', day: 'numeric', hour: '2-digit', minute: '2-digit' });
  } catch (e) {
    return isoStr;
  }
}

window.loadAdminAuditLogs = async function () {
  const listEl = document.getElementById('admin-audit-list');
  if (!listEl) return;
  listEl.innerHTML = '<div class="skeleton card" style="height:80px;margin-bottom:8px;"></div>';

  try {
    const res = await api('/api/admin/audit?size=50&sort=createdAt,desc');
    const logs = res?.data?.content || [];
    if (!logs.length) {
      listEl.innerHTML = '<div class="hint" style="text-align:center;padding:20px;">Hozircha audit yozuvlari mavjud emas</div>';
      return;
    }

    listEl.innerHTML = '';
    logs.forEach(item => {
      const row = document.createElement('div');
      row.className = 'admin-row-item';

      const timeStr = formatAuditTime(item.createdAt);
      const actionBadge = item.actionType || 'HARAKAT';
      const actor = item.userFullName || item.userName || 'Tizim';
      let diffHtml = '';
      if (item.oldValue || item.newValue) {
        diffHtml = `<span style="color:var(--text-muted);font-size:12px;"> (${escapeHtml(item.oldValue || '—')} ➔ <strong>${escapeHtml(item.newValue || '—')}</strong>)</span>`;
      }

      row.innerHTML = `
        <div class="admin-row-info">
          <div class="admin-row-title">
            <span class="admin-badge admin" style="font-size:11px;">${escapeHtml(actionBadge)}</span>
            <span>${escapeHtml(actor)}</span>
            ${item.userName ? `<span class="hint" style="font-size:12px;">(@${escapeHtml(item.userName)})</span>` : ''}
          </div>
          <div class="admin-row-meta">
            ${item.fieldName ? `Maydon: <code>${escapeHtml(item.fieldName)}</code> ` : ''}
            ${diffHtml}
            ${item.taskId ? ` • Vazifa ID: <code>${escapeHtml(item.taskId.substring(0, 8))}...</code>` : ''}
            • ⏱ ${timeStr}
          </div>
        </div>
      `;
      listEl.appendChild(row);
    });
  } catch (e) {
    listEl.innerHTML = `<div class="hint">Audit jurnali yuklanmadi: ${escapeHtmlText(e.message)}</div>`;
  }
};

window.sendAdminAppBroadcast = function () {
  const titleInput = document.getElementById('admin-app-broadcast-title');
  const messageInput = document.getElementById('admin-app-broadcast-text');
  const button = document.getElementById('admin-app-broadcast-send');
  const status = document.getElementById('admin-app-broadcast-status');
  if (button.disabled) return;

  const title = titleInput.value.trim();
  const message = messageInput.value.trim();
  if (!title || !message) {
    status.textContent = 'Sarlavha va xabar matnini kiriting.';
    (!title ? titleInput : messageInput).focus();
    return;
  }

  button.disabled = true;
  tgConfirm('Xabarnomani barcha faol foydalanuvchilarga yuborasizmi?', async (approved) => {
    try {
      if (!approved) return;
      status.textContent = 'Xabarnoma yuborilmoqda…';
      const response = await api('/api/admin/notifications/broadcast', {
        method: 'POST',
        body: JSON.stringify({ title, message })
      });
      const count = response.data.recipients;
      status.textContent = count ? count + ' ta akkauntga xabarnoma saqlandi.' : 'Faol akkaunt topilmadi.';
      if (count) {
        titleInput.value = '';
        messageInput.value = '';
        refreshNotificationsBadge();
      }
    } catch (error) {
      status.textContent = error.message;
    } finally {
      button.disabled = false;
    }
  });
};

window.sendAdminBroadcast = async function () {
  const textEl = document.getElementById('admin-broadcast-text');
  const silentEl = document.getElementById('admin-broadcast-silent');
  const statusEl = document.getElementById('admin-broadcast-status');
  const text = (textEl?.value || '').trim();

  if (!text) {
    return tgAlert("Iltimos, e'lon matnini kiriting!");
  }

  statusEl.style.display = 'block';
  statusEl.innerHTML = '<div class="hint">Xabarnoma yuborilmoqda...</div>';

  try {
    const res = await api('/api/admin/telegram/broadcast', {
      method: 'POST',
      body: JSON.stringify({
        message: text,
        silent: silentEl?.checked || false
      })
    });
    const d = res?.data || {};
    statusEl.innerHTML = `
      <div style="padding:10px 14px;background:rgba(34,197,94,0.12);border:1px solid #22c55e;border-radius:8px;font-size:13px;color:#16a34a;">
        ✅ <strong>Xabarnoma yuborildi!</strong><br>
        Jami qabul qiluvchilar: ${d.totalRecipients || 0} ta • Muvaffaqiyatli: ${d.successfulDeliveries || 0} ta • Yetkazilmadi: ${d.failedDeliveries || 0} ta (Vaqt: ${d.durationMs || 0} ms)
      </div>
    `;
    haptic('notification', 'success');
    textEl.value = '';
  } catch (e) {
    statusEl.innerHTML = `<div style="color:var(--danger);font-size:13px;">❌ Yuborishda xatolik: ${escapeHtmlText(e.message)}</div>`;
  }
};

window.loadAdminJobs = async function () {
  const listEl = document.getElementById('admin-jobs-list');
  if (!listEl) return;
  listEl.innerHTML = '<div class="skeleton card" style="height:80px;"></div>';

  try {
    const res = await api('/api/admin/jobs');
    const jobs = res?.data || [];
    listEl.innerHTML = '';
    jobs.forEach(j => {
      const item = document.createElement('div');
      item.className = 'admin-row-item';
      item.innerHTML = `
        <div class="admin-row-info">
          <div class="admin-row-title">${escapeHtml(j.name)}</div>
          <div class="admin-row-meta">${escapeHtml(j.description)}</div>
        </div>
        <div>
          <button type="button" class="btn-action btn-soft sm trigger-job-btn">▶️ Ishga tushirish</button>
        </div>
      `;
      item.querySelector('.trigger-job-btn').onclick = () => triggerAdminJob(j.jobKey);
      listEl.appendChild(item);
    });
  } catch (e) {
    listEl.innerHTML = `<div class="hint">Xizmatlarni yuklashda xatolik: ${escapeHtmlText(e.message)}</div>`;
  }
};

window.triggerAdminJob = async function (jobKey) {
  try {
    await api('/api/admin/jobs/' + jobKey + '/trigger', { method: 'POST' });
    showToast("Fon xizmati ishga tushirildi");
    haptic('notification', 'success');
  } catch (e) {
    showToast("Xatolik: " + e.message);
  }
};

window.evictAdminCache = async function () {
  try {
    await api('/api/admin/cache/evict', { method: 'POST' });
    showToast("Barcha keshlar tozalandi 🧹");
    haptic('notification', 'success');
    loadAdminDashboard();
  } catch (e) {
    showToast("Keshni tozalashda xatolik: " + e.message);
  }
};

init().catch(window.cupLoader.fail);
