'use strict';

const base = '/api/admin';
const control = base + '/control';
const view = document.querySelector('#view');
const login = document.querySelector('#login');
const panel = document.querySelector('#panel');
const logout = document.querySelector('#logout');
const message = document.querySelector('#message');
let token;
let selection = 0;

function node(tag, value) {
  const item = document.createElement(tag);
  if (value != null) item.textContent = value;
  return item;
}

function notice(text, error = false) {
  message.textContent = text;
  message.hidden = !text;
  message.classList.toggle('error', error);
}

function exit() {
  token = undefined;
  selection++;
  panel.hidden = true;
  logout.hidden = true;
  server.hidden = true;
  login.hidden = false;
  login.reset();
  view.replaceChildren();
}

async function api(path, method = 'GET', body) {
  const session = token;
  const headers = { Accept: 'application/json' };
  if (token) headers.Authorization = 'Bearer ' + token;
  if (body) headers['Content-Type'] = 'application/json';
  const response = await fetch(path, { method, headers, cache: 'no-store',
    body: body ? JSON.stringify(body) : undefined });
  const json = await response.json().catch(() => ({}));
  if (session !== token) throw new Error('Sessiya o‘zgardi.');
  if (!response.ok) {
    if (response.status === 401 && token) { exit(); notice("Sessiya tugadi. Qayta kiring.", true); }
    throw new Error(response.status === 403 ? 'Bu amal uchun administrator vakolati kerak.'
      : json.message || 'So‘rov bajarilmadi (' + response.status + ').');
  }
  return json.data;
}

function button(label, action, dangerous = false) {
  const element = node('button', label);
  element.type = 'button';
  if (dangerous) element.classList.add('danger');
  element.addEventListener('click', async () => {
    element.disabled = true;
    try { await action(); }
    catch (error) { notice(error.message, true); }
    finally { element.disabled = false; }
  });
  return element;
}

function idCell(id) {
  if (!id) return '—';
  const cell = node('div');
  cell.className = 'id-cell';
  const copy = button('Nusxalash', async () => {
    if (!navigator.clipboard?.writeText) {
      notice('ID’ni belgilab nusxalang.', true);
      return;
    }
    await navigator.clipboard.writeText(id);
    notice('ID nusxalandi.');
  });
  copy.setAttribute('aria-label', 'ID’ni nusxalash: ' + id);
  cell.append(node('code', id), copy);
  return cell;
}


const server = document.querySelector('#health');
const titles = { dashboard: 'Umumiy ko‘rsatkichlar', users: 'Foydalanuvchilar',
  workspaces: 'Ish maydonlari', flags: 'Platforma sozlamalari', audit: 'Audit jurnali' };
const labels = { REGISTRATION: 'Ro‘yxatdan o‘tish', TELEGRAM: 'Telegram', EMAIL: 'Email yuborish',
  WORKSPACE_CREATION: 'Ish maydoni yaratish', MAINTENANCE: 'Texnik xizmat rejimi' };
const events = { FLAG_ENABLED: 'Funksiya yoqildi', FLAG_DISABLED: 'Funksiya o‘chirildi',
  USER_BLOCKED: 'Hisob bloklandi', USER_ACTIVATED: 'Hisob faollashtirildi', WORKSPACE_DELETED: 'Ish maydoni o‘chirildi',
  USER_ROLE_UPDATED: 'Rol o‘zgartirildi', USER_DELETED: 'Hisob o‘chirildi',
  TELEGRAM_BROADCAST_REQUESTED: 'Telegram xabari so‘raldi', JOB_TRIGGERED: 'Fon xizmati ishga tushirildi',
  CACHES_EVICTED: 'Kesh tozalandi' };

function box(style, ...children) {
  const element = node('div');
  element.className = style;
  element.append(...children);
  return element;
}

function stamp(value) {
  if (!value) return 'Qayd etilmagan';
  const date = new Date(value);
  return isNaN(date.getTime()) ? '—' : date.toLocaleString('uz-UZ', {
    timeZone: 'Asia/Tashkent', dateStyle: 'short', timeStyle: 'short'
  });
}

function showHealth(health) {
  server.hidden = false;
  server.className = health.status === 'UP' ? 'ok' : 'error';
  server.textContent = { UP: 'Server ishlayapti', DOWN: 'Server ishlamayapti',
    OUT_OF_SERVICE: 'Xizmatda emas' }[health.status] || 'Server holati noma’lum';
}

async function open(name, page = 0, search = '', filter = 0) {
  const request = ++selection;
  notice('');
  document.querySelectorAll('[data-view]').forEach(tab => {
    if (tab.dataset.view === name) tab.setAttribute('aria-current', 'page');
    else tab.removeAttribute('aria-current');
  });
  view.replaceChildren(node('p', 'Yuklanmoqda…'));
  try {
    const content = name === 'dashboard' ? await dashboard() : name === 'flags' ? await settings()
      : name === 'audit' ? await audit(page) : await directory(name, page, search, filter);
    if (request !== selection) return;
    view.replaceChildren(...content);
    window.scrollTo(0, 0);
  } catch (error) {
    if (request === selection) {
      view.replaceChildren(button('Qayta urinish', () => open(name, page, search, filter)));
      notice(error.message, true);
    }
  }
}

function timeline(rows) {
  const list = box('timeline');
  for (const row of rows) {
    const item = box(/BLOCKED|DELETED|DISABLED/.test(row.action) ? 'negative' : '',
      node('time', stamp(row.createdAt)), node('strong', events[row.action] || row.action),
      node('small', (labels[row.target] || row.target || '—') + ' · Admin ID ' + row.actorId));
    list.append(item);
  }
  return list;
}

function pager(page, total, go) {
  const pages = box('pages');
  if (total < 2) return pages;
  if (page) pages.append(button('Oldingi', () => go(page - 1)));
  pages.append(node('span', (page + 1) + ' / ' + total));
  if (page + 1 < total) pages.append(button('Keyingi', () => go(page + 1)));
  return pages;
}

function historyPage(page, size = 25) {
  return api(control + '/audit?page=' + page + '&size=' + size);
}

async function audit(page) {
  const data = await historyPage(page);
  return [node('h1', titles.audit), data.content.length ? timeline(data.content) : node('p', 'Hozircha yozuv yo‘q.'),
    pager(page, data.totalPages, next => open('audit', next))];
}

async function dashboard() {
  const [stats, health] = await Promise.all([api(base + '/dashboard'), api(control + '/health')]);
  showHealth(health);
  const metrics = box('metrics');
  for (const [label, value] of [[titles.users, stats.totalUsers], [titles.workspaces, stats.totalWorkspaces],
    ['Vazifalar', stats.totalTasks], ['Bajarilgan', stats.completedTasks]]) {
    metrics.append(box('', node('span', label), node('strong', value)));
  }
  const progress = node('progress');
  progress.max = stats.totalTasks || 1;
  progress.value = stats.completedTasks;
  progress.setAttribute('aria-label', 'Bajarilgan vazifalar');
  const percent = Math.round(progress.value / progress.max * 100);
  const recent = box('recent');
  try {
    const data = await historyPage(0, 5);
    recent.append(data.content.length ? timeline(data.content) : node('p', 'Hozircha yozuv yo‘q.'));
  } catch (error) { recent.append(node('p', error.message)); }
  const docs = node('a', 'Admin Swagger ↗');
  docs.href = '/swagger-ui/index.html?urls.primaryName=admin';
  return [node('h1', titles.dashboard), metrics, box('line', 'Bajarilgan vazifalar', percent + '%'), progress,
    box('line', node('h2', 'So‘nggi amallar'), button('Barchasini ko‘rish', () => open('audit'))), recent, docs];
}

async function settings() {
  const flags = await api(control + '/flags');
  const list = box('settings');
  for (const [key, label] of Object.entries(labels)) {
    const enabled = flags[key];
    const toggle = button(enabled ? 'Yoqilgan' : 'O‘chirilgan', async () => {
      if (!window.confirm(label + ' holatini o‘zgartirasizmi?')) return;
      const current = selection;
      await api(control + '/flags/' + key, 'PUT', { enabled: !enabled, confirmed: true });
      if (current === selection) await open('flags');
    });
    toggle.setAttribute('role', 'switch');
    toggle.setAttribute('aria-checked', String(enabled));
    toggle.setAttribute('aria-label', label);
    list.append(box('line', label, toggle));
  }
  return [node('h1', titles.flags), list];
}

function badge(row) {
  return box(row.blocked ? 'badge error' : 'badge ok', row.blocked ? 'Bloklangan' : 'Faol');
}

function identity(row, user) {
  const title = row.fullName || row.name || '—';
  const initials = title.trim().split(/\s+/).slice(0, 2).map(word => word[0]).join('').toUpperCase();
  return box('identity', box('avatar', initials), box('caption', node('strong', title),
    node('small', user ? row.email || row.name : row.ownerName || '—')));
}

// The audit endpoint pages across the entire platform, so expose the scope of each lookup.
async function accountHistory(container, id) {
  let page = 0;
  let checked = 0;
  const status = node('small', 'Yuklanmoqda…');
  const more = button('Eski yozuvlarni tekshirish', load);
  more.hidden = true;
  container.append(node('h3', 'So‘nggi amallar'), status, more);
  async function load() {
    try {
      const data = await historyPage(page);
      const matches = data.content.filter(event => event.target === id && event.action.startsWith('USER_'));
      if (matches.length) status.before(timeline(matches));
      checked += data.content.length;
      more.hidden = ++page >= data.totalPages;
      status.textContent = (container.querySelector('strong') ? '' : 'Hisobga oid amal topilmadi. ') + 'Tekshirilgan audit yozuvlari: ' + checked + ' / ' + data.totalElements;
    } catch (error) {
      status.textContent = error.message;
      more.hidden = false;
    }
  }
  await load();
}


function inspector(row, user, close, refresh) {
  const dismiss = button('×', close);
  dismiss.setAttribute('aria-label', 'Yopish');
  const profile = box('profile', dismiss, identity(row, user));
  if (user) profile.append(badge(row));
  const fields = user ? [['Login', row.name], ['Ish maydonlari', row.workspaceCount],
    ['Oxirgi faollik', stamp(row.lastSeenAt)]] : [['Egasi', row.ownerName], ['A’zolar', row.memberCount],
    ['Vazifalar', row.taskCount], ['Yaratilgan', stamp(row.createdAt)]];
  for (const [label, value] of fields) profile.append(box('line', label, node('strong', value ?? '—')));
  profile.append(idCell(row.id));
  if (user) {
    const history = box('history');
    profile.append(history);
    accountHistory(history, row.id);
  }
  const label = user ? row.blocked ? 'Faollashtirish' : 'Bloklash' : 'Ish maydonini o‘chirish';
  const action = button(label, async () => {
    if (!window.confirm(row.name + ' · ' + label + ' amalini tasdiqlaysizmi?')) return;
    const current = selection;
    const id = encodeURIComponent(row.id);
    if (user) await api(control + '/users/' + id + '/blocked', 'PUT', { enabled: !row.blocked, confirmed: true });
    else await api(control + '/workspaces/' + id + '/remove', 'POST', { confirmed: true });
    if (selection === current) await refresh();
  }, !user || !row.blocked);
  profile.append(action);
  return profile;
}

async function directory(name, page, search, filter) {
  const user = name === 'users';
  const form = node('form');
  const field = node('input');
  field.type = 'search';
  field.value = search;
  field.placeholder = user ? 'Ism yoki email' : 'Ish maydoni nomi';
  field.setAttribute('aria-label', field.placeholder);
  form.append(field, node('button', 'Qidirish'));
  form.addEventListener('submit', event => {
    event.preventDefault();
    open(name, 0, field.value.trim(), filter);
  });
  const tools = box('tools', form);
  if (user) {
    const tabs = box('filters');
    ['Barchasi', 'Faol', 'Bloklangan'].forEach((label, i) => {
      const tab = button(label, () => open(name, 0, field.value.trim(), i));
      tab.setAttribute('aria-pressed', String(i === filter));
      tabs.append(tab);
    });
    tools.append(tabs);
  }
  const list = box('records');
  const details = node('aside');
  details.hidden = true;
  const footer = box('footer');
  const layout = box('directory', box('results', tools, list, footer), details);
  const heading = node('h1', titles[name]);
  let active;
  function select(entry, row) {
    active?.removeAttribute('aria-expanded');
    active = entry;
    entry.setAttribute('aria-expanded', 'true');
    function close() {
      details.hidden = true;
      details.replaceChildren();
      entry.setAttribute('aria-expanded', 'false');
      entry.focus();
    }
    details.replaceChildren(inspector(row, user, close, () => open(name, filter ? 0 : page, search, filter)));
    details.hidden = false;
    details.onkeydown = event => { if (event.key === 'Escape') close(); };
    details.querySelector('button').focus({preventScroll: true});
    details.scrollIntoView({block: 'nearest'});
  }
  const columns = user ? ['Foydalanuvchi', 'Holat', 'Ish maydonlari', 'Oxirgi faollik']
    : ['Ish maydoni', 'A’zolar', 'Vazifalar', 'Yaratilgan'];
  list.append(box('columns', ...columns.map(label => node('span', label))));
  let next = page;
  let count = 0;
  async function load() {
    const params = new URLSearchParams({ page: next, size: 20 });
    if (search) params.set('search', search);
    const data = await api(base + '/' + name + '?' + params);
    if (!filter) heading.append(node('small', data.totalElements));
    for (const row of data.content) {
      if (filter && row.blocked !== (filter === 2)) continue;
      const entry = node('button');
      entry.type = 'button';
      entry.setAttribute('aria-expanded', 'false');
      entry.append(identity(row, user), user ? badge(row) : node('span', row.memberCount),
        node('span', user ? row.workspaceCount : row.taskCount), node('time', stamp(user ? row.lastSeenAt : row.createdAt)));
      entry.addEventListener('click', () => select(entry, row));
      list.append(entry);
      count++;
    }
    next++;
    footer.replaceChildren();
    if (filter && next < data.totalPages) {
      footer.append(node('small', 'Topildi: ' + count + ' · Tekshirildi: ' + next + ' / ' + data.totalPages + ' sahifa'),
        button('Yana yuklash', load));
    } else {
      if (!count) footer.append(node('p', 'Natija topilmadi.'));
      if (!filter) footer.append(pager(page, data.totalPages, p => open(name, p, search)));
    }
  }
  await load();
  return [heading, layout];
}

async function enterPanel(accessToken) {
  token = accessToken;
  showHealth(await api(control + '/health'));
  login.reset();
  login.hidden = true;
  panel.hidden = false;
  logout.hidden = false;
  await open('dashboard');
}

const resume = document.querySelector('#resume');
resume.hidden = !browserSession.available();
window.onAdminSession = async access => {
  try { await enterPanel(access); }
  catch (error) { exit(); notice(error.message, true); }
};
resume.addEventListener('click', async () => {
  resume.disabled = true;
  try { await enterPanel(await browserSession.resume()); }
  catch {
    exit();
    notice('Bu sessiya bilan admin panelga kirib bo‘lmadi. Administrator paroli bilan kiring.', true);
  } finally { resume.disabled = false; }
});

login.addEventListener('submit', async event => {
  event.preventDefault();
  const submit = login.querySelector('button');
  if (submit.disabled || authFlow.open()) return;
  submit.disabled = true;
  try {
    const result = await authFlow.request('login', Object.fromEntries(new FormData(login)));
    login.reset();
    if (result.nextAction === 'VERIFY_CHANNEL') {
      location.assign('/app/#login');
      return;
    }
    await authFlow.accept(result);
  } catch (error) {
    exit();
    notice(error.status === 401 ? 'Login yoki parol xato.' : authFlow.requestError(error), true);
  } finally { submit.disabled = false; }
});
logout.addEventListener('click', async () => {
  exit();
  resume.hidden = true;
  try { await browserSession.logout(); notice(''); }
  catch { notice('Server sessiyasi yopilgani tasdiqlanmadi.', true); }
});
document.querySelectorAll('[data-view]').forEach(tab => tab.addEventListener('click', () => open(tab.dataset.view)));
