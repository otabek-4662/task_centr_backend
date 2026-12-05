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
  login.hidden = false;
  login.reset();
  view.replaceChildren();
}

async function api(path, method = 'GET', body) {
  const headers = { Accept: 'application/json' };
  if (token) headers.Authorization = 'Bearer ' + token;
  if (body) headers['Content-Type'] = 'application/json';
  const response = await fetch(path, { method, headers, cache: 'no-store',
    body: body ? JSON.stringify(body) : undefined });
  const json = await response.json().catch(() => ({}));
  if (!response.ok) {
    if (response.status === 401 && token) exit();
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

function table(headers, rows) {
  const wrapper = node('div');
  wrapper.className = 'table';
  const result = node('table');
  const heading = result.createTHead().insertRow();
  headers.forEach(label => heading.append(node('th', label)));
  const body = result.createTBody();
  rows.forEach(values => {
    const row = body.insertRow();
    values.forEach(value => row.insertCell().append(value instanceof Node ? value : node('span', value ?? '—')));
  });
  wrapper.append(result);
  return wrapper;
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

function detailCell(name, fields) {
  const cell = node('div');
  cell.className = 'record-cell';
  const details = node('details');
  const summary = node('summary', 'Tafsilotlar');
  summary.setAttribute('aria-label', name + ' — tafsilotlar');
  const list = node('dl');
  for (const [label, value] of fields) {
    list.append(node('dt', label), node('dd', value ?? '—'));
  }
  details.append(summary, list);
  cell.append(node('span', name), details);
  return cell;
}

function activityTime(value) {
  if (!value) return 'Qayd etilmagan';
  const date = new Date(value);
  return Number.isNaN(date.getTime()) ? 'Qayd etilmagan' : date.toLocaleString('uz-UZ');
}

async function open(name, page = 0, search = '') {
  const request = ++selection;
  notice('');
  document.querySelectorAll('[data-view]').forEach(tab => {
    if (tab.dataset.view === name) tab.setAttribute('aria-current', 'page');
    else tab.removeAttribute('aria-current');
  });
  view.replaceChildren(node('p', 'Yuklanmoqda…'));
  try {
    const content = await section(name, page, search);
    if (request === selection) view.replaceChildren(...content);
  } catch (error) {
    if (request === selection) {
      view.replaceChildren();
      notice(error.message, true);
    }
  }
}

async function section(name, page, search) {
  if (name === 'dashboard') {
    const [stats, health] = await Promise.all([api(base + '/dashboard'), api(control + '/health')]);
    const cards = node('div');
    cards.className = 'cards';
    for (const [label, value] of [['Foydalanuvchilar', stats.totalUsers], ['Ish maydonlari (loyihalar)', stats.totalWorkspaces],
      ['Vazifalar', stats.totalTasks], ['Tugallangan vazifalar', stats.completedTasks],
      ['Server holati', { UP: 'Ishlayapti', DOWN: 'Ishlamayapti', OUT_OF_SERVICE: 'Xizmatda emas' }[health.status] || 'Noma’lum']]) {
      const card = node('div');
      card.className = 'card';
      card.append(node('span', label), node('strong', value));
      cards.append(card);
    }
    return [node('h1', 'Umumiy ko‘rsatkichlar'), cards];
  }

  if (name === 'flags') {
    const labels = { REGISTRATION: 'Ro‘yxatdan o‘tish', TELEGRAM: 'Telegram', EMAIL: 'Email yuborish',
      WORKSPACE_CREATION: 'Ish maydoni yaratish', MAINTENANCE: 'Texnik xizmat rejimi' };
    const flags = await api(control + '/flags');
    return [node('h1', 'Platforma sozlamalari'), table(['Funksiya', 'Holat', 'Amal'],
      Object.entries(labels).map(([key, label]) => [label, flags[key] ? 'Yoqilgan' : 'O‘chirilgan',
        button(flags[key] ? 'O‘chirish' : 'Yoqish', async () => {
          if (!window.confirm(label + ' holatini o‘zgartirasizmi?')) return;
          await api(control + '/flags/' + key, 'PUT', { enabled: !flags[key], confirmed: true });
          await open(name);
        })]))];
  }

  const paths = { users: base + '/users', workspaces: base + '/workspaces', audit: control + '/audit' };
  const titles = { users: 'Foydalanuvchilar', workspaces: 'Ish maydonlari', audit: 'Audit jurnali' };
  const params = new URLSearchParams({ page, size: 20 });
  if (search) params.set('search', search);
  const data = await api(paths[name] + '?' + params);
  const items = [node('h1', titles[name])];
  if (name !== 'audit') {
    const form = node('form');
    form.className = 'search';
    const field = node('input');
    field.type = 'search';
    field.value = search;
    field.placeholder = 'Qidirish';
    field.setAttribute('aria-label', 'Nomi bo‘yicha qidirish');
    form.append(field, node('button', 'Qidirish'));
    form.addEventListener('submit', event => { event.preventDefault(); open(name, 0, field.value.trim()); });
    items.push(form);
  }
  const heads = {
    users: ['ID', 'Login', 'Email', 'Holat', 'Amal'],
    workspaces: ['ID', 'Ish maydoni', 'Egasi', 'Vazifalar', 'Amal'],
    audit: ['Vaqt', 'Amal', 'Administrator ID', 'Obyekt']
  };
  const rows = data.content.map(row => {
    if (name === 'users') return [idCell(row.id), detailCell(row.name, [
      ['Oxirgi faollik', activityTime(row.lastSeenAt)], ['Ish maydonlari', row.workspaceCount]
    ]), row.email, row.blocked ? 'Bloklangan' : 'Faol',
      button(row.blocked ? 'Faollashtirish' : 'Bloklash', async () => {
        if (!window.confirm(row.name + ' hisobining holatini o‘zgartirasizmi?')) return;
        await api(control + '/users/' + encodeURIComponent(row.id) + '/blocked', 'PUT',
          { enabled: !row.blocked, confirmed: true });
        await open(name, page, search);
      }, !row.blocked)];
    if (name === 'workspaces') return [idCell(row.id), detailCell(row.name, [
      ['Egasi', row.ownerName], ['A’zolar', row.memberCount], ['Vazifalar', row.taskCount]
    ]), row.ownerName, row.taskCount,
      button('O‘chirish', async () => {
        if (!window.confirm(row.name + ' ish maydonini o‘chirasizmi?')) return;
        await api(control + '/workspaces/' + encodeURIComponent(row.id) + '/remove', 'POST', { confirmed: true });
        await open(name, page, search);
      }, true)];
    const actions = { FLAG_ENABLED: 'Funksiya yoqildi', FLAG_DISABLED: 'Funksiya o‘chirildi',
      USER_BLOCKED: 'Hisob bloklandi', USER_ACTIVATED: 'Hisob faollashtirildi', WORKSPACE_DELETED: 'Ish maydoni o‘chirildi',
      USER_ROLE_UPDATED: 'Rol o‘zgartirildi', USER_DELETED: 'Hisob o‘chirildi',
      TELEGRAM_BROADCAST_REQUESTED: 'Telegram xabari so‘raldi', JOB_TRIGGERED: 'Fon xizmati ishga tushirildi',
      CACHES_EVICTED: 'Kesh tozalandi' };
    return [new Date(row.createdAt).toLocaleString('uz-UZ'), actions[row.action] || row.action, row.actorId, row.target];
  });
  if (rows.length) items.push(table(heads[name], rows));
  else items.push(node('p', 'Natija topilmadi.'));
  const actions = node('div');
  actions.className = 'actions';
  if (page > 0) actions.append(button('Oldingi', () => open(name, page - 1, search)));
  if (page + 1 < data.totalPages) actions.append(button('Keyingi', () => open(name, page + 1, search)));
  items.push(actions);
  return items;
}

async function enterPanel(accessToken) {
  token = accessToken;
  await api(control + '/health');
  login.reset();
  login.hidden = true;
  panel.hidden = false;
  logout.hidden = false;
  await open('dashboard');
}

const resume = document.querySelector('#resume');
function siteSession() {
  try { return localStorage.getItem('tc_token'); }
  catch (_) { return null; }
}
resume.hidden = !siteSession();
resume.addEventListener('click', async () => {
  resume.disabled = true;
  try {
    const existing = siteSession();
    if (!existing) throw new Error('Asosiy saytdagi sessiya topilmadi.');
    await enterPanel(existing);
  } catch (error) {
    exit();
    notice('Bu sessiya bilan admin panelga kirib bo‘lmadi. Administrator paroli bilan kiring.', true);
  } finally {
    resume.disabled = false;
  }
});

login.addEventListener('submit', async event => {
  event.preventDefault();
  const submit = login.querySelector('button');
  submit.disabled = true;
  const credentials = Object.fromEntries(new FormData(login));
  try {
    const result = await api('/api/auth/login', 'POST', credentials);
    await enterPanel(result.token);
  } catch (error) {
    exit();
    notice(error.message, true);
  } finally {
    submit.disabled = false;
  }
});
logout.addEventListener('click', () => { exit(); notice(''); });
document.querySelectorAll('[data-view]').forEach(tab => tab.addEventListener('click', () => open(tab.dataset.view)));
