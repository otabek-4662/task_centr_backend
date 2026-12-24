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
  try { await fn(); console.log('PASS',name); }
  catch(e){ failed++; console.error('FAIL',name,e.message); }
}
async function setup(mobile){
  const context=await browser.newContext({viewport:mobile?{width:393,height:851}:{width:1440,height:900},
    isMobile:mobile,hasTouch:mobile,reducedMotion:'reduce',serviceWorkers:'block',locale:'uz-UZ'});
  const tasks=[task('one','Birinchi'),task('two','Ikkinchi')], routes=[], calls=[], errors=[];
  let signedIn=false,me={...user};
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
    if(url.pathname==='/app/mobile.js') return route.fulfill({contentType:'text/javascript',body:`window.Mobile={origin:location.origin,lite:true,awake:true,prepare:async()=>{window.browserSession={available:()=>false,save:async s=>s.token,resume:async()=>{throw Error('AUTH')},purge:()=>{},logout:async()=>{}}},attach:async()=>{},request:(p,o)=>fetch(p,o),socket:()=>new WebSocket(location.origin.replace('http','ws')+'/ws'),open:()=>{},haptic:()=>{},back:()=>{},files:{}};`});
    if(!url.pathname.startsWith('/api/')) return route.continue();
    const p=url.pathname,method=req.method();
    calls.push({path:p,method});
    const ok=data=>route.fulfill({json:wrap(data)});
    const err=()=>route.fulfill({status:503,json:{message:'Fixture vaqtincha ishlamayapti'}});
    if(p==='/api/v2/auth/login'&&method==='POST'){signedIn=true;return ok({session});}
    if(p==='/api/auth/browser/bind'&&method==='POST'){assert.equal(req.postDataJSON()?.token,fixtureToken);return ok({token:fixtureToken});}
    if(p==='/api/auth/browser/resume'&&method==='POST')return ok({token:fixtureToken});
    if(p==='/api/auth/browser/logout'&&method==='POST'){signedIn=false;return ok(null);}
    if(!signedIn||req.headers().authorization!=='Bearer '+fixtureToken){errors.push('Unexpected auth '+method+' '+p);return route.fulfill({status:401,json:{}});}
    const entry=routes.find(r=>r.match(p,method));
    if(entry)return entry.run({route,ok,err,p});
    if(p==='/api/me')return ok(me);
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
  const page=await context.newPage();page.setDefaultTimeout(6000);
  page.on('pageerror',error=>errors.push('Page error: '+error.message));
  async function login(){
    await page.goto(origin+(apk?'/':'/app/')+'#login');
    await page.locator('#login-username').fill('sinov');
    await page.locator('#login-password').fill('Fixture123');
    await page.locator('#btn-auth-submit').click();
  }
  async function ready(timeout=12000){
    await page.locator('.list[data-col="w1-todo"] .card[data-id="one"]').waitFor({timeout});
    await page.locator('#loader').waitFor({state:'hidden',timeout});
  }
  async function tab(name){await page.locator((mobile?'.tab-btn':'.nav-item')+'[data-tab="'+name+'"]').click();}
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
} finally{await browser.close();await new Promise(r=>server.close(r));}
if(failed)process.exitCode=1;
