// Read-only end-to-end browser fixture for embedded /app/. All API and STOMP
// traffic is handled in memory; no production network, credentials or writes.
// WEB_STATIC=../src/main/resources/static CHROME=/path/to/chrome node tests/v2-fixtures/sakura.mjs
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
const browser=await chromium.launch({executablePath:process.env.CHROME||undefined,args:['--no-sandbox','--enable-webgl','--use-angle=swiftshader','--enable-unsafe-swiftshader']});
const user={id:'u1',name:'sinov',fullName:'Sinovchi',role:'USER',telegramLinked:true,credentialsConfigured:true,statusNickname:'Ishongan tog‘imiz',taskCount:31};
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
async function setup(mobile,device="default"){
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
    if(p==='/api/v2/auth/2fa')return ok({enabled:false,channels:['TELEGRAM','GMAIL']});
    if(p==='/api/v1/config/public')return ok({botUsername:'fixture_bot'});
    if(p==='/api/notifications')return ok(pageOf([]));
    if(p==='/api/timers/active')return ok(null);
    if(p==='/api/timers/start'&&method==='POST'){assert.deepEqual(req.postDataJSON(),{taskId:'one',targetMinutes:25});return ok({taskId:'one',taskTitle:'Birinchi',targetMinutes:25,elapsedSeconds:0});}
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
  if(device!=="default")await context.addInitScript(low=>{
    Object.defineProperty(navigator,'hardwareConcurrency',{get:()=>low?4:8});
    Object.defineProperty(navigator,'deviceMemory',{get:()=>low?4:8});
  },device==='low');
  const page=await context.newPage();page.setDefaultTimeout(8500);await page.clock.setFixedTime(new Date('2026-12-25T05:00:00+05:00'));
  page.on('pageerror',error=>errors.push('Page error: '+error.message));
  async function login(){
    await page.goto(origin+(apk?'/':'/app/')+'?fixture=1#login');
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


try {
 for (const mobile of [true,false]) await check('Sakura actual entry, statistics and existing focus '+(mobile?'mobile':'desktop'),async()=>{
  const f=await setup(mobile);
  const {page}=f;
  try{
   await page.goto(origin+(apk?'/':'/app/'));
   await page.locator('#home-view').waitFor();
   assert.equal(await page.locator('#home-view .sakura-tree').count(),0);
   await f.login(); await f.ready();
   await page.evaluate(()=>setTheme('sakura'));
   await page.locator('#hero-mini-dock [data-action=toggle-hero]').first().click();
   const tree=page.locator('#sakura-tree');
   await tree.waitFor();
   assert.equal(await tree.getAttribute('data-action'),'piyola-interact');
   await tree.click();
   await page.locator('#sakura-summary').waitFor();
   assert.equal(await page.locator('#sakura-rank').innerText(),'Ishongan tog‘imiz');
   assert.equal(await page.locator('#sakura-assigned-global').innerText(),'31');
   assert.equal(await page.locator('#sakura-mine-total').innerText(),'2');
   assert.equal(await page.locator('#sakura-mine-done').innerText(),'1');
   assert.equal(await page.locator('#sakura-mine-remaining').innerText(),'1');
   assert.equal(f.calls.filter(c=>c.path==='/api/timers/start').length,0);
   const focus=page.locator('#sakura-summary [data-action=sakura-focus-task]');
   assert.equal(await focus.count(),1);
   await focus.click();
   await page.locator('#btn-focus-timer').waitFor();
   await page.locator('#btn-focus-timer').click();
   await page.locator('#active-timer-banner').waitFor();
   assert.equal(f.calls.filter(c=>c.path==='/api/timers/start').length,1);
   assert.deepEqual(f.errors,[]);
  }finally{await f.context.close();}
 });

 await check('Sakura opt-in, seasonal snow, reduced motion and lazy loading',async()=>{
  const f=await setup(true,'high');const {page}=f;
  const requested=[];page.on('request',r=>{if(r.url().includes('/app/sakura/scene.js'))requested.push(r.url());});
  try{
    await f.login();await f.ready();await page.evaluate(()=>setTheme('dark'));
    assert.equal(await page.locator('#sakura-tree').isVisible(),false);
    assert.equal(requested.length,0);
    await page.evaluate(()=>setTheme('sakura'));
    await page.locator('#hero-mini-dock [data-action=toggle-hero]').first().click();
    await page.locator('#sakura-tree').waitFor();
    assert.equal(requested.length,0);
    await page.emulateMedia({reducedMotion:'no-preference'});
    await page.waitForFunction(()=>document.querySelector('#sakura-tree').dataset.render==='ready',{},{timeout:25000});
    assert.equal(requested.length,1);
    await page.evaluate(()=>handleRealTimeEvent({type:'NEW_NOTIFICATION',data:{id:'demo-n1',read:false,type:'MENTION'}},'destination:/user/queue/notifications\n\n'));
    assert.equal(await page.locator('#sakura-tree').evaluate(e=>e.classList.contains('sakura-notice')),true);
    await page.evaluate(()=>{document.querySelector('#sakura-tree').classList.remove('sakura-notice');handleRealTimeEvent({type:'NEW_NOTIFICATION',data:{id:'demo-n1',read:false,type:'MENTION'}},'destination:/user/queue/notifications\n\n');});
    assert.equal(await page.locator('#sakura-tree').evaluate(e=>e.classList.contains('sakura-notice')),false);
    await page.emulateMedia({reducedMotion:'reduce'});
    if(process.env.SAKURA_ARTIFACTS){await page.waitForTimeout(1300);await page.screenshot({path:process.env.SAKURA_ARTIFACTS+'/sakura-board.png',timeout:30000,animations:'disabled'});}
    await page.locator('#sakura-tree').click();await page.locator('#sakura-summary').waitFor();
    if(process.env.SAKURA_ARTIFACTS){await page.waitForTimeout(500);await page.screenshot({path:process.env.SAKURA_ARTIFACTS+'/sakura-summary.png',timeout:30000,animations:'disabled'});}
    await page.evaluate(()=>closeSheet());await page.emulateMedia({reducedMotion:'no-preference'});
    await page.clock.setFixedTime(new Date('2027-01-08T00:00:00+05:00'));
    await page.evaluate(()=>handleRealTimeEvent({type:'NEW_NOTIFICATION',data:{id:'demo-after-season',read:false,type:'MENTION'}},'destination:/user/queue/notifications\n\n'));
    assert.equal(await page.locator('#sakura-tree').isVisible(),true);
    assert.equal(await page.locator('#sakura-tree').evaluate(e=>e.classList.contains('sakura-notice')),false);
    await page.evaluate(()=>setTheme('dark'));
    assert.equal(await page.locator('#sakura-tree').isVisible(),false);
    assert.equal(await page.locator('.hero-3d-scene').isVisible(),true);
    assert.deepEqual(f.errors,[]);
  }finally{await f.context.close();}
 });
 if(apk)await check('Sakura Android low RAM uses static tree even when animation preferred',async()=>{
  const f=await setup(true,'low');const {page}=f;const requested=[];
  page.on('request',r=>{if(r.url().includes('/app/sakura/scene.js'))requested.push(r.url());});
  try{
   await f.login();await f.ready();await page.evaluate(()=>setTheme('sakura'));
   await page.locator('#hero-mini-dock [data-action=toggle-hero]').first().click();await page.locator('#sakura-tree').waitFor();
   await page.emulateMedia({reducedMotion:'no-preference'});
   assert.equal(await page.evaluate(()=>Mobile.lite),true);
   await page.waitForTimeout(400);assert.equal(requested.length,0);
   await page.locator('#sakura-tree').click();await page.locator('#sakura-summary').waitFor();
   assert.equal(await page.locator('#sakura-mine-total').innerText(),'2');
   assert.deepEqual(f.errors,[]);
  }finally{await f.context.close();}
 });
 await check('Sakura no archived or foreign data and unknown workspace stats',async()=>{
  const f=await setup(true);const {page}=f;
  try{
   await f.login();await f.ready();await page.evaluate(()=>setTheme('sakura'));
   await page.locator('#hero-mini-dock [data-action=toggle-hero]').first().click();await page.locator('#sakura-tree').click();
   assert.equal(await page.locator('#sakura-mine-total').innerText(),'2');
   await page.evaluate(()=>{closeSheet();boardSnapshot=null;updateSakuraProgress();});await page.locator('#sakura-tree').click();
   assert.equal(await page.locator('#sakura-mine-total').innerText(),'—');
   assert.equal(await page.locator('#sakura-summary [data-action=sakura-focus-task]').count(),0);
   assert.deepEqual(f.errors,[]);
  }finally{await f.context.close();}
 });
} finally{await browser.close();server.close();}
if(failed)process.exitCode=1;
