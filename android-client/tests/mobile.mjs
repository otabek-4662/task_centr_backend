import { premiumEvolution } from './premium-evolution.mjs';
// Run after node scripts/build.mjs --qa. CHROME may point to a local Chromium binary.
// Set SHOTS to a directory outside the checkout to retain screenshots.
import assert from 'node:assert/strict';
import { once } from 'node:events';
import { createServer } from 'node:http';
import { mkdir, readFile, realpath } from 'node:fs/promises';
import { extname, join, sep } from 'node:path';
import { chromium } from 'playwright';
import { mockBackend } from './fixtures/mobile-api.mjs';

const root = await realpath(new URL('../www-qa/', import.meta.url));
const contentTypes = {
  '.html': 'text/html; charset=utf-8', '.css': 'text/css', '.js': 'text/javascript',
  '.json': 'application/json', '.svg': 'image/svg+xml', '.png': 'image/png',
  '.webp': 'image/webp', '.woff2': 'font/woff2', '.jpg': 'image/jpeg'
};
const server = createServer(async (request, response) => {
  try {
    const { pathname } = new URL(request.url, 'http://127.0.0.1');
    const file = await realpath(join(root, decodeURIComponent(pathname), pathname.endsWith('/') ? 'index.html' : ''));
    if (!file.startsWith(root + sep)) throw Error('Outside www-qa');
    const data = await readFile(file);
    response.writeHead(200, { 'Content-Type': contentTypes[extname(file)] || 'application/octet-stream' });
    response.end(data);
  } catch {
    response.writeHead(404).end();
  }
});

const { SHOTS, CHROME } = process.env;
if (SHOTS) await mkdir(SHOTS, { recursive: true });
const browser = await chromium.launch({ executablePath: CHROME || undefined });
server.listen(0, '127.0.0.1');
await once(server, 'listening');
const origin = 'http://127.0.0.1:' + server.address().port;

async function scenario(name, width, height, run, motion = 'reduce') {
  if (process.env.CASES && !new RegExp(process.env.CASES).test(name)) return;
  const context = await browser.newContext({
    viewport: { width, height }, isMobile: true, hasTouch: true, deviceScaleFactor: 2,
    reducedMotion: motion, serviceWorkers: 'block', locale: 'uz-UZ', timezoneId: 'Asia/Tashkent'
  });
  const api = await mockBackend(context, origin);
  const page = await context.newPage();
  page.setDefaultTimeout(12000);
  page.on('pageerror', error => api.failures.push(error.message));
  page.on('console', message => {
    if (message.type() === 'error' && /Content Security Policy/i.test(message.text())) {
      const directive = message.text().match(/directive: "([\w-]+)/)?.[1];
      api.failures.push('Browser blocked a resource under CSP ' + (directive || ''));
    }
  });
  page.on('response', response => {
    if (response.status() >= 400 && response.headers()['x-qa-expected'] !== '1') api.failures.push(response.status() + ' ' + new URL(response.url()).pathname);
  });
  const shot = async label => {
    if (!SHOTS) return;
    await page.waitForFunction(() => {
      const toast = document.getElementById('toast');
      return !toast || Number(getComputedStyle(toast).opacity) < 0.01;
    });
    await page.screenshot({ path: join(SHOTS, label + '.png'), animations: 'disabled', scale: 'css' });
  };
  try {
    await run(page, api, shot);
    assert.deepEqual(api.failures, []);
    console.log('PASS', width + '×' + height, name);
  } catch (error) {
    console.error('FAIL', name, api.failures, api.calls.slice(-8), error);
    await shot('error-' + name).catch(() => {});
    process.exitCode = 1;
  } finally {
    await context.close();
  }
}

async function checkWidth(page) {
  const { width, scroll } = await page.evaluate(() => ({
    width: innerWidth, scroll: document.documentElement.scrollWidth
  }));
  assert.equal(width, page.viewportSize().width);
  assert.ok(scroll <= width + 1, 'Horizontal overflow: ' + scroll + ' > ' + width);
}

async function enter(page, name, password = 'Sinov2026') {
  await page.locator('#login-username').fill(name);
  await page.locator('#login-password').fill(password);
  await page.locator('#btn-auth-submit').tap();
}

async function boardReady(page, workspace = 'w1') {
  await page.locator(`.list[data-col="${workspace}-todo"]`).waitFor();
  await page.locator('#loader').waitFor({ state: 'hidden' });
  await page.locator('#live-indicator.connected').waitFor({ state: 'attached' });
  assert.equal(await page.locator('#ws').inputValue(), workspace);
  await checkWidth(page);
}

async function back(page) {
  await page.evaluate(() => window.Mobile.back());
}

async function registration(page, api, shot) {
  await page.goto(origin);
  await page.locator('.home-primary').waitFor();
  await checkWidth(page);
  await shot('home');
  await page.locator('.home-signin').tap();
  await page.locator('.home-methods[open]').waitFor();
  await back(page);
  await page.locator('.home-methods').waitFor({ state: 'hidden' });
  await page.locator('.home-primary').tap();
  await page.locator('[data-method="password"]').tap();
  await page.getByText('Hisob yarating', { exact: true }).waitFor();
  await enter(page, 'yangi', 'qisqa');
  await page.locator('#password-error').filter({ hasText: '8 ta belgi' }).waitFor();
  assert.equal(api.calls.length, 0);
  await enter(page, 'yangi');
  await boardReady(page);
  assert.ok(api.calls.includes('POST /api/v2/auth/register'));
}

async function verification(page, api, shot, method) {
  await page.goto(origin + '/#login');
  const step = name => page.locator(`dialog[open] [data-step="${name}"]`);
  if (method === 'gmail') {
    await page.getByRole('button', { name: 'Gmail orqali kirish' }).tap();
    await page.locator('#gmail').fill('qa@example.org');
    await step('sendCode').tap();
    await page.locator('#notice').filter({ hasText: 'Gmail manzilini' }).waitFor();
    assert.equal(api.calls.length, 0);
    await page.locator('#gmail').fill('choy.qa@gmail.com');
    await step('sendCode').tap();
  } else {
    await enter(page, 'telefon');
    await step('telegramCode').tap();
    await page.locator('#code-hint').filter({ hasText: '5 daqiqa' }).waitFor();
  }
  const code = page.locator('#code');
  await code.waitFor();
  assert.equal(await code.getAttribute('autocomplete'), 'one-time-code');
  assert.ok(await step('resend').isDisabled());
  await checkWidth(page);
  await shot(method);
  await code.fill('123');
  await step('verify').tap();
  await page.locator('#notice').filter({ hasText: '6 xonali' }).waitFor();
  await code.fill(method === 'gmail' ? '123456' : '654321');
  await step('verify').tap();
  if (method === 'gmail') await step('choose').filter({ hasText: '#000042' }).tap();
  await page.getByText('Hammasi tayyor!', { exact: true }).waitFor();
  await step('close').filter({ hasText: 'Davom etish' }).tap();
  await boardReady(page);
  assert.ok(api.calls.includes('POST /api/auth/refresh'));
}

async function independentTelegram(page, api, shot) {
  await page.goto(origin + '/#login');
  await page.locator('#telegram-web-login').tap();
  const prompt=page.locator('#telegram-attempt[open]');
  const check=prompt.getByRole('button',{name:'Tasdiqni tekshirish'});
  const cancel=prompt.getByRole('button',{name:'Bekor qilish'});
  await check.waitFor();
  assert.ok((await check.boundingBox()).height>=48);
  assert.ok((await cancel.boundingBox()).height>=48);
  await checkWidth(page);
  await shot('telegram-rc3-' + page.viewportSize().width);
  await page.evaluate(()=>{
    Object.defineProperty(document,'hidden',{configurable:true,value:true});
    document.dispatchEvent(new Event('visibilitychange'));
  });
  api.confirmAndroid();
  await page.evaluate(()=>{
    Object.defineProperty(document,'hidden',{configurable:true,value:false});
    document.dispatchEvent(new Event('visibilitychange'));
  });
  await prompt.waitFor({state:'hidden'});
  const step=name=>page.locator(`dialog[open] [data-step="${name}"]`);
  await step('choose').filter({hasText:'#000042'}).tap();
  await step('telegramCode').tap();
  await page.locator('#code').fill('654321');
  await step('verify').tap();
  await page.getByText('Hammasi tayyor!', {exact:true}).waitFor();
  await step('close').filter({hasText:'Davom etish'}).tap();
  await boardReady(page);
  const flow=api.calls.filter(path=>path.includes('/telegram/android/') || path.endsWith('/telegram/select-login'));
  assert.deepEqual(flow,[
    'POST /api/v2/auth/telegram/android/attempts','POST /api/v2/auth/telegram/android/redeem',
    'POST /api/v2/auth/telegram/select-login'
  ]);
}

async function columns(page, api) {
  await page.goto(origin + '/#login');
  await enter(page, 'sinov');
  await boardReady(page);
  await page.locator('.add-column-card').tap();
  await page.locator('#modal-col-title').fill('Tekshirish');
  await page.locator('#modal-col-save').tap();
  await page.locator('.col-header-left').filter({ hasText: 'Tekshirish' }).tap();
  await page.locator('#modal-col-edit-title').fill('Tahlil');
  await page.locator('#modal-col-edit-wip').fill('3');
  await page.locator('#modal-col-edit-save').tap();
  const column = page.locator('#board-container .col').filter({ hasText: 'Tahlil' });
  await column.getByText('0/3', { exact: true }).waitFor();
  await page.reload();
  await boardReady(page);
  await column.getByText('0/3', { exact: true }).waitFor();
  await column.locator('.col-header-left').tap();
  assert.equal(await page.locator('#modal-col-edit-wip').inputValue(), '3');
  await back(page);
  await page.locator('#bottom-sheet.active').waitFor({ state: 'detached' });
  page.once('dialog', dialog => dialog.accept());
  await column.getByRole('button', { name: 'Ustun amallari' }).tap();
  await column.getByRole('button', { name: 'Ustunni o‘chirish' }).tap();
  await column.waitFor({ state: 'detached' });
  assert.ok(api.calls.some(key => key.startsWith('DELETE /api/workspaces/w1/columns/')));
}

async function workspaceControls(page) {
  await page.locator('#ws').waitFor();
}

async function selectWorkspace(page, workspace) {
  await workspaceControls(page);
  await page.locator('#ws').selectOption(workspace);
  await boardReady(page, workspace);
}

async function tasks(page, api, shot) {
  await page.goto(origin);
  await page.locator('.home-signin').tap();
  await page.locator('[data-method="password"]').tap();
  await page.locator('#login-username').waitFor();
  await checkWidth(page);
  await shot('login');
  await enter(page, 'sinov');
  await boardReady(page);
  const first = page.getByRole('button', { name: /Haftalik rejani/ });
  await first.waitFor();
  await shot('board');
  await page.locator('#search-input').fill('topilmaydi');
  await first.waitFor({ state: 'hidden' });
  await page.locator('#search-input').clear();
  await first.waitFor();

  await workspaceControls(page);
  await page.locator('#ws').selectOption('new-workspace');
  await page.locator('#ws-modal-title').fill('Mobil loyiha');
  await page.locator('#ws-modal-save').tap();
  await page.locator('#bottom-sheet.active').waitFor({ state: 'detached' });
  await boardReady(page, 'w2');
  assert.equal(await page.locator('#ws option:checked').textContent(), 'Mobil loyiha');
  assert.equal(await page.locator('#board-container .card').count(), 0);

  await page.locator('.board-page-actions [data-action="new-task"]').tap();
  await page.locator('#f-title').fill('Ilovani sinash');
  await page.locator('#f-desc').fill('Kichik ekranda tekshirish');
  await page.locator('#f-priority').selectOption('HIGH');
  await shot('new-task');
  await page.locator('[data-action="save-task"]').tap();
  await page.getByRole('button', { name: /Ilovani sinash/ }).tap();
  await page.locator('#d-desc').filter({ hasText: 'Kichik ekranda' }).waitFor();
  await page.locator('#d-badges .high').waitFor();
  await page.locator('#checklist-input').fill('Qabul qilish');
  await page.locator('#checklist-input').press('Enter');
  await page.locator('#checklists-list input').check();
  await page.getByText('1/1 (100%)', { exact: true }).waitFor();
  await shot('task');
  await page.locator('[data-action="edit-task"]').tap();
  await page.locator('#f-title').fill('Ilova tekshirildi');
  const focusScrolling = await page.evaluate(async () => {
    const input = document.getElementById('f-title');
    const save = document.querySelector('[data-action="save-task"]');
    const scrollIntoView = input.scrollIntoView;
    let calls = 0;
    input.scrollIntoView = () => { calls++; };
    try {
      input.blur();
      input.focus();
      await new Promise(resolve => setTimeout(resolve, 330));
      const normal = calls;
      input.blur();
      input.focus();
      save.dispatchEvent(new PointerEvent('pointerdown', {bubbles:true,pointerType:'touch'}));
      await new Promise(resolve => setTimeout(resolve, 330));
      return {normal,duringTap:calls-normal};
    } finally {
      input.scrollIntoView = scrollIntoView;
    }
  });
  assert.equal(focusScrolling.normal, 1, 'the focused field still scrolls into view');
  assert.equal(focusScrolling.duringTap, 0, 'deferred field scrolling must not move the form during a save tap');
  await page.locator('[data-action="save-task"]').tap();
  const card = page.getByRole('button', { name: /Ilova tekshirildi/ });
  await card.tap();
  await page.locator('#d-col-select').selectOption('w2-done');
  const moved = page.locator('.list[data-col="w2-done"] .card').filter({ hasText: 'Ilova tekshirildi' });
  await moved.waitFor();
  await back(page);
  await page.locator('#bottom-sheet.active').waitFor({ state: 'detached' });
  assert.ok(api.calls.some(key => key.endsWith('/reorder')));
  assert.ok(!api.subscriptions.has('/topic/workspace/w1'));

  await page.reload();
  await boardReady(page, 'w2');
  await moved.tap();
  await page.getByText('1/1 (100%)', { exact: true }).waitFor();
  page.once('dialog', dialog => dialog.accept());
  await page.locator('#task-action-menu summary').tap();
  await page.locator('#task-detail-view [data-action="delete-task"]').tap();
  await card.waitFor({ state: 'detached' });
  assert.ok(api.calls.some(key => key.startsWith('DELETE /api/workspaces/w2/tasks/')));

  await selectWorkspace(page, 'w1');
  const incoming = { id: 'remote', columnId: 'w1-todo', title: 'Yangi topshiriq' };
  await api.publish('/topic/workspace/w1', { type: 'TASK_CREATED', workspaceId: 'w1', data: incoming });
  await page.getByRole('button', { name: /Yangi topshiriq/ }).waitFor();
  assert.ok(!api.subscriptions.has('/topic/workspace/w2'));
  await page.reload();
  await boardReady(page);
  await selectWorkspace(page, 'w2');
  assert.equal(await page.locator('#board-container .card').count(), 0);
}

async function chat(page, api, shot) {
  await page.goto(origin + '/#login');
  await enter(page, 'sinov');
  await boardReady(page);
  await page.locator('.tab-btn[data-tab="chat"]').tap();
  const publicRow=page.locator('[data-chat-kind=PUBLIC] .chat-select-user');
  if(await page.locator('#tab-chat').getAttribute('class').then(s=>!s.includes('chat-open')))await publicRow.tap();
  const input = page.locator('#chat-msg-input');
  await input.fill('Salom, jamoa!');
  await page.locator('[data-action="send-chat-msg"]').tap();
  await page.locator('.chat-bubble.mine').filter({ hasText: 'Salom, jamoa!' }).waitFor();
  const reply = { id: 'm2', content: 'Salom, Aziza!', senderName: 'Sardor', senderId: 'u2' };
  api.messages.public.unshift(reply);
  await api.publish('/topic/public-chat', reply);
  await page.locator('.chat-bubble:not(.mine)').filter({ hasText: reply.content }).waitFor();
  await checkWidth(page);
  await shot('chat');
  if(await page.locator('[data-action=chat-back]').isVisible())await page.locator('[data-action=chat-back]').tap();
  await page.locator('[data-channel="direct"]').tap();
  await page.locator('.chat-user-item').filter({ hasText: 'Sardor' }).locator('.chat-select-user').tap();
  await page.locator('#chat-room-title').filter({ hasText: 'Sardor' }).waitFor();
  await input.fill('Shaxsiy xabar');
  await input.press('Enter');
  await page.locator('.chat-bubble.mine').filter({ hasText: 'Shaxsiy xabar' }).waitFor();
  assert.equal(await page.locator('.chat-bubble').count(), 1);
  await back(page);
  if(await page.locator('.tab-btn.active[data-tab="chat"]').isVisible())await back(page);
  await page.locator('.tab-btn.active[data-tab="board"]').waitFor();
  await page.context().setOffline(true);
  await page.locator('#mobile-status').filter({ hasText: 'Internet yo‘q' }).waitFor();
  await shot('offline');
  await page.context().setOffline(false);
  await page.locator('#mobile-status').waitFor({ state: 'hidden' });
  await boardReady(page);
}

async function themes(page, api, shot) {
  await page.goto(origin + '/#login');
  await enter(page, 'sinov');
  await boardReady(page);
  for (const theme of ['light', 'dark', 'gold-ai', 'eclipse', 'pixel', 'lunar']) {
    await page.locator('#mobile-tab-profile').tap();
    await page.locator('#tab-profile [data-tab="settings"]').tap();
    await page.locator(`[data-theme-val="${theme}"]`).tap();
    await page.locator(`html[data-theme="${theme}"] [data-theme-val="${theme}"][aria-pressed="true"]`).waitFor();
    await page.locator('.tab-btn[data-tab="board"]').tap();
    await page.getByRole('button', { name: /Haftalik rejani/ }).waitFor();
    await checkWidth(page);
    await shot('theme-' + theme);
  }
  await page.reload();
  await boardReady(page);
  assert.equal(await page.locator('html').getAttribute('data-theme'), 'lunar');
  await page.locator('#mobile-tab-profile').tap();
  await page.locator('#tab-profile [data-tab="settings"]').tap();
  await page.locator('[data-action="settings-section"][data-section="account"]').tap();
  page.once('dialog', dialog => dialog.accept());
  await page.locator('[data-action="logout"]').tap();
  await page.locator('#login-username').waitFor();
  assert.ok(api.calls.includes('POST /api/auth/logout'));
  assert.equal(await page.evaluate(() => sessionStorage.getItem('qa-session')), null);
  await page.reload();
  await page.locator('.home-primary').waitFor();
  assert.equal(api.calls.at(-1), 'POST /api/auth/logout');
}

async function slowWorkspace(page, api, shot) {
  let unblock;
  const metadata = new Promise(resolve => { unblock = resolve; });
  await page.route('**/api/workspaces/w1/members', async route => {
    await metadata;
    await route.fallback();
  });
  await page.goto(origin + '/#login');
  try {
    await enter(page, 'sinov');
    await page.locator('.list[data-col="w1-todo"]').waitFor({timeout:4000});
    await page.locator('#loader').waitFor({state:'hidden',timeout:1500});
    await shot('workspace-slow-metadata');
  } finally {unblock();}
}

async function retryWorkspace(page) {
  let fail = true;
  await page.route('**/api/workspaces?*', async route => {
    if (fail) return route.abort('failed');
    return route.fallback();
  });
  await page.goto(origin + '/#login');
  await enter(page, 'sinov');
  const retry = page.locator('#workspace-load-retry');
  await retry.waitFor({timeout:5000});
  await page.locator('#loader').waitFor({state:'hidden',timeout:1500});
  fail=false;
  await retry.tap();
  await boardReady(page);
}

async function loadingMotion(page, expectMotion) {
  await page.addInitScript(enabled => {
    Object.defineProperties(navigator, {
      deviceMemory: { value: enabled ? 8 : 2 },
      hardwareConcurrency: { value: enabled ? 8 : 2 }
    });
  }, expectMotion);
  let releaseProfile;
  const profile = new Promise(resolve => { releaseProfile = resolve; });
  await page.route('**/api/me', async route => {
    await profile;
    await route.fallback();
  });
  await page.goto(origin + '/#login');
  const loader = page.locator('#loader');
  const cup = loader.locator('.launch-china');
  try {
    await Promise.all([page.waitForRequest('**/api/me'), enter(page, 'sinov')]);
    await loader.waitFor({state:'visible'});
    assert.equal(await loader.locator('canvas').count(), 0);
    assert.equal(await page.locator('html.mobile-lite').count(), expectMotion ? 0 : 1);
    if (expectMotion) {
      // Sample after the entrance, while the workspace request is still held.
      await page.waitForFunction(() => {
        const cup = document.querySelector('#loader .launch-china');
        return cup.getAnimations().some(animation =>
          animation.animationName === 'android-cup-drift' && animation.currentTime > 650);
      });
      const firstPose = await cup.evaluate(img => getComputedStyle(img).transform);
      await page.waitForFunction(pose =>
        getComputedStyle(document.querySelector('#loader .launch-china')).transform !== pose, firstPose);
    } else {
      assert.equal(await cup.evaluate(img => getComputedStyle(img).animationName), 'none');
    }
    if(expectMotion && process.env.MEASURE_MOTION==='1'){
      const cdp=await page.context().newCDPSession(page);
      try {
        await cdp.send('Emulation.setCPUThrottlingRate', {rate:4});
        const result=await cup.evaluate(img=>new Promise(resolve=>{
          const durations=[];
          let start, last;
          function frame(now){
            start ??= now;
            if(last!==undefined)durations.push(now-last);
            last=now;
            if(now-start<1800){requestAnimationFrame(frame);return;}
            durations.sort((a,b)=>a-b);
            resolve({
              samples:durations.length,
              p95Ms:Math.round(durations[Math.ceil(durations.length*.95)-1]*10)/10,
              over50Ms:durations.filter(ms=>ms>50).length,
              animation:getComputedStyle(img).animationName,
            });
          }
          requestAnimationFrame(frame);
        }));
        console.log('MOTION-Chromium-CPU4x', JSON.stringify(result));
      } finally { await cdp.send('Emulation.setCPUThrottlingRate',{rate:1}); await cdp.detach(); }
    }
    if (expectMotion) {
      await page.emulateMedia({reducedMotion:'reduce'});
      await page.waitForFunction(() =>
        getComputedStyle(document.querySelector('#loader .launch-china')).animationName === 'none');
      await page.emulateMedia({reducedMotion:'no-preference'});
    }
  } finally { releaseProfile(); }
  await boardReady(page);
  assert.equal(await cup.evaluate(img => img.getAnimations().length),0,'Yopilgan yuklanish rasmini chizishni to‘xtatish');
}

async function recoverExistingSession(page, api) {
  await page.goto(origin + '/#login');
  await enter(page, 'aziza');
  await boardReady(page);
  const logins = api.calls.filter(call => call === 'POST /api/v2/auth/login').length;

  await page.addInitScript(() => Object.defineProperty(navigator, 'onLine', {value:false, configurable:true}));
  await page.reload();
  await page.locator('#loader-msg').filter({hasText:'Sessiya tiklanmoqda'}).waitFor();
  assert.equal(await page.locator('#login-view').isVisible(), false);
  // The WebView can boot from bundled assets before a network is available.
  await page.evaluate(() => {
    Object.defineProperty(navigator, 'onLine', {value:true, configurable:true});
    window.dispatchEvent(new Event('online'));
  });
  await boardReady(page);
  assert.equal(api.calls.filter(call => call === 'POST /api/v2/auth/login').length, logins);
}

async function recoverAfterStartupFailure(page) {
  await page.goto(origin + '/#login');
  await enter(page, 'aziza');
  await boardReady(page);
  await page.route('**/api/me', route => route.fulfill({
    status:503, headers:{'x-qa-expected':'1'}, json:{message:'synthetic outage'}
  }), {times:1});
  await page.reload();
  await page.locator('#loader-msg').filter({hasText:'Sessiya tiklanmoqda'}).waitFor();
  assert.equal(await page.locator('#login-view').isVisible(), false);
  await page.locator('#loader-retry').tap();
  await boardReady(page);
}

async function recoverAfterUnauthorizedRead(page) {
  await page.goto(origin + '/#login');
  await enter(page, 'aziza');
  await boardReady(page);
  await page.route('**/api/auth/refresh', route => route.fulfill({
    status:429, headers:{'x-qa-expected':'1','retry-after':'1'}, json:{}
  }), {times:1});
  await page.route('**/api/workspaces/w1/columns', route => route.fulfill({
    status:401, headers:{'x-qa-expected':'1'}, json:{}
  }), {times:1});
  await page.locator('#btn-refresh').tap();
  await page.locator('#session-retry').waitFor();
  assert.equal(await page.locator('#login-view').isVisible(), false);
  await page.locator('#session-retry').waitFor({state:'detached'});
  await boardReady(page);
}

async function reconnectInForeground(page, api) {
  await page.goto(origin + '/#login');
  await enter(page, 'aziza');
  await boardReady(page);
  const refreshes = api.calls.filter(call => call === 'POST /api/auth/refresh').length;
  const reads = api.calls.filter(call => call === 'GET /api/workspaces/w1/columns').length;
  await page.evaluate(() => {
    Object.defineProperty(document, 'hidden', {value:true, configurable:true});
    document.dispatchEvent(new Event('visibilitychange'));
    window.dispatchEvent(new Event('offline'));
    window.dispatchEvent(new Event('online'));
  });
  await page.locator('.paused-app').waitFor({state:'attached'});
  assert.equal(api.calls.filter(call => call === 'GET /api/workspaces/w1/columns').length, reads);
  await page.evaluate(() => {
    delete document.hidden;
    document.dispatchEvent(new Event('visibilitychange'));
  });
  await boardReady(page);
  assert.equal(await page.locator('#login-view').isVisible(), false);
  assert.equal(api.calls.filter(call => call === 'POST /api/auth/refresh').length, refreshes);
}

async function expiredSessionRequiresLogin(page) {
  await page.goto(origin + '/#login');
  await enter(page, 'aziza');
  await boardReady(page);
  await page.route('**/api/auth/refresh', route => route.fulfill({
    status:403, headers:{'x-qa-expected':'1'}, json:{errorCode:'SESSION_EXPIRED'}
  }), {times:1});
  await page.reload();
  await page.locator('#login-error').filter({hasText:'Sessiya tugagan. Qayta kiring.'}).waitFor();
  assert.equal(await page.locator('#login-view').isVisible(), true);
}

try {
  await (await import('./data-safety-browser.mjs')).dataSafety({scenario,origin,enter,boardReady,back});
  await (await import('./reliability-browser.mjs')).reliability({scenario,origin,enter,boardReady,back});
  await premiumEvolution({scenario, origin, enter, boardReady, back});
  await scenario('loading-motion',393,851, page => loadingMotion(page, true), 'no-preference');
  await scenario('loading-low-memory',393,851, page => loadingMotion(page, false), 'no-preference');
  await scenario('slow-metadata',393,851,slowWorkspace);
  await scenario('workspace-retry',393,851,retryWorkspace);
  await scenario('arcade',320,640,async(page,api,shot)=>{
    await page.goto(origin+'/#login');
    await enter(page,'sinov');
    await boardReady(page);
    const {arcade}=await import('./arcade-ui.mjs');
    await arcade(page,shot);
  });
  await scenario('session-offline-startup',393,851,recoverExistingSession);
  await scenario('session-startup-503',393,851,recoverAfterStartupFailure);
  await scenario('session-401-then-429',393,851,recoverAfterUnauthorizedRead);
  await scenario('session-confirmed-expiry',393,851,expiredSessionRequiresLogin);
  await scenario('session-foreground-reconnect',393,851,reconnectInForeground);
  await scenario('telegram-rc3-manual-return',320,568,independentTelegram);
  await scenario('telegram-rc3-manual-return',430,932,independentTelegram);
  if (!process.env.QUICK) {
  await scenario('registration', 360, 740, registration);
  await scenario('gmail', 390, 844, (page, api, shot) => verification(page, api, shot, 'gmail'));
  await scenario('telegram-device', 360, 640, (page, api, shot) => verification(page, api, shot, 'telegram'));
  await scenario('columns', 384, 832, columns);
  await scenario('workspace-tasks', 393, 851, tasks);
  await scenario('chat-offline', 412, 915, chat);
  await scenario('themes-logout', 360, 800, themes);
  }
} finally {
  await browser.close();
  server.close();
}
