// Run against www-qa after building it. CHOY_WEB_ROOT also enables local web and Mini App coverage.
import assert from 'node:assert/strict';
import {chromium} from 'playwright';
import {mockBackend} from './fixtures/mobile-api.mjs';
import {createServer} from 'node:http';
import {once} from 'node:events';
import {readFile, stat, mkdir} from 'node:fs/promises';
import {resolve, extname, sep} from 'node:path';

const { CHROME, CHOY_WEB_ROOT, SHOTS } = process.env;
const android = resolve('www-qa');
const browser = await chromium.launch({executablePath:CHROME});
if(SHOTS)await mkdir(SHOTS,{recursive:true});
const mime={'.html':'text/html; charset=utf-8','.css':'text/css','.js':'text/javascript','.woff2':'font/woff2','.ttf':'font/ttf','.webp':'image/webp','.png':'image/png','.svg':'image/svg+xml','.jpeg':'image/jpeg','.jpg':'image/jpeg','.json':'application/json'};
const wrapped=data=>({success:true,data});
async function serve(root, packaged) {
 const server=createServer(async(req,res)=>{
  try {
   let path=decodeURIComponent(new URL(req.url,'http://x').pathname);
   if(!packaged && path.startsWith('/app/'))path=path.slice(4);
   if(path.endsWith('/'))path+='index.html';
   const file=resolve(root,'.'+path);
   if(!file.startsWith(root+sep) || !(await stat(file)).isFile()) throw Error();
   res.writeHead(200,{'Content-Type':mime[extname(file)]??'application/octet-stream','Cache-Control':'no-cache'}).end(await readFile(file));
  } catch {res.writeHead(404).end('missing');}
 });
 server.listen(0,'127.0.0.1');
 await once(server,'listening');
 return {server,origin:'http://127.0.0.1:'+server.address().port};
}
const androidServer = await serve(android,true);
const webServer = CHOY_WEB_ROOT && await serve(resolve(CHOY_WEB_ROOT),false);
const summary={totalTasks:7,doneTasks:2,todoTasks:3,inProgressTasks:2,completionPercentage:28.6,workload:[{userId:'u1',userName:'sinov',userFullName:'Aziza Karimova',totalTasks:7,completedTasks:2,doneTasks:2}]};
const mine={id:'first',workspaceId:'w1',columnId:'w1-todo',publicId:'CH-1',title:'Haftalik rejani tuzish',priority:'HIGH',assignees:[{id:'u1',name:'sinov',fullName:'Aziza Karimova'}]};
async function fixture(ctx, origin, mode) {
 const stock=await mockBackend(ctx,origin);
 let token;
 await ctx.route('**/api/auth/browser/**',r=>{
  if(r.request().url().endsWith('/bind'))token=r.request().postDataJSON().token;
  return r.fulfill({json:wrapped({token})});
 });
 // Use the shared synthetic login to establish a mock session for Mini App bootstrap.
 await ctx.route('**/api/v2/auth/telegram/mini-app',r=>r.fulfill({json:wrapped({token:'qa.'+Buffer.from(JSON.stringify({exp:Math.floor(Date.now()/1000)+3600})).toString('base64url')+'.qa',refreshToken:'fixture-ref'})}));
 for(const part of ['reports/summary','sprints/velocity','activities','sprints','workspace-invitations','invitations','members','tasks/my','tasks/mine','my-tasks','users/me/tasks','backlog','invitations/me','invites']){
  await ctx.route(url=>url.origin===origin&&url.pathname.endsWith('/'+part)&&url.pathname.startsWith('/api/'),r=>{
   if(r.request().method()!=='GET'||part==='members')return r.fallback();
   const data=part==='reports/summary'?summary:part==='sprints/velocity'?{sprints:[{sprintName:'1-sprint',completedStoryPoints:4}]}:part==='activities'?{content:[{id:'a',actionType:'CHANGE',userFullName:'Aziza Karimova'}]}:part==='sprints'?[]:part==='users/me/tasks'?{content:[mine],totalPages:1}:{content:[],totalPages:1};
   return r.fulfill({json:wrapped(data)});
  });
 }
 await ctx.route(/https:\/\/(telegram\.org|fonts\.googleapis\.com|cdn\.jsdelivr\.net|fonts\.gstatic\.com)\//,r=>{
  const u=new URL(r.request().url());
  if(u.hostname==='cdn.jsdelivr.net' && u.pathname.includes('Sortable.min.js'))return r.fulfill({path:resolve(android,'app/Sortable.min.js'),contentType:'text/javascript'});
  return r.fulfill({body:'',contentType:r.request().resourceType()==='stylesheet'?'text/css':'text/javascript'});
 });
 if(mode==='mini')await ctx.addInitScript(()=>{
  const btn={show(){},hide(){},onClick(){},offClick(){},showProgress(){},hideProgress(){}};
  window.Telegram={WebApp:{initData:'hash=audit-fixture',colorScheme:'light',ready(){},expand(){},setHeaderColor(){},setBackgroundColor(){},MainButton:btn,BackButton:btn,showAlert(){},showConfirm(_m,f){f(true)}}};
 });
 if(mode==='mini'){
  // All protected API data for this emulated WebView use this fixture, not Telegram.
  await ctx.route('**/api/**',r=>{
   const p=new URL(r.request().url()).pathname;
   if(p==='/api/me')return r.fulfill({json:wrapped({id:'u1',name:'sinov',fullName:'Aziza Karimova',role:'USER',accountNumber:42})});
   if(p==='/api/workspaces')return r.fulfill({json:wrapped({content:[{id:'w1',title:'Jamoa',role:'OWNER'}],totalPages:1})});
   if(p==='/api/workspaces/w1/columns')return r.fulfill({json:wrapped([{id:'w1-todo',title:'Rejada',tasks:[mine]},{id:'w1-done',title:'Bajarildi',isDone:true,tasks:[]}])});
   if(p==='/api/workspaces/w1/members')return r.fulfill({json:wrapped([{id:'u1',name:'sinov',fullName:'Aziza Karimova'}])});
   if(p==='/api/profiles/me')return r.fulfill({json:wrapped({id:'u1',name:'sinov',fullName:'Aziza Karimova',owner:true,bio:'Sinov profili',visibility:{},statistics:{assigned:1,done:0}})});
   if(p==='/api/chat/conversations/unified')return r.fulfill({json:wrapped({items:[{kind:'PUBLIC',key:'global',title:'Umumiy xona',unread:1,pinned:false,archived:false,notificationMode:'ALL'}],hasMore:false})});
   if(p==='/api/chat/public')return r.fulfill({json:wrapped({content:[{id:'audit-msg',content:'Audit sinov xabari',senderName:'Sardor',senderId:'u2'}],totalPages:1})});
   if(p.startsWith('/api/auth/browser/')||p.endsWith('/mini-app')||p.endsWith('/reports/summary')||p.endsWith('/sprints/velocity')||p.endsWith('/activities'))return r.fallback();
   return r.fulfill({json:wrapped(p.includes('/xp/me')?{enabled:false,achievements:[]}:p.endsWith('/capabilities')?{canModeratePublic:false}:p.endsWith('/labels')||p.endsWith('/directions')||p.endsWith('/sprints')?[]:{content:[],totalPages:0})});
  });
 }
 stock.messages.public.push({id:'audit-msg',content:'Audit sinov xabari',senderName:'Sardor',senderId:'u2'});
 return stock;
}

async function testContext(mode, width, height, checks) {
  const {origin} = mode === 'android' ? androidServer : webServer;
  const context = await browser.newContext({
    viewport: {width, height}, isMobile: mode !== 'web', hasTouch: mode !== 'web',
    reducedMotion: 'reduce', locale: 'uz-UZ', serviceWorkers: 'block'
  });
  const api = await fixture(context, origin, mode);
  const page = await context.newPage();
  page.setDefaultTimeout(4500);
  const base = origin + (mode === 'android' ? '/' : '/app/');
  const screenshot = name => SHOTS && page.screenshot({path: resolve(SHOTS, mode + '-' + width + '-' + name + '.png')});
  async function login(){
    if (mode === 'mini') await page.goto(base);
    else {
      await page.goto('about:blank');
      await page.goto(base+'?audit=regression#login');
      await page.locator('#login-username, .list[data-col="w1-todo"] .card').first().waitFor({state:'attached'});
      await page.waitForFunction(() => [...document.querySelectorAll('#login-username, .list[data-col="w1-todo"] .card')].some(el=>el.getClientRects().length));
    }
    if (mode !== 'mini' && await page.locator('#login-username').isVisible()) {
      await page.locator('#login-username').fill('sinov');
      await page.locator('#login-password').fill('Sinov2026');
      await page.locator('#btn-auth-submit').click();
    }
    await page.locator('.list[data-col="w1-todo"] .card').waitFor();
    await page.locator('#loader').waitFor({state:'hidden'});
  }
  try {
    for (const [name, check] of Object.entries(checks)) {
      try {
        await login();
        await check(page, context, screenshot, base);
        console.log('PASS', mode, width, name);
      } catch (error) {
        process.exitCode=1;
        console.error('FAIL', mode, width, name, error.message);
      }
    }
    const failures = api.failures.filter(message => !(mode === 'mini' && message === 'STOMP connection without a valid QA session'));
    assert.deepEqual([...new Set(failures)],[]);
  } finally {
    await context.close();
  }
}

const selectTab = async (page, tab) => {
  await page.evaluate(tab => window.switchTab(tab), tab);
  await page.locator('#tab-'+tab).waitFor();
};
const setTheme = async (page, theme) => {
  await page.evaluate(theme => window.setTheme(theme), theme);
  await page.waitForFunction(theme => document.documentElement.dataset.theme === theme, theme);
};
const focusedWithinSheet = page => page.evaluate(() => Boolean(document.activeElement?.closest('#bottom-sheet')));
const openCard = async page => {
  const card = page.locator('.list[data-col="w1-todo"] .card').first();
  await card.focus();
  await page.keyboard.press('Enter');
  await page.locator('#task-detail-view').waitFor();
  return card;
};
async function focusCycle(page) {
  await setTheme(page,'pixel');
  const shell = page.locator('#app-shell');
  await page.waitForFunction(() => getComputedStyle(document.getElementById('app-shell')).backgroundColor !== 'rgba(0, 0, 0, 0)');
  const backgroundBefore = await shell.evaluate(el => getComputedStyle(el).backgroundColor);
  const card = await openCard(page);
  assert.ok(await focusedWithinSheet(page), 'Initial focus stays inside the dialog');
  const background = await shell.evaluate(el => {
    const css = getComputedStyle(el);
    return [el.inert, el.getClientRects().length > 0, css.visibility, css.backgroundColor];
  });
  assert.deepEqual(background,[true,true,'visible',backgroundBefore], 'Visible background retains the theme without receiving focus');
  for (const key of ['Shift+Tab', 'Tab', ...Array(20).fill('Tab')]) {
    await page.keyboard.press(key);
    assert.ok(await focusedWithinSheet(page), key+' stays inside the dialog');
  }
  await page.keyboard.press('Escape');
  await page.waitForFunction(() => !document.querySelector('#bottom-sheet').classList.contains('active'));
  assert.ok(await card.evaluate(el => el === document.activeElement), 'Escape returns focus to the original card');
}
async function nestedAndBack(page) {
  const card = await openCard(page);
  const historyLength = await page.evaluate(() => history.length);
  await page.locator('#task-detail-view [data-action="edit-task"]').click();
  await page.locator('#f-title').waitFor();
  assert.ok(await focusedWithinSheet(page), 'Focus moves into the edited task dialog');
  assert.equal(await page.evaluate(() => history.length), historyLength, 'Replacing a dialog preserves its history entry');
  await page.goBack();
  await page.waitForFunction(() => !document.querySelector('#bottom-sheet').classList.contains('active'));
  assert.ok(await card.evaluate(el => el === document.activeElement), 'Back returns focus to the original card');
}
async function deletedOpener(page) {
  const card = await openCard(page);
  await card.evaluate(el => el.remove());
  await page.keyboard.press('Escape');
  assert.ok(await page.evaluate(() => document.activeElement.matches('[data-tab="board"]')), 'Focus falls back to active navigation');
}

const ratio = locator => locator.evaluate(element => {
  const canvas = document.createElement('canvas');
  canvas.width = canvas.height = 1;
  const pixel = canvas.getContext('2d', {willReadFrequently: true});
  const rgb = color => {
    pixel.clearRect(0, 0, 1, 1);
    pixel.fillStyle = color;
    pixel.fillRect(0, 0, 1, 1);
    return [...pixel.getImageData(0, 0, 1, 1).data];
  };
  const brightness = color => color.slice(0,3).reduce((sum, channel, index) => {
    const fraction = channel / 255;
    return sum + [.2126,.7152,.0722][index] * (fraction <= .04045 ? fraction / 12.92 : ((fraction+.055)/1.055)**2.4);
  }, 0);
  const foreground = rgb(getComputedStyle(element).color);
  const background = node => {
    if (!node) throw Error('No opaque surface under the control');
    const value = rgb(getComputedStyle(node).backgroundColor);
    return value[3] === 255 ? value : background(node.parentElement);
  };
  const values = [brightness(foreground), brightness(background(element))].sort((a,b)=>b-a);
  return (values[0]+.05)/(values[1]+.05);
});
const reaches = async (locator, min, label) => {
  await locator.waitFor();
  const actual = await ratio(locator);
  return actual >= min ? null : label + ' ' + actual.toFixed(2) + ' < ' + min;
};
async function contrast(page, _context, screenshot) {
  const failures = [];
  for (const theme of ['light','dark','gold-ai','pixel']) {
    await setTheme(page, theme);
    await selectTab(page,theme==='pixel'?'profile':'settings');
    if(theme!=='pixel')await page.locator('[data-action="settings-section"][data-section="account"]').click();
    const target = theme==='pixel' ? '#social-profile-container .sp-button' :
      theme==='light' ? '[data-action="link-telegram"]:enabled' : '[data-step="devices"]:enabled';
    const locator = page.locator(target).first();
    failures.push(await reaches(locator, 4.5, theme+' profile button'));
    if (theme === 'pixel') await locator.scrollIntoViewIfNeeded();
  }
  await selectTab(page, 'chat');
  const row = page.locator('[data-chat-kind=PUBLIC] .chat-select-user');
  if (!await page.locator('#tab-chat.chat-open').count()) await row.click();
  for (const action of ['search-chat','chat-room-details']) {
    failures.push(await reaches(page.locator('.icon-btn[data-action="'+action+'"]'),3,'pixel '+action));
  }
  await screenshot('pixel-chat');
  await setTheme(page,'sakura');
  for (const tone of ['dark','light']) {
    await page.evaluate(tone => {
      if (document.querySelector('#tab-chat').dataset.chatTone !== tone) window.toggleChatTone();
    }, tone);
    for (const action of ['search-chat','chat-room-details']) {
      failures.push(await reaches(page.locator('.icon-btn[data-action="'+action+'"]'),3,tone+' Sakura '+action));
    }
  }
  assert.deepEqual(failures.filter(Boolean),[], 'Text and icons meet contrast thresholds');
}
async function variantANavigation(page) {
  await selectTab(page,'board');
  const workspace=page.locator('#main-header #ws');
  const notification=page.locator('#main-header [data-action="open-notifications"]');
  const compact=page.viewportSize().width<760;
  await workspace.waitFor({timeout:1500});
  await notification.waitFor({timeout:1500});
  assert.equal(await page.locator('#tab-board [data-action="new-task"]:visible').filter({hasText:'Yangi vazifa'}).count(),1);

  if(compact){
    const nav=page.locator('.bottom-tab-bar');
    assert.deepEqual(await nav.locator('[data-tab]').evaluateAll(items=>items.map(e=>e.dataset.tab)),['board','mytasks','chat','profile']);
    assert.ok(await nav.locator('button').evaluateAll(items=>items.every(e=>getComputedStyle(e).appearance==='none')),
      'Navigation buttons use the app theme instead of native button chrome');
    const more=nav.getByRole('button',{name:'Ko‘proq'});
    await more.click();
    const menu=page.locator('#mobile-more-menu');
    await menu.locator('[data-tab="sprints"]').click();
    await page.locator('#tab-sprints').waitFor();
    await menu.waitFor({state:'hidden'});
    assert.equal(await more.getAttribute('aria-expanded'),'false');
  }

  await selectTab(page,'chat');
  await workspace.waitFor();  // The mobile roster retains the global header.
  await notification.waitFor();
  for(const control of [workspace,notification,page.locator('#header-profile-btn')]){
    const bounds=await control.boundingBox();
    assert.ok(bounds.width>=48&&bounds.height>=48,'Global controls provide 48 px touch targets');
  }
  assert.equal(await page.locator('#tab-chat [data-action="open-notifications"]:visible').count(),0);
  await selectTab(page,'profile');
  await page.locator('#tab-profile').getByRole('button',{name:'Sozlamalar',exact:true}).click();
  await page.locator('#tab-settings').waitFor();
  await page.locator('#tab-settings [data-theme-val="sakura"]').waitFor();
  assert.equal(await page.locator('#tab-profile [data-theme-val]').count(),0);
  await page.locator('#tab-settings [data-action="settings-section"][data-section="account"]').click();
  await page.locator('#tab-settings [data-step="devices"]').waitFor();
  assert.equal(await page.locator('#tab-profile [data-step="devices"]').count(),0);
  await selectTab(page,'board');
  const avatar=page.locator('#header-profile-btn');
  await avatar.click();
  await page.locator('#profile-nav-menu').waitFor();
  await page.keyboard.press('Escape');
  assert.equal(await avatar.evaluate(e=>e===document.activeElement),true);
}

async function variantAProfileSave(page, context) {
  let name='Aziza Karimova',bio='Sinov profili',attempts=0,nameWrites=0;
  const user=()=>({id:'u1',name:'sinov',fullName:name,role:'USER',accountNumber:42});
  const profile=()=>({...user(),owner:true,bio,visibility:{bio:'ALL'},statistics:{assigned:1,done:0}});
  const accountPattern='**/api/users/me';
  const profilePattern='**/api/profiles/me';
  const account=route=>{
    if(route.request().method()!=='PATCH')return route.fallback();
    const body=route.request().postDataJSON();
    assert.deepEqual(body,{fullName:'Aziza Soliyeva'});
    name=body.fullName;nameWrites++;
    return route.fulfill({json:wrapped(user())});
  };
  const social=route=>{
    if(route.request().method()==='GET')return route.fulfill({json:wrapped(profile())});
    assert.equal(route.request().method(),'PATCH');
    assert.deepEqual(route.request().postDataJSON(),{bio:'Yangilangan bio'});
    if(++attempts===1)return route.fulfill({status:503,json:{success:false}});
    bio='Yangilangan bio';
    return route.fulfill({json:wrapped(profile())});
  };
  await context.route(accountPattern,account);
  await context.route(profilePattern,social);
  try {
    await page.locator('#header-profile-btn').click();
    await page.locator('#profile-nav-menu [data-action="edit-own-profile"]').click();
    const panel = page.locator('#custom-modal-view');
    await panel.getByLabel('To‘liq ism',{exact:true}).fill('Aziza Soliyeva');
    await panel.getByLabel('Bio',{exact:true}).fill('Yangilangan bio');
    await panel.getByRole('button',{name:'Saqlash',exact:true}).click();
    await panel.getByText(/Ism saqlandi/).waitFor();
    assert.equal(nameWrites,1);
    await panel.getByRole('button',{name:'Saqlash',exact:true}).click();
    await page.locator('#social-profile-container').getByText('Yangilangan bio',{exact:true}).waitFor();
    assert.equal(nameWrites,1,'A successful name change is not replayed after a bio failure');
  } finally {
    await context.unroute(accountPattern,account);
    await context.unroute(profilePattern,social);
  }
}

async function isolatedThemes(page) {
  const themes=['light','dark','gold-ai','eclipse','lunar','pixel','sakura'];
  const chatPalettes=new Set(), profilePalettes=new Set();
  const profiles=page.locator('#settings-container .theme-card');
  await page.clock.setFixedTime(new Date('2026-12-31T12:00:00+05:00'));
  await selectTab(page,'settings');
  await profiles.first().waitFor();
  assert.deepEqual(await profiles.evaluateAll(cards=>cards.map(card=>card.dataset.themeVal)),themes);

  for(const theme of themes){
    const isSakura=theme==='sakura';
    await setTheme(page,theme);
    await selectTab(page,'profile');
    const profileLabel=page.locator('#social-profile-container .sp-banner-label');
    await profileLabel.waitFor({state:'attached'});
    assert.equal(await profileLabel.isVisible(),isSakura,theme+' profile banner');
    profilePalettes.add(await profileLabel.evaluate(node=>getComputedStyle(node.parentElement).backgroundImage));
    await selectTab(page,'board');
    assert.ok(await page.locator('#main-header #ws').isVisible(),theme+' workspace picker');
    const tree=page.locator('#sakura-tree');
    const dock=page.locator('.sakura-mini');
    if(isSakura) assert.ok(await tree.isVisible()||await dock.isVisible());
    else assert.equal(await tree.isVisible()||await dock.isVisible(),false,theme+' shows Sakura artwork');

    await selectTab(page,'chat');
    assert.equal(await page.locator('#tab-chat').getByText('Sakura Dusk',{exact:true}).isVisible(),isSakura);
    assert.equal(await page.locator('[data-action="chat-theme"]').isVisible(),isSakura);
    chatPalettes.add(await page.locator('#tab-chat').evaluate(node=>{
      const style=getComputedStyle(node);
      return [style.backgroundColor,style.getPropertyValue('--chat-accent').trim()].join(':');
    }));
  }
  assert.equal(chatPalettes.size,themes.length,'Each theme gives Muloqot its own palette');
  assert.equal(profilePalettes.size,themes.length,'Each theme gives the profile its own banner');
  await setTheme(page,'light');
  await page.reload();
  await page.locator('.list[data-col="w1-todo"] .card').waitFor();
  assert.equal(await page.locator('html').getAttribute('data-theme'),'light');
  assert.equal(await page.locator('#sakura-tree').isVisible(),false);
}
async function statsReflow(page, _context, screenshot) {
  await setTheme(page,'eclipse');
  await selectTab(page,'stats');
  const select = page.locator('#stats-ws');
  await page.locator('.stat-num').first().waitFor();
  const metrics = await select.evaluate(el => {
    const css = getComputedStyle(el);
    const canvas = document.createElement('canvas').getContext('2d');
    canvas.font = css.font || css.fontSize+' '+css.fontFamily;
    const available = el.clientWidth - parseFloat(css.paddingInlineStart) - parseFloat(css.paddingInlineEnd);
    const selected = el.selectedOptions[0].textContent;
    const panel = document.querySelector('#stats-container');
    return {available, textWidth:canvas.measureText(selected).width, selected, spill:panel.scrollWidth-panel.clientWidth};
  });
  await screenshot('eclipse-analitika');
  assert.equal(metrics.selected,'Jamoa');
  assert.ok(metrics.available >= metrics.textWidth, 'Selected workspace text fits inside the control');
  assert.ok(metrics.spill <= 1, 'Analytics has no inner horizontal scroll: '+metrics.spill);
}
async function touchTargets(page, _context, screenshot) {
  await setTheme(page,'pixel');
  const failures = [];
  const target = async (selector, name) => {
    const item = page.locator(selector).first();
    await item.waitFor();
    const box = await item.boundingBox();
    if(box.height<48||box.width<48)failures.push(name+' '+Math.round(box.width)+'×'+Math.round(box.height));
  };
  await target('#search-input','board search');
  await target('.composer-input','quick add');
  await page.locator('#app-shell.compact-pixel-board').waitFor();
  await target('.pixel-quick-submit','quick save');
  await target('#main-header [data-action="new-task"]','detailed task');
  const column = page.locator('.col-header-left .col-title-text').first();
  if (!await column.evaluate(el=>el.clientWidth>=el.scrollWidth)) failures.push('Short column title needs more room');
  await openCard(page);
  await page.locator('#task-detail-view [data-action="edit-task"]').click();
  for(const id of ['f-title','f-col','f-date','f-priority','f-desc'])
    await target('#'+id, id);
  await target('[data-action=save-task]', 'save task');
  await target('#bottom-sheet .sheet-top-bar button','close task sheet');
  await page.setViewportSize({width:320,height:335});
  await page.locator('#f-title').focus();
  assert.ok(await focusedWithinSheet(page), 'The focused field stays in the short viewport dialog');
  await screenshot('task-editor');
  await page.keyboard.press('Escape');
  await page.setViewportSize({width:320,height:568});
  await selectTab(page,'chat');
  await page.locator('[data-chat-kind=PUBLIC] .chat-select-user').click();
  await target('#tab-chat .cb-author','message author');
  await target('#tab-chat [data-action="search-chat"]','chat search');
  await target('#tab-chat .icon-btn[data-action="chat-room-details"]','chat settings');
  const title = await page.locator('#chat-room-title').evaluate(el=>({title:el.textContent,width:el.scrollWidth,height:el.scrollHeight,visibleWidth:el.clientWidth,visibleHeight:el.clientHeight}));
  assert.equal(title.title, 'Umumiy xona');
  assert.ok(title.width <= title.visibleWidth && title.height <= title.visibleHeight, 'The chat title fits alongside larger targets');
  assert.deepEqual(failures,[], 'Audited mobile targets are at least 48×48');
}
async function toastPosition(page, _context, screenshot) {
  await setTheme(page,'pixel');
  const toast = page.locator('#toast');
  await toast.waitFor();
  const above = async (control, name) => {
    const [message, lower] = await Promise.all([toast.boundingBox(),control.boundingBox()]);
    assert.ok(message.y + message.height <= lower.y, 'Toast clears '+name+' ('+(message.y+message.height)+' ≤ '+lower.y+')');
  };
  await above(page.locator('.col-inline-composer').first(),'column composer');
  await above(page.locator('.bottom-tab-bar'),'navigation');
  await selectTab(page,'chat');
  await page.locator('[data-chat-kind=PUBLIC] .chat-select-user').click();
  await setTheme(page,'dark');
  await above(page.locator('#tab-chat .chat-composer'),'chat composer');
  await screenshot('chat-toast');
}
async function notifications(page, context) {
  const button = page.locator('#btn-read-all-notifs');
  const list = page.locator('#notifs-list-box');
  const empty = page.locator('#notifs-list-box .empty-placeholder');
  let notifications = [];
  let acknowledged = 0;
  await context.route('**/api/notifications**', route => {
    if(route.request().method() === 'PUT') {
      acknowledged++;
      notifications=notifications.map(item => ({...item,read:true}));
      return route.fulfill({json:wrapped(null)});
    }
    const unreadOnly = new URL(route.request().url()).searchParams.get('unreadOnly') === 'true';
    const content = unreadOnly ? notifications.filter(item => !item.read) : notifications;
    return route.fulfill({json:wrapped({content,totalElements:content.length,totalPages:1})});
  });
  const open = () => page.evaluate(() => window.openNotificationsModal());
  await open();
  await empty.waitFor();
  assert.equal(await button.isVisible(),false,'Empty inbox has no read-all action');
  await page.keyboard.press('Escape');
  notifications = [{id:'note-1', title:'Sinov bildirgisi', read:true}];
  await open();
  await list.getByText('Sinov bildirgisi').waitFor();
  assert.equal(await button.isVisible(),false,'Already read inbox has no read-all action');
  await page.keyboard.press('Escape');
  notifications = [{id:'note-2', title:'Yangi bildirgi', read:false}];
  await open();
  await button.click();
  await list.getByText('Yangi bildirgi').waitFor();
  assert.equal(acknowledged,1);
  await button.waitFor({state:'hidden'});
}


async function deepRegressions(page, context) {
  const pixel = page.locator('[data-theme-val="pixel"]');
  await selectTab(page,'settings');
  await pixel.waitFor();
  await pixel.focus();
  await page.keyboard.press('Enter');
  assert.ok(await pixel.evaluate(el=>el === document.activeElement),'Theme card retains keyboard focus');

  await selectTab(page,'board');
  const card = await openCard(page);
  await page.evaluate(async () => { window.closeSheet(); await window.openSheet('view','first'); });
  await page.waitForFunction(() => history.state?.tcSheet && document.querySelector('#bottom-sheet').classList.contains('active'));
  await page.waitForTimeout(100);
  assert.ok(await page.locator('#task-detail-view').isVisible(),'Previous history event leaves the new dialog open');
  await page.keyboard.press('Escape');
  await page.waitForFunction(() => !history.state?.tcSheet);
  assert.ok(await card.evaluate(el=>el===document.activeElement),'Escape restores focus after dialog reopens');

  let unread = true;
  const records = Array.from({length:30},(_,id)=>({id:'read-'+id,title:'O‘qilgan '+id,read:true}));
  await context.route('**/api/notifications**',route=>{
    const url = new URL(route.request().url());
    const older = {id:'older',title:'Eski o‘qilmagan',referenceId:'first',read:!unread};
    if (route.request().method()==='PUT') {
      unread = false;
      return route.fulfill({json:wrapped(null)});
    }
    if (url.searchParams.get('unreadOnly'))return route.fulfill({json:wrapped({content:unread?[older]:[],totalElements:unread?1:0,totalPages:unread?1:0})});
    return route.fulfill({json:wrapped({content:url.searchParams.get('page')==='1'?[older]:records,totalElements:31,totalPages:2})});
  });
  await page.evaluate(()=>window.openNotificationsModal());
  const readAll = page.locator('#btn-read-all-notifs');
  await readAll.waitFor();
  const more = page.getByRole('button',{name:'Yana yuklash'});
  await more.focus();
  await page.keyboard.press('Enter');
  const older = page.getByRole('button',{name:'Eski o‘qilmagan'});
  await older.waitFor();
  assert.ok(await older.evaluate(el=>el===document.activeElement),'Paging moves focus to the first added notification');
  await page.keyboard.press('Enter');
  await page.locator('#task-detail-view').waitFor();
  assert.equal(unread,false);
  await page.keyboard.press('Escape');

  if (page.viewportSize().width !== 320) return;
  await selectTab(page,'board');
  await page.locator('#app-shell.compact-pixel-board').waitFor();
  const label = page.locator('.col:has(.list[data-col=w1-done]) .col-title-text');
  const layout = await label.evaluate(el=>{
    const column=el.closest('.col');
    column.scrollIntoView({block:'nearest',inline:'start'});
    const quick=column.querySelector('.pixel-quick-submit');
    const detailed=document.querySelector('#main-header [data-action="new-task"]');
    if(!quick?.getClientRects().length || !detailed?.getClientRects().length) throw new Error('Compact Pixel creation controls must be visible');
    const a=quick.getBoundingClientRect();
    const b=detailed.getBoundingClientRect();
    return {fit:el.clientWidth>=el.scrollWidth,overlap:a.x<b.right&&a.right>b.x&&a.y<b.bottom&&a.bottom>b.y};
  });
  assert.deepEqual(layout,{fit:true,overlap:false},'Pixel complete column label fits and composer remains unobstructed');
  await selectTab(page,'chat');
  await page.locator('[data-chat-kind=PUBLIC] .chat-select-user').click();
  const search = page.locator('.chat-room-header [data-action=search-chat]');
  await search.focus();
  await page.evaluate(()=>showErrorNotification('So‘rov bajarilmadi. Internetga ulanishni tekshirib, qayta urinib ko‘ring.'));
  const alert = page.getByRole('alert').filter({hasText:'So‘rov bajarilmadi'});
  const [a,b] = await Promise.all([alert.boundingBox(),search.boundingBox()]);
  assert.ok(a.y>=b.y+b.height,'Chat error avoids the focused search control');
}

async function fastReturnAndRetry(page, context, _screenshot, base) {
  let release;
  const waiting = new Promise(resolve => { release = resolve; });
  const workspaces = '**/api/workspaces?*';
  const columns = '**/api/workspaces/w1/columns';
  const config = '**/api/v1/config/public';
  let releaseConfig;
  const configPending = new Promise(resolve => { releaseConfig = resolve; });
  let failList = true, failBoard = true;
  const readWorkspaces = async route => {
    await waiting;
    if (failList) return route.abort();
    return route.fallback();
  };
  const readColumns = route => failBoard ? route.abort() : route.fallback();
  const readConfig = async route => { await configPending; await route.fallback(); };
  await context.route(workspaces, readWorkspaces);
  await context.route(columns, readColumns);
  await context.route(config, readConfig);
  try {
    const start = performance.now();
    await page.goto(base);
    await page.locator('#loader').waitFor({state:'hidden',timeout:1600});
    await page.getByText('Ish maydonlari yuklanmoqda…',{exact:true}).waitFor();
    console.log('WORKSPACE-SHELL', page.viewportSize().width, Math.round(performance.now()-start), 'ms, workspace request held');
    release();
    await page.getByText('Ish maydonlari yuklanmadi.',{exact:true}).waitFor();
    const retry = page.locator('#workspace-load-retry');
    failList = false;
    await retry.click();
    await page.getByText('Doska yuklanmadi.',{exact:true}).waitFor();
    failBoard = false;
    await retry.click();
    await page.locator('.list[data-col="w1-todo"] .card').waitFor();
    assert.equal(await retry.isVisible(),false);
  } finally {
    release();
    releaseConfig();
    await context.unroute(workspaces,readWorkspaces);
    await context.unroute(columns,readColumns);
    await context.unroute(config,readConfig);
  }
}

async function warmStats(page, context) {
  await selectTab(page,'stats');
  const total = page.locator('.stats-grid [data-count="7"]');
  await total.waitFor();
  await page.getByText('1-sprint',{exact:true}).waitFor();
  await selectTab(page,'board');
  let release;
  const waiting = new Promise(resolve => { release = resolve; });
  const stats = '**/api/workspaces/w1/reports/summary';
  let fail = true, denied = false;
  const readSummary = async route => {
    await waiting;
    if (denied) return route.fulfill({status:403,json:{success:false}});
    if (fail) return route.abort();
    return route.fallback();
  };
  await context.route(stats, readSummary);
  try {
    await selectTab(page,'stats');
    await total.waitFor({timeout:1200});
    release();
    const retry = page.locator('#stats-container').getByRole('button',{name:'Qayta urinish'});
    await retry.waitFor();
    assert.equal(await total.isVisible(),true);
    fail = false;
    await retry.click();
    await retry.waitFor({state:'hidden'});
    assert.equal(await total.isVisible(),true);
    await page.getByText('Statistika yangilanmoqda…',{exact:true}).waitFor({state:'hidden'});
    await selectTab(page,'board');
    denied = true;
    await Promise.all([
      page.waitForResponse(response => response.url().endsWith('/reports/summary') && response.status()===403),
      selectTab(page,'stats')
    ]);
    await total.waitFor({state:'hidden'});
  } finally {
    release();
    await context.unroute(stats,readSummary);
  }
}

try {
  const contexts = [testContext('android',320,568,{
    variantANavigation,isolatedThemes,fastReturnAndRetry,warmStats,focusCycle,nestedAndBack,deletedOpener,contrast,statsReflow,touchTargets,toastPosition,notifications,deepRegressions
  })];
  if(webServer)contexts.push(
    testContext('web',1440,900,{variantANavigation,variantAProfileSave,isolatedThemes,fastReturnAndRetry,warmStats,focusCycle,nestedAndBack,notifications,deepRegressions}),
    testContext('mini',390,780,{variantANavigation,isolatedThemes,fastReturnAndRetry,warmStats,focusCycle,contrast,deepRegressions})
  );
  const results = await Promise.allSettled(contexts);
  for(const result of results)if(result.status==='rejected'){
    console.error(result.reason);
    process.exitCode=1;
  }
} finally {
  await browser.close();
  androidServer.server.close();
  webServer && webServer.server.close();
}
