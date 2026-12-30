// Read-only end-to-end browser fixture for embedded /app/. All API and STOMP
// traffic is handled in memory; no production network, credentials or writes.
// PLAYWRIGHT_MODULE=/abs/path/playwright/index.mjs SORTABLE_JS=/abs/path/Sortable.min.js CHROME=/path/to/chrome node scripts/test-web-stability.mjs
import assert from 'node:assert/strict';
import { createServer } from 'node:http';
import { once } from 'node:events';
import { readFile, realpath } from 'node:fs/promises';
import { join, sep, extname, resolve } from 'node:path';
import { pathToFileURL } from 'node:url';
const { chromium } = await import(process.env.PLAYWRIGHT_MODULE
  ? pathToFileURL(resolve(process.env.PLAYWRIGHT_MODULE)) : 'playwright');
const apk=Boolean(process.env.APK_PUBLIC);
const root = await realpath(process.env.APK_PUBLIC || process.env.WEB_STATIC || 'src/main/resources/static');
const sortable = await readFile(process.env.SORTABLE_JS || 'node_modules/sortablejs/Sortable.min.js');
const types = {'.html':'text/html','.js':'text/javascript','.css':'text/css','.json':'application/json',
  '.woff2':'font/woff2','.webp':'image/webp','.png':'image/png','.svg':'image/svg+xml'};
const server = createServer(async(req,res)=>{
  try {
    const path = decodeURIComponent(new URL(req.url,'http://127.0.0.1').pathname);
    const file = await realpath(join(root,path,path.endsWith('/')?'index.html':''));
    if (!file.startsWith(root+sep)) throw Error('outside static root');
    res.writeHead(200,{'Content-Type':types[extname(file)] || 'application/octet-stream'});
    res.end(await readFile(file));
  } catch { res.writeHead(404).end(); }
});
server.listen(0,'127.0.0.1'); await once(server,'listening');
const origin='http://127.0.0.1:'+server.address().port;
const browser=await chromium.launch({executablePath:process.env.CHROME||undefined,args:['--no-sandbox']});
const user={id:'u1',name:'sinov',fullName:'Sinovchi',role:'USER',telegramLinked:true,credentialsConfigured:true,statusNickname:'Okaxon'};
const wsList=[{id:'w1',title:'Jamoa',role:'OWNER'},{id:'w2',title:'Ikkinchi',role:'OWNER'}];
const col=(id,done=false)=>({id:id+(done?'-done':'-todo'),title:done?'Bajarildi':'Rejada',isDone:done,wipLimit:done?null:3});
const task=(id,title,workspace='w1')=>({id,title,publicId:'CH-'+id,workspaceId:workspace,columnId:workspace+'-todo',
  priority:'HIGH',lexoRank:id,assignees:[user],directions:[{id:'dir1',name:'Backend'}],labels:[{id:'label1',name:'Test'}],sprintId:'sprint1'});
const pageOf=content=>({content,number:0,totalPages:1,totalElements:content.length});
const summary=n=>({totalTasks:n,doneTasks:2,todoTasks:3,inProgressTasks:n-5,completionPercentage:29,workload:[]});
const wrap=data=>({success:true,message:'ok',data});
const gate=()=>{let release;const promise=new Promise(r=>release=r);return{release,promise};};
const delay=ms=>new Promise(r=>setTimeout(r,ms));
const fixtureToken='fixture.'+Buffer.from(JSON.stringify({exp:Math.floor(Date.now()/1000)+86400})).toString('base64url')+'.fixture';
const session={token:fixtureToken,refreshToken:'fixture-refresh'};
let failed=0;
async function check(name,fn){
  if(process.env.PROFILE_TEST_FILTER&&!name.includes(process.env.PROFILE_TEST_FILTER))return;
  try { await fn(); console.log('PASS',name); }
  catch(e){ failed++; console.error('FAIL',name,e.message); }
}
async function setup(mobile){
  const context=await browser.newContext({viewport:mobile?{width:393,height:851}:{width:1440,height:900},
    isMobile:mobile,hasTouch:mobile,reducedMotion:'reduce',serviceWorkers:'block',locale:'uz-UZ'});
  const tasks=[task('one','Birinchi'),task('two','Ikkinchi')], routes=[], calls=[], errors=[];
  let signedIn=false,me={...user};
  let profile={id:'u1',owner:true,name:'sinov',fullName:'Sinovchi',bio:'Tekshirilgan profil',profession:'Backend',city:'Toshkent',links:['https://example.invalid/team'],statusNickname:'Okaxon',online:true,stats:{assigned:2,done:1,focusSessions:0},visibility:{name:'ALL',fullName:'ALL',bio:'SELF',city:'WORKSPACE',statusNickname:'ALL'},relations:{followers:0,followingCount:1,friends:0}};
  let xp={lifetimeXp:0,availableXp:0,adminBonusXp:0,level:null,enabled:false,achievements:[]};
  let visitor={id:'00000000-0000-0000-0000-000000000002',owner:false,fullName:'Mehmon',bio:'<img src=x onerror=alert(1)>',links:['javascript:alert(1)','http://example.invalid/insecure'],relations:{contact:false,following:false,friendship:'NONE'}};
  tasks[1].columnId='w1-done';
  tasks.push({...task('arch','Archived'),isArchived:true});
  await context.route('**/*',async route=>{
    const req=route.request(), url=new URL(req.url());
    if(url.origin!==origin){
      if(url.hostname==='cdn.jsdelivr.net' && url.pathname==='/npm/sortablejs@1.15.2/Sortable.min.js')
        return route.fulfill({body:sortable,contentType:'text/javascript'});
      if(url.hostname==='fonts.googleapis.com')return route.fulfill({body:'',contentType:'text/css'});
      if(url.hostname==='fonts.gstatic.com')return route.abort();
      return route.abort('blockedbyclient');
    }
    if(!url.pathname.startsWith('/api/')) return route.continue();
    const p=url.pathname,method=req.method();
    calls.push({path:p,method});
    const ok=data=>route.fulfill({json:wrap(data)});
    const err=()=>route.fulfill({status:503,json:{message:'Fixture vaqtincha ishlamayapti'}});
    if(p==='/api/v2/auth/login'&&method==='POST'){signedIn=true;return ok({session});}
    if(p==='/api/auth/browser/bind'&&method==='POST'){assert.equal(req.postDataJSON()?.token,fixtureToken);return ok({token:fixtureToken});}
    if(p==='/api/auth/browser/resume'&&method==='POST')return ok({token:fixtureToken});
    if(p==='/api/auth/refresh'&&method==='POST')return signedIn?ok({accessToken:fixtureToken}):route.fulfill({status:401,json:{}});
    if(p==='/api/auth/logout'&&method==='POST'){signedIn=false;return ok(null);}
    if(p==='/api/auth/browser/logout'&&method==='POST'){signedIn=false;return ok(null);}
    if(!signedIn||req.headers().authorization!=='Bearer '+fixtureToken){errors.push('Unexpected auth '+method+' '+p);return route.fulfill({status:401,json:{}});}
    const entry=routes.find(r=>r.match(p,method));
    if(entry)return entry.run({route,ok,err,p});
    if(p==='/api/me')return ok(me);
    if(p==='/api/xp/me')return ok(xp);
    if(p==='/api/xp/me/ledger')return ok(pageOf([]));
    if(p==='/api/profiles/me'){
      if(method==='PATCH'){const x=req.postDataJSON();profile={...profile,...x,visibility:{...profile.visibility,...x.visibility}};}
      return ok(profile);
    }
    if(p==='/api/profiles/me/status'){profile={...profile,status:method==='DELETE'?null:req.postDataJSON()};return ok(profile);}
    if(p==='/api/profiles/search')return ok(pageOf([{id:visitor.id,fullName:visitor.fullName}]));
    if(p==='/api/profiles/'+visitor.id)return ok(visitor);
    if(p==='/api/profiles/'+visitor.id+'/achievements')return ok([]);
    if(p==='/api/xp/me/shop')return ok({availableXp:0,items:[],inventory:[]});
    if(p==='/api/profiles/'+visitor.id+'/contact'){visitor={...visitor,relations:{...visitor.relations,contact:method==='PUT'}};return ok(visitor);}
    if(p==='/api/profiles/'+visitor.id+'/follow'){visitor={...visitor,relations:{...visitor.relations,following:method==='PUT'}};return ok(visitor);}
    if(p==='/api/v2/auth/2fa')return ok({enabled:false,channels:['TELEGRAM','GMAIL']});
    if(p==='/api/v1/config/public')return ok({botUsername:'fixture_bot'});
    if(p==='/api/notifications')return ok(pageOf([]));
    if(p==='/api/timers/active')return ok(null);
    if(p==='/api/workspaces')return ok(pageOf(wsList));
    if(method!=='GET'){errors.push('Unexpected write '+method+' '+p);return route.fulfill({status:500,json:{}});}
    const m=/^\/api\/workspaces\/(w1|w2)\/(.*)$/.exec(p);
    if(m){
      const [,w,sub]=m;
      if(sub==='columns')return ok([col(w),col(w,true)].map(c=>({...c,tasks:tasks.filter(t=>t.columnId===c.id)})));
      if(sub==='members')return ok([user]);
      if(sub==='labels')return ok([{id:'label1',name:'Test'}]);
      if(sub==='directions')return ok([{id:'dir1',name:'Backend'}]);
      if(sub==='sprints')return ok([{id:'sprint1',name:'Sprint',status:'ACTIVE'}]);
      if(sub==='reports/summary')return ok(summary(w==='w1'?7:22));
      if(sub==='sprints/velocity')return ok({sprints:[]});
      if(sub==='activities')return ok(pageOf([]));
      if(sub.endsWith('/worklogs')||sub.endsWith('/subtasks'))return ok([]);
    }
    if(/^\/api\/tasks\/(one|two)\/(checklists|subtasks|worklogs|attachments)$/.test(p))return ok([]);
    if(/^\/api\/tasks\/(one|two)\/(comments|activities)$/.test(p))return ok(pageOf([]));
    if(/^\/api\/tasks\/(one|two)\/dependencies$/.test(p))return ok({blocking:[],blockedBy:[]});
    errors.push('Unknown API '+method+' '+p);return route.fulfill({status:500,json:{message:'Unexpected fixture route'}});
  });
  await context.routeWebSocket(/.*/,socket=>{
    if(socket.url()!==origin.replace('http:','ws:')+'/ws'){errors.push('Unexpected WS');return socket.close();}
    socket.onMessage(frame=>{if(frame.startsWith('CONNECT\n'))socket.send('CONNECTED\nversion:1.2\nheart-beat:0,0\n\n\0');});
  });
  const page=await context.newPage();page.setDefaultTimeout(15000);
  page.on('pageerror',error=>errors.push('Page error: '+error.message));
  async function login(){
    await page.goto(origin+(apk?'/':'/app/')+'#login',{waitUntil:'domcontentloaded',timeout:30000});
    await page.locator('#login-username').fill('sinov');
    await page.locator('#login-password').fill('Fixture123');
    await page.locator('#btn-auth-submit').click();
  }
  async function ready(timeout=12000){
    await page.locator('.list[data-col="w1-todo"] .card[data-id="one"]').waitFor({timeout});
    await page.locator('#loader').waitFor({state:'hidden',timeout});
  }
  async function tab(name){const target=page.locator((mobile?'.tab-btn':'.nav-item')+'[data-tab="'+name+'"]');if(mobile&&!await target.isVisible())await page.locator("#mobile-more-button").click();await target.click();}
  async function finish(){assert.deepEqual(errors,[]);await context.close();}
  return{context,page,tasks,routes,calls,errors,login,ready,tab,finish,setMe:v=>{me=v;}};
}

const input = '#prof-fullname-input', action = name => '[data-action="'+name+'"]';
async function open(f){
  await f.login();await f.ready();await f.tab('profile');
  await f.page.locator(input).waitFor();
  await f.page.waitForFunction(()=>document.querySelector('[data-action=save-profile]')&&!document.querySelector('[data-action=save-profile]').disabled).catch(()=>{});
}
const mode=apk?'APK':'WEB';
async function withPage(label,fn,mobile=true){
 await check(mode+' '+label,async()=>{
  const f=await setup(mobile);
  try{await open(f);await fn(f);assert.deepEqual(f.errors,[]);}
  finally{await f.context.close().catch(()=>{});}
 });
}
try {
 await withPage('layout all themes and widths; labels and 48px target',async({page})=>{
   for(const width of [360,393,412])for(const theme of ['light','dark','lunar','eclipse','pixel']){
     await page.setViewportSize({width,height:800});
     await page.evaluate(t=>setTheme(t),theme);
     await page.waitForFunction(()=>!!document.querySelector('[data-action=save-profile]')&&!document.querySelector('[data-action=save-profile]').disabled).catch(()=>{});
     const r=await page.evaluate(()=>{
       const c=document.getElementById('profile-container'),b=c.getBoundingClientRect();
       return {width:innerWidth,container:b.width,edges:[...c.querySelectorAll('.profile-card')].map(e=>e.getBoundingClientRect().right),
         button:c.querySelector('[data-action=save-profile]').getBoundingClientRect().height,
         label:c.querySelector('label[for=prof-fullname-input]')?.htmlFor};
     });
     assert.ok(r.container<=r.width+1 && r.edges.every(edge=>edge<=r.width+1),JSON.stringify({width,theme,r}));
     assert.ok(r.button>=48,JSON.stringify({width,theme,r}));
     assert.equal(r.label,'prof-fullname-input');
   }
   console.log('EVIDENCE layout 15 viewport/theme combinations');
 });
 await withPage('reverse GET and 503 fail closed',async({page,routes})=>{
   let reads=0;const hold=gate();
   routes.unshift({match:(p,m)=>p==='/api/me'&&m==='GET',run:async({ok})=>{
     if(++reads===1){await hold.promise;return ok({...user,fullName:'Old Response'});}
     return ok({...user,fullName:'Fresh Name'});
   }});
   await page.evaluate(()=>void renderProfileTab());
   for(let i=0;i<30&&reads===0;i++)await delay(20);
   assert.equal(reads,1);
   await page.evaluate(()=>renderProfileTab());
   await page.waitForFunction(()=>document.querySelector('#profile-container h3')?.textContent==='Fresh Name');
   hold.release();await delay(300);
   assert.equal(await page.locator('#profile-container h3').first().innerText(),'Fresh Name');
   routes.unshift({match:(p,m)=>p==='/api/me'&&m==='GET',run:({err})=>err()});
   await page.evaluate(()=>renderProfileTab());
   assert.equal(await page.locator(action('save-profile')).isDisabled(),true);
   assert.equal(await page.locator(action('unlink-telegram')).isDisabled(),true);
   assert.ok(await page.locator(action('retry-profile')).isVisible());
 });
 await withPage('draft survives theme, minimal single PATCH and canonical rendering',async({page,routes,calls,setMe})=>{
   await page.locator(input).fill('Draft Name');
   await page.evaluate(()=>setTheme('dark'));
   await page.waitForFunction(()=>!document.querySelector('[data-action=save-profile]')?.disabled);
   assert.equal(await page.locator(input).inputValue(),'Draft Name');
   let saves=0;const hold=gate();let body;
   routes.unshift({match:(p,m)=>p==='/api/users/me'&&m==='PATCH',run:async({route,ok})=>{
     saves++;body=route.request().postDataJSON();await hold.promise;
     const canonical={...user,name:'sinov',fullName:'Canonical Name'};delete canonical.statusNickname;setMe(canonical);
     return ok(canonical);
   }});
   await page.evaluate(()=>{void saveProfileData();void saveProfileData();});
   await delay(150);assert.equal(saves,1);
   assert.deepEqual(body,{fullName:'Draft Name'});
   hold.release();
   await page.waitForFunction(()=>document.querySelector('#profile-container h3')?.textContent==='Canonical Name');
   assert.equal(await page.locator(input).inputValue(),'Canonical Name');
   assert.match(await page.locator('#sidebar-userrole').innerText(),/Okaxon/);
   routes.unshift({match:(p,m)=>p==='/api/users/me'&&m==='PATCH',run:({err})=>err()});
   await page.locator(input).fill('Unsent Draft');
   await page.evaluate(()=>saveProfileData());
   assert.equal(await page.locator(input).inputValue(),'Unsent Draft');
 });
 await withPage('verified alternate channel and unlink confirmation',async({page,routes,calls,setMe})=>{
   await page.evaluate(()=>{authFlow.remind=()=>{};});
   setMe({...user,credentialsConfigured:false});
   routes.unshift({match:p=>p==='/api/v2/auth/2fa',run:({ok})=>ok({enabled:false,channels:['TELEGRAM']})});
   await page.evaluate(()=>renderProfileTab());
   assert.equal(await page.locator(action('unlink-telegram')).isDisabled(),true);
   await page.evaluate(()=>unlinkTelegramAccount());
   assert.equal(calls.filter(c=>c.method==='DELETE').length,0);
   routes.shift();setMe(user);
   await page.evaluate(()=>renderProfileTab());
   assert.equal(await page.locator(action('unlink-telegram')).isEnabled(),true);
   page.once('dialog',d=>d.dismiss());
   await page.locator(action('unlink-telegram')).click();
   assert.equal(calls.filter(c=>c.method==='DELETE').length,0);
   routes.unshift({match:(p,m)=>p==='/api/users/me/telegram'&&m==='DELETE',run:({ok})=>{setMe({...user,telegramLinked:false});return ok(null);}});
   page.once('dialog',d=>d.accept());
   await page.locator(action('unlink-telegram')).click();
   await page.waitForFunction(()=>!!document.querySelector('[data-action=link-telegram]'));
   assert.equal(calls.filter(c=>c.method==='DELETE').length,1);
 });
 await withPage('KPI excludes archived; correct mine CTA',async({page})=>{
   const vals=await page.locator('#profile-container .kpi-chip-val').allTextContents();
   assert.deepEqual(vals,['2','1','1']);
   assert.doesNotMatch(await page.locator('#profile-container').innerText(),/Live Sprint|Jarayonda/);
   await page.locator(action('profile-board-mine')).click();
   assert.equal(await page.locator('#tab-board').isVisible(),true);
   assert.equal(await page.locator('#main-filters [data-filter=mine]').getAttribute('aria-pressed'),'true');
 });
 await withPage('raw passwords and forced local reauthentication',async({page,routes})=>{
   let payload;
   routes.unshift({match:(p,m)=>p==='/api/users/me/change-password'&&m==='POST',run:({route,ok})=>{payload=route.request().postDataJSON();return ok(null);}});
   await page.locator(action('open-change-password')).click();
   await page.locator('#cp-old-pass').fill(' OldPass123 ');
   await page.locator('#cp-new-pass').fill(' NewPass123 ');
   await page.locator('#cp-confirm-pass').fill(' NewPass123 ');
   await page.locator('#btn-submit-change-pass').click();
   // The old signed-in DOM is hidden until a reload. On the new document
   // the shell can use display:none instead of the hidden attribute; confirm
   // the durable login message and actual visibility, not a fleeting attribute.
   await page.waitForFunction(()=>document.querySelector('#login-error')?.textContent.includes('Parol'));
   assert.deepEqual(payload,{oldPassword:' OldPass123 ',newPassword:' NewPass123 '});
   assert.equal(await page.locator('#app-shell').isVisible(),false);
 });
 await withPage('desktop profile fit',async({page})=>{
   const r=await page.evaluate(()=>({width:innerWidth,cards:[...document.querySelectorAll('#profile-container .profile-card')].map(e=>e.getBoundingClientRect().right)}));
   assert.ok(r.cards.every(x=>x<=r.width+1),JSON.stringify(r));
 },false);

 await withPage('Android profile links have a safe copy fallback',async({page,context})=>{
    await context.grantPermissions(['clipboard-read','clipboard-write']);
    const link=page.locator('#social-profile-container a.sp-link').first();
    await link.waitFor();const expected=await link.getAttribute('href');
    assert.ok(expected.startsWith('https://'));
    await page.evaluate(()=>navigator.clipboard.writeText('V2-test-sentinel'));
    await link.click();
    for(let attempt=0;attempt<20&&(await page.evaluate(()=>navigator.clipboard.readText()))!==expected;attempt++)await delay(100);
    assert.equal(await page.evaluate(()=>navigator.clipboard.readText()),expected);
 });
 await withPage('Android daily navigation and More dialog',async({page})=>{
    const nav=page.locator('.v2-bottom-nav'),menu=page.locator('#mobile-more-menu');
    await page.setViewportSize({width:360,height:740});
    assert.deepEqual(await nav.locator('.tab-btn > span:first-of-type').allTextContents(),['Doska','Vazifalarim','Muloqot','Profil','Ko‘proq']);
    const boxes=await nav.locator('.tab-btn').evaluateAll(items=>items.map(e=>e.getBoundingClientRect().toJSON()));
    assert.ok(boxes.every(b=>b.width>=48&&b.height>=48));
    await nav.locator('#mobile-more-button').click();await menu.waitFor();
    assert.deepEqual(await menu.locator('.tab-btn:visible span').allTextContents(),['Analitika','Sprintlar','Jamoa']);
    if(process.env.PROFILE_SCREENSHOTS)await page.screenshot({path:process.env.PROFILE_SCREENSHOTS+'/more-mobile.png'});
    await page.evaluate(()=>Mobile.back());await menu.waitFor({state:'hidden'});
    await nav.locator('#mobile-more-button').click();await menu.locator('[data-tab=stats]').click();
    await page.locator('#tab-stats').waitFor();assert.equal(await nav.locator('#mobile-more-button').getAttribute('aria-expanded'),'false');assert.ok(await nav.locator('#mobile-more-button').evaluate(e=>e.classList.contains('active')));
 });
 if(true) {
 await withPage('social profile real fields, privacy and status mutations',async({page,calls,routes})=>{
    const panel=page.locator('#social-profile-container');
    await panel.getByRole('button',{name:'Profilni tahrirlash'}).waitFor();
    assert.match(await panel.innerText(),/Tekshirilgan profil/);
    await panel.getByText('XP qoidalari hali admin tomonidan sozlanmagan.',{exact:true}).waitFor();
    assert.deepEqual(await panel.locator('.sp-activity .sp-stat strong').allTextContents(),['2','1','0']);
    await panel.getByRole('button',{name:'Profilni tahrirlash'}).click();
    const modal=page.locator('#custom-modal-view');
    await modal.getByLabel('Bio',{exact:true}).fill('Yangilangan bio');
    await modal.getByRole('button',{name:'Saqlash'}).click();
    await panel.getByText('Yangilangan bio',{exact:true}).waitFor();await page.waitForFunction(()=>!document.querySelector('#bottom-sheet')?.classList.contains('active'));await delay(200);
    await panel.getByRole('button',{name:'Maxfiylik'}).click();
    await modal.getByRole('combobox',{name:'Bio',exact:true}).selectOption('WORKSPACE');
    await modal.getByRole('button',{name:'Saqlash'}).click();
    await page.waitForFunction(()=>!document.querySelector('#bottom-sheet')?.classList.contains('active'));await delay(200);
    await panel.getByRole('button',{name:'Status',exact:true}).click();
    await modal.getByLabel('Status',{exact:true}).fill('Sinovdagi status');
    await modal.getByRole('button',{name:'Saqlash'}).click();
    await panel.getByText('Sinovdagi status',{exact:true}).waitFor();
    assert.equal(calls.filter(c=>c.path==='/api/profiles/me'&&c.method==='PATCH').length,2);
    assert.equal(calls.filter(c=>c.path==='/api/profiles/me/status'&&c.method==='PUT').length,1);
    await page.waitForFunction(()=>!document.querySelector('#bottom-sheet')?.classList.contains('active'));await delay(200);
    await panel.getByRole('button',{name:'Status',exact:true}).click();
    await modal.getByLabel('Status',{exact:true}).fill('');
    await modal.getByLabel('Emoji',{exact:true}).fill('🌸');
    await modal.getByRole('button',{name:'Saqlash'}).click();
    await panel.locator('.sp-status').getByText('🌸',{exact:true}).waitFor();
    await page.waitForFunction(()=>!document.querySelector('#bottom-sheet')?.classList.contains('active'));await delay(200);
    await panel.getByRole('button',{name:'Status',exact:true}).click();
    await modal.getByLabel('Emoji',{exact:true}).fill('');
    await modal.getByRole('checkbox',{name:'Bandman'}).check();
    await modal.getByRole('button',{name:'Saqlash'}).click();
    await panel.locator('.sp-status').getByText('Band',{exact:true}).waitFor();
    routes.unshift({match:(p,m)=>p==='/api/profiles/me'&&m==='GET',run:({err})=>err()});
    await page.evaluate(()=>ChoySocialProfile.refresh());
    await panel.getByRole('button',{name:'Qayta urinish'}).waitFor();
    assert.equal(await page.locator(input).isVisible(),true);
 });

 await withPage('actual XP summary, ledger and three-pin cap',async({page,routes})=>{
   const panel=page.locator('#social-profile-container'),modal=page.locator('#custom-modal-view');
   const earned=['a','b','c','d'].map((code,i)=>({code,name:'Yutuq '+code,earnedAt:'2026-12-25T00:00:00Z',pinnedPosition:i<3?i+1:null}));
   const summary={lifetimeXp:19,availableXp:11,adminBonusXp:4,level:2,enabled:true,achievements:earned};
   let pins;
   routes.unshift({match:(p,m)=>p==='/api/xp/me'&&m==='GET',run:({ok})=>ok(summary)});
   routes.unshift({match:(p,m)=>p==='/api/xp/me/ledger'&&m==='GET',run:({ok})=>ok(pageOf([{kind:'ADMIN_BONUS',amount:4,earnedAt:'2026-12-25T00:00:00Z',reason:'Sinov bonusi'}]))});
   routes.unshift({match:(p,m)=>p==='/api/xp/me/pins'&&m==='PUT',run:({ok,route})=>{pins=route.request().postDataJSON().codes;return ok({...summary,achievements:earned.map(a=>({...a,pinnedPosition:pins.includes(a.code)?pins.indexOf(a.code)+1:null}))});}});
   await page.evaluate(()=>ChoySocialProfile.refresh());
   await panel.getByText('2-daraja',{exact:true}).waitFor();
   assert.deepEqual(await panel.locator('.sp-upcoming .sp-stat strong').allTextContents(),['19','11','4']);
   await panel.getByRole('button',{name:'Yutuqlar va qadash'}).click();
   await modal.getByRole('checkbox',{name:'Yutuq d'}).click();
   assert.equal(await modal.getByRole('checkbox',{name:'Yutuq d'}).isChecked(),false);
   await modal.getByRole('checkbox',{name:'Yutuq a'}).uncheck();
   await modal.getByRole('checkbox',{name:'Yutuq d'}).check();
   await modal.getByRole('button',{name:'Qadashni saqlash'}).click();
   await panel.locator('.sp-pin').filter({hasText:'Yutuq d'}).waitFor();
   assert.deepEqual(pins,['b','c','d']);
   await page.waitForFunction(()=>!document.querySelector('#bottom-sheet')?.classList.contains('active'));await delay(200);
   await panel.getByRole('button',{name:'XP tarixi'}).click();
   await modal.getByText('Sinov bonusi',{exact:true}).waitFor();
   assert.match(await modal.innerText(),/\+4 XP/);
 });
 await withPage('visitor privacy, safe text, social contact and stale modal',async({page,routes,calls})=>{
    const panel=page.locator('#social-profile-container');
    await panel.getByRole('button',{name:'Foydalanuvchini topish'}).waitFor();
    await panel.getByRole('button',{name:'Foydalanuvchini topish'}).click();
    const modal=page.locator('#custom-modal-view');
    await modal.getByLabel('Login yoki ism').fill('Mehmon');
    await modal.getByRole('button',{name:'Qidirish',exact:true}).click();
    await modal.getByRole('button',{name:'Mehmon',exact:true}).click();
    await modal.getByRole('button',{name:'Kontaktga qo‘shish'}).waitFor();
    assert.match(await modal.innerText(),/<img src=x onerror=alert\(1\)>/);
    assert.equal(await modal.locator('a[href^="javascript:"],a[href^="http:"]').count(),0);
    assert.equal(await modal.locator('img').count(),0);
    assert.doesNotMatch(await modal.innerText(),/Sinovchi|Telegram Bot|Akkaunt xavfsizligi|Okaxon|XP balansi/);
    await modal.getByRole('button',{name:'Kontaktga qo‘shish'}).click();
    await modal.getByRole('button',{name:'Kontaktdan chiqarish'}).waitFor();
    assert.equal(calls.filter(c=>c.path.endsWith('/contact')&&c.method==='PUT').length,1);
    await page.evaluate(()=>closeSheet());
    const hold=gate();
    routes.unshift({match:(path,m)=>path==='/api/profiles/00000000-0000-0000-0000-000000000002'&&m==='GET',run:async({ok})=>{await hold.promise;return ok({id:'00000000-0000-0000-0000-000000000002',owner:false,fullName:'Stale visitor'});}});
    await page.evaluate(()=>ChoySocialProfile.openVisitor(socialProfileBridge(),'00000000-0000-0000-0000-000000000002'));
    await page.evaluate(()=>closeSheet());hold.release();await delay(300);
    assert.doesNotMatch(await modal.innerText(),/Stale visitor/);
 });
 await withPage('actual cosmetic XP shop purchase and equip',async({page,routes,calls})=>{
   const panel=page.locator('#social-profile-container'),modal=page.locator('#custom-modal-view');
   let bought=false,equipped=false;
   const item={code:'sakura-frame',name:'Sakura ramkasi',type:'AVATAR_FRAME',description:'Kosmetik ramka',priceXp:7,active:true,expiresAt:null,requiredAchievement:null,requiredLevel:null,owned:false,eligible:true};
   const catalog=()=>({availableXp:bought?8:15,items:[{...item,owned:bought,eligible:!bought}],inventory:bought?[{code:item.code,name:item.name,type:item.type,pricePaid:7,acquiredAt:'2026-12-25T00:00:00Z',equipped}]:[]});
   routes.unshift({match:(path,m)=>path==='/api/xp/me/shop'&&m==='GET',run:({ok})=>ok(catalog())});
   routes.unshift({match:(path,m)=>path==='/api/xp/me/shop/purchase'&&m==='POST',run:({ok,route})=>{assert.deepEqual(route.request().postDataJSON(),{code:item.code});bought=true;return ok(catalog());}});
   routes.unshift({match:(path,m)=>path==='/api/xp/me/shop/equip'&&m==='PUT',run:({ok,route})=>{assert.deepEqual(route.request().postDataJSON(),{type:item.type,code:item.code});equipped=true;return ok(catalog());}});
   await panel.getByRole('button',{name:'XP do‘koni'}).click();
   await modal.getByText('Sakura ramkasi',{exact:true}).waitFor();await modal.getByRole('button',{name:'7 XP xarid'}).click();
   await modal.getByText('8 XP',{exact:true}).waitFor();
   await modal.getByRole('button',{name:'Jihozlash'}).click();await modal.getByText('Jihozlangan',{exact:true}).waitFor();await panel.locator('.sp-equipped-frame').waitFor();
   assert.equal(calls.filter(c=>c.path==='/api/xp/me/shop/purchase'&&c.method==='POST').length,1);
 });
 await withPage('visitor pins are server-filtered, no owner balance or stale badge',async({page,routes,calls})=>{
    const panel=page.locator('#social-profile-container'),modal=page.locator('#custom-modal-view');
    let visible=true;
    routes.unshift({match:(path,m)=>path.endsWith('/achievements')&&m==='GET',run:({ok})=>ok(visible?[{code:'visible-pin',name:'Ochiq yutuq',earnedAt:'2026-12-25T00:00:00Z',pinnedPosition:1}]:[])});
    const ownerCalls=calls.filter(c=>c.path==='/api/xp/me').length;
    await panel.getByRole('button',{name:'Foydalanuvchini topish'}).click();
    await modal.getByLabel('Login yoki ism').fill('Mehmon');await modal.getByRole('button',{name:'Qidirish',exact:true}).click();
    await modal.getByRole('button',{name:'Mehmon',exact:true}).click();
    await modal.getByText('Ochiq yutuq',{exact:true}).waitFor();
    assert.doesNotMatch(await modal.innerText(),/Topilgan XP|Sarflash balansi|Admin bonusi|XP tarixi/);
    visible=false;
    await modal.getByRole('button',{name:'Kontaktga qo‘shish'}).click();
    await modal.getByRole('button',{name:'Kontaktdan chiqarish'}).waitFor();
    await modal.getByText('Ochiq yutuq',{exact:true}).waitFor({state:'detached'});
    assert.equal(calls.filter(c=>c.path==='/api/xp/me').length,ownerCalls);
 });
 await withPage('social viewport bounds and real screenshots',async({page})=>{
    const panel=page.locator('#social-profile-container');await panel.getByText('Tekshirilgan profil').waitFor();
    for(const width of [360,393,412,768,1280]){
      await page.setViewportSize({width,height:851});
      const boxes=await panel.locator('.sp-card,.sp-button').evaluateAll(es=>es.map(e=>({right:e.getBoundingClientRect().right,height:e.getBoundingClientRect().height,button:e.matches('button')})));
      assert.ok(boxes.every(x=>x.right<=width+1&&(!x.button||x.height>=44)),JSON.stringify({width,boxes}));
    }
    if(process.env.PROFILE_SCREENSHOTS){await page.setViewportSize({width:393,height:851});await page.screenshot({path:process.env.PROFILE_SCREENSHOTS+'/profile-mobile.png'});await page.setViewportSize({width:1440,height:900});await page.screenshot({path:process.env.PROFILE_SCREENSHOTS+'/profile-desktop.png'});}
 },false);
 }

} finally{await browser.close();await new Promise(r=>server.close(r));}
if(failed)process.exitCode=1;
