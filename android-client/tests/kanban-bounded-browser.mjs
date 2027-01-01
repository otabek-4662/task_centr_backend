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
const apk=process.env.MODE!=='WEB'; const root=await realpath(apk?(process.env.APK_PUBLIC||'www-qa'):(process.env.WEB_STATIC||'src/main/resources/static'));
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
const user={id:'u1',name:'sinov',fullName:'Sinovchi',role:'USER'};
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
 if(process.env.CASES&&!new RegExp(process.env.CASES).test(name))return;
  try { await fn(); console.log('PASS',name); }
  catch(e){ failed++; console.error('FAIL',name,e.message); }
}
async function setup(mobile,reducedMotion='reduce'){
  const context=await browser.newContext({viewport:mobile?{width:393,height:851}:{width:1440,height:900},
    isMobile:mobile,hasTouch:mobile,reducedMotion,serviceWorkers:'block',locale:'uz-UZ'});
  const tasks=[task('one','Birinchi'),task('two','Ikkinchi')], routes=[], calls=[], errors=[];let broker;
  let signedIn=false;
  await context.route('**/*',async route=>{
    const req=route.request(), url=new URL(req.url());
    if(url.origin!==origin){
      if(url.hostname==='cdn.jsdelivr.net' && url.pathname==='/npm/sortablejs@1.15.2/Sortable.min.js')
        return route.fulfill({body:sortable,contentType:'text/javascript'});
      if(url.hostname==='fonts.googleapis.com')return route.fulfill({body:'',contentType:'text/css'});
      if(url.hostname==='fonts.gstatic.com')return route.abort();
      return route.abort('blockedbyclient');
    }
    if(apk && process.env.APK_MOCK_BRIDGE==='1' && url.pathname==='/app/mobile.js') return route.fulfill({contentType:'text/javascript',body:`window.Mobile={origin:location.origin,lite:true,awake:true,prepare:async()=>{window.browserSession={available:()=>false,save:async s=>s.token,resume:async()=>{throw Error('AUTH')},purge:()=>{},logout:async()=>{}}},attach:async()=>{},request:(p,o)=>fetch(p,o),socket:()=>new WebSocket(location.origin.replace('http','ws')+'/ws'),open:()=>{},haptic:()=>{},back:()=>{},files:{}};`});
    if(!url.pathname.startsWith('/api/')) return route.continue();
    const p=url.pathname,method=req.method();
    calls.push({path:p,method,body:req.postDataJSON(),url:req.url()});
    const ok=data=>route.fulfill({json:wrap(data)});
    const err=()=>route.fulfill({status:503,json:{message:'Fixture vaqtincha ishlamayapti'}});
    if(p==='/api/v2/auth/login'&&method==='POST'){signedIn=true;return ok({session});}
    if(p==='/api/auth/browser/bind'&&method==='POST'){assert.equal(req.postDataJSON()?.token,fixtureToken);return ok({token:fixtureToken});}
    if(p==='/api/auth/browser/resume'&&method==='POST')return ok({token:fixtureToken});
    if(!signedIn||req.headers().authorization!=='Bearer '+fixtureToken){errors.push('Unexpected auth '+method+' '+p);return route.fulfill({status:401,json:{}});}
    const entry=routes.find(r=>r.match(p,method));
    if(entry)return entry.run({route,ok,err,p});
    if(p==='/api/me')return ok(user);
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
    if(/^\/api\/tasks\/[^/]+\/(checklists|subtasks|worklogs|attachments)$/.test(p))return ok([]);
    if(/^\/api\/tasks\/[^/]+\/(comments|activities)$/.test(p))return ok(pageOf([]));
    if(/^\/api\/tasks\/[^/]+\/dependencies$/.test(p))return ok({blocking:[],blockedBy:[]});
    errors.push('Unknown API '+method+' '+p);return route.fulfill({status:500,json:{message:'Unexpected fixture route'}});
  });
  await context.routeWebSocket(/.*/,socket=>{broker=socket;
    if(socket.url()!==origin.replace('http:','ws:')+'/ws'){errors.push('Unexpected WS');return socket.close();}
    socket.onMessage(frame=>{if(frame.startsWith('CONNECT\n'))socket.send('CONNECTED\nversion:1.2\nheart-beat:0,0\n\n\0');});
  });
  const page=await context.newPage();page.setDefaultTimeout(12000);
  page.on('pageerror',error=>errors.push('Page error: '+error.message));
  async function login(){
    await page.goto(origin+(apk?'/#login':'/app/#login'));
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
  return{context,page,tasks,routes,calls,errors,login,ready,tab,finish,send:(ev)=>broker.send('MESSAGE\ndestination:/topic/workspace/'+ev.workspaceId+'\n\n'+JSON.stringify(ev)+'\0')};
}
const mode=(apk?'APK':'WEB')
const repro=async(name,fn,motion='reduce')=>check(mode+' '+name,async()=>{
 const f=await setup(true,motion);
 try { await f.login();await f.ready();await f.page.waitForFunction(()=>document.querySelector('#f-assignee-picker [data-id="u1"]'));await fn(f);assert.deepEqual(f.errors,[]);}
 finally {await f.context.close().catch(()=>{});}
});
const wait=async(predicate,label)=>{for(let i=0;i<120;i++){if(predicate())return;await delay(50);}throw Error('Timed out '+label);};
const boardCols=p=>p.evaluate(()=>[...document.querySelectorAll('#board-container .list[data-col]')].map(e=>e.dataset.col));
try {
 if(apk)await (await import('./mobile-board.mjs')).mobileBoard({repro,task,delay});
 await repro('large board mounts a bounded page and search includes off-page task',async f=>{
   f.tasks.splice(0,f.tasks.length,...Array.from({length:500},(_,i)=>({...task('large-'+i,'Large fixture '+i),lexoRank:i.toString(36).padStart(10,'0')})));
   await f.page.evaluate(()=>window.refreshCurrentBoard());
   await f.page.waitForFunction(()=>tasksData.length===500);
   await delay(100);
   assert.ok(await f.page.locator('.list[data-col="w1-todo"] .card').count()<=100);
   const next=f.page.locator('.list[data-col="w1-todo"] .board-more button').last();await next.click();
   assert.equal(await f.page.locator('.list[data-col="w1-todo"] .card[data-id="large-100"]').count(),1);
   assert.ok(await f.page.locator('.list[data-col="w1-todo"] .card').count()<=100);
   await f.page.evaluate(()=>{document.getElementById('search-input').value='Large fixture 499';window.applyFilters();});
   assert.ok(await f.page.locator('.card[data-id="large-499"]').isVisible());
   assert.ok(await f.page.locator('.list[data-col="w1-todo"] .card').count()<=100);
 });

 await repro('Pixel empty column allows a horizontal touch swipe',async f=>{
   await f.page.evaluate(()=>setTheme('pixel'));
   f.tasks.length=0;
   await f.page.evaluate(()=>refreshCurrentBoard());
   await f.page.waitForFunction(()=>tasksData.length===0 && document.querySelector('#board-container .empty-placeholder'));
   const client=await f.context.newCDPSession(f.page);
   await client.send('Emulation.setCPUThrottlingRate',{rate:4});
   const box=await f.page.locator('#board-container .list').first().boundingBox();
   const x=Math.min(box.x+box.width-12,365),y=box.y+box.height/2;
   await client.send('Input.dispatchTouchEvent',{type:'touchStart',touchPoints:[{x,y}]});
   for(let i=1;i<=12;i++){
     await client.send('Input.dispatchTouchEvent',{type:'touchMove',touchPoints:[{x:x-i*22,y}]});
     await delay(17);
   }
   await client.send('Input.dispatchTouchEvent',{type:'touchEnd',touchPoints:[]});
   await delay(600);
   const left=await f.page.locator('#board-container').evaluate(el=>el.scrollLeft);
   console.log('EVIDENCE Pixel swipe scrollLeft',left);
   assert.ok(left>100,'horizontal swipe inside empty list was swallowed');
 },'no-preference');
 if (apk) await repro('Compact Pixel keeps the first card and quick save reachable at 320px', async f => {
   const {page} = f;
   await page.setViewportSize({width:320,height:568});
   await page.evaluate(() => setTheme('pixel'));
   await page.locator('#app-shell.compact-pixel-board').waitFor();
   for (const selector of ['.card[data-id="one"] .card-title', '.pixel-quick-submit']) {
     const reachable = await page.locator(selector).first().evaluate(el => {
       const rect = el.getBoundingClientRect();
       return el.contains(document.elementFromPoint(rect.x + rect.width / 2, rect.y + rect.height / 2));
     });
     assert.equal(reachable, true, selector);
   }
   await page.locator('.pixel-column-rail [data-column="w1-done"]').tap();
   await page.waitForFunction(() => document.querySelector('.pixel-column-rail [aria-current="true"]')?.dataset.column === 'w1-done');
   await page.locator('#ws').selectOption('w2');
   await page.locator('.list[data-col="w2-todo"]').waitFor();
   assert.equal(await page.locator('.pixel-column-rail [aria-current="true"]').getAttribute('data-column'), 'w2-todo');
 });

 await repro('repeat tap on selected tab does not restart its data load',async f=>{
   let reads=0;
   f.routes.unshift({match:(p,m)=>p==='/api/users/me/tasks'&&m==='GET',run:async({ok})=>{reads++;return ok(pageOf([]));}});
   await f.tab('mytasks');
   await f.page.locator('#mytasks-container .empty-placeholder').waitFor();
   await f.tab('mytasks');
   await delay(250);
   assert.equal(reads,1,'active tab tap restarted data loading');
 },'no-preference');
 await repro('mobile tab reveal is short and honors reduced motion',async f=>{
   f.routes.unshift({match:(p,m)=>p==='/api/users/me/tasks'&&m==='GET',run:async({ok})=>ok(pageOf([]))});
   await f.tab('mytasks');
   const target=f.page.locator('#tab-mytasks');
   const state=await target.evaluate(el=>({name:getComputedStyle(el).animationName,duration:parseFloat(getComputedStyle(el).animationDuration)}));
   assert.notEqual(state.name,'none','no mobile tab transition');
   assert.ok(state.duration>0 && state.duration<=.2,'mobile transition must be short');
   await f.page.emulateMedia({reducedMotion:'reduce'});
   assert.ok(await target.evaluate(el=>getComputedStyle(el).animationName==='none'||parseFloat(getComputedStyle(el).animationDuration)<=.001));
 },'no-preference');
} finally {
 await browser.close();server.close();
}
if(failed)process.exitCode=1;
