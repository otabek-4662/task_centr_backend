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
const root = await realpath('src/main/resources/static');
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
  try { await fn(); console.log('PASS',name); }
  catch(e){ failed++; console.error('FAIL',name,e.message); }
}
async function setup(mobile){
  const context=await browser.newContext({viewport:mobile?{width:393,height:851}:{width:1440,height:900},
    isMobile:mobile,hasTouch:mobile,reducedMotion:'reduce',serviceWorkers:'block',locale:'uz-UZ'});
  const tasks=[task('one','Birinchi'),task('two','Ikkinchi')], routes=[], calls=[], errors=[];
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
    if(!url.pathname.startsWith('/api/')) return route.continue();
    const p=url.pathname,method=req.method();
    calls.push({path:p,method});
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
    if(/^\/api\/tasks\/(one|two)\/(checklists|subtasks|worklogs|attachments)$/.test(p))return ok([]);
    if(/^\/api\/tasks\/(one|two)\/(comments|activities)$/.test(p))return ok(pageOf([]));
    if(/^\/api\/tasks\/(one|two)\/dependencies$/.test(p))return ok({blocking:[],blockedBy:[]});
    errors.push('Unknown API '+method+' '+p);return route.fulfill({status:500,json:{message:'Unexpected fixture route'}});
  });
  await context.routeWebSocket(/.*/,socket=>{
    if(socket.url()!==origin.replace('http:','ws:')+'/ws'){errors.push('Unexpected WS');return socket.close();}
    socket.onMessage(frame=>{if(frame.startsWith('CONNECT\n'))socket.send('CONNECTED\nversion:1.2\nheart-beat:0,0\n\n\0');});
  });
  const page=await context.newPage();page.setDefaultTimeout(12000);
  page.on('pageerror',error=>errors.push('Page error: '+error.message));
  async function login(){
    await page.goto(origin+'/app/#login');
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
  return{context,page,tasks,routes,calls,errors,login,ready,tab,finish};
}
try {
 for(const mobile of [true,false]){
  const label=mobile?'393x851 mobile':'1440x900 desktop';
  await check(label+' statistics independent slots, stale workspace, recovery',async()=>{
   const f=await setup(mobile);const {page,routes}=f;
   const columns=gate(), velocity=gate(), activity=gate(), old=gate();
   try {
    await f.login();await f.ready();
    routes.push({match:p=>p==='/api/workspaces/w1/columns',run:async({err})=>{await columns.promise;return err();}},
      {match:p=>p.endsWith('/sprints/velocity'),run:async({ok})=>{await velocity.promise;return ok({sprints:[{sprintName:'Fixture Sprint',completedStoryPoints:4}]});}},
      {match:p=>p.endsWith('/activities')&&p.startsWith('/api/workspaces/'),run:async({ok})=>{await activity.promise;return ok(pageOf([{userFullName:'Fixture Activity',actionType:'CHANGE'}]));}});
    await f.tab('stats');
    await page.locator('#stats-container .stats-grid .stat-num').first().filter({hasText:/^7$/}).waitFor({timeout:2500});
    assert.match(await page.locator('#stats-container').innerText(),/Jamoa a’zolari samaradorligi/);
    velocity.release();await page.getByText('Fixture Sprint',{exact:true}).waitFor({timeout:2500});
    activity.release();await page.getByText('Fixture Activity',{exact:true}).waitFor({timeout:2500});
    columns.release();
    await page.waitForFunction(()=>document.querySelector('#stats-container').textContent.includes('Qisman ma’lumot'));
    assert.equal(await page.locator('#stats-container .stat-num').first().innerText(),'7');
    // Recover just the failed columns section.
    routes.shift();
    await page.getByRole('button',{name:'Qayta urinish',exact:true}).first().click();
    await page.getByText('Ustunlar bo‘yicha yuklama va WIP holati',{exact:true}).waitFor();
    routes.unshift({match:p=>p==='/api/workspaces/w1/reports/summary',run:async({ok})=>{await old.promise;return ok(summary(99));}});
    await page.evaluate(()=>void window.loadStats());
    await page.locator('#stats-ws').selectOption('w2');
    await page.locator('#stats-container .stat-num').first().filter({hasText:/^22$/}).waitFor();
    old.release();await delay(100);
    assert.equal(await page.locator('#stats-container .stat-num').first().innerText(),'22');
    await f.finish();
   }finally{columns.release();velocity.release();activity.release();old.release();await f.context.close();}
  });
  await check(label+' Kanban retains unchanged nodes, input and drag listener',async()=>{
   const f=await setup(mobile);const {page,tasks}=f;
   try{
    await f.login();await f.ready();
    await page.waitForFunction(()=>!!window.Sortable?.get(document.querySelector('.list[data-col="w1-todo"]')));
    await page.locator('.col:has(.list[data-col="w1-todo"]) .composer-input').fill('Saqlanadigan matn');
    await page.locator('.col:has(.list[data-col="w1-todo"]) .composer-input').dispatchEvent('keydown',{key:'Enter',isComposing:true,bubbles:true});
    await delay(80);
    assert.equal(f.calls.filter(x=>x.method==='POST'&&x.path==='/api/workspaces/w1/tasks').length,0,'composing Enter must not submit');

    await page.evaluate(()=>{
     const list=document.querySelector('.list[data-col="w1-todo"]');
     window.fixtureNodes={list,input:list.closest('.col').querySelector('.composer-input'),
       card:list.querySelector('.card[data-id="one"]'),unchanged:list.querySelector('.card[data-id="two"]'),sortable:window.Sortable.get(list)};
    });
    tasks[0].title='Yangilandi';
    const start=await page.evaluate(()=>performance.now());
    await page.evaluate(()=>void window.refreshCurrentBoard());
    await page.locator('.card[data-id="one"] .card-title').filter({hasText:'Yangilandi'}).waitFor();
    const actual=await page.evaluate(start=>{
      const list=document.querySelector('.list[data-col="w1-todo"]'),old=window.fixtureNodes;
      return{list:list===old.list,unchanged:list.querySelector('.card[data-id="two"]')===old.unchanged,
      updated:list.querySelector('.card[data-id="one"]')!==old.card,composer:list.closest('.col').querySelector('.composer-input')===old.input,
      draft:old.input.value,sortable:window.Sortable.get(list)===old.sortable,count:list.closest('.col').querySelector('.col-count').textContent,elapsed:Math.round(performance.now()-start)}
    },start);
    for(const key of ['list','unchanged','updated','composer','sortable'])assert.equal(actual[key],true,key);
    assert.equal(actual.draft,'Saqlanadigan matn');assert.equal(actual.count,'2/3');
    console.log('KANBAN',label,'update through UI',actual.elapsed,'ms');
    await f.finish();
   }finally{await f.context.close();}
  });
 }
 await check('metadata failure must not expose unsafe edit; retry restores all selections',async()=>{
   const f=await setup(true);const {page,routes,calls}=f;
   try{
    routes.push({match:p=>p==='/api/workspaces/w1/members',run:({err})=>err()});
    await f.login();await f.ready();
    await page.evaluate(()=>void window.openSheet('edit','one'));
    await delay(100);
    assert.equal(await page.locator('#task-form-view').isVisible(),false,'metadata 503 must block editing');
    assert.equal(calls.filter(x=>x.method==='PATCH').length,0);
    routes.shift();
    routes.push({match:p=>p==='/api/workspaces/w1/sprints',run:({ok})=>ok([{id:'sprint1',name:'Sprint',status:'COMPLETED'}])});
    let savedPayload;
    routes.push({match:(p,m)=>p==='/api/workspaces/w1/tasks/one'&&m==='PATCH',run:({route,ok})=>{
      savedPayload=route.request().postDataJSON();
      return ok({...f.tasks[0],title:savedPayload.title});
    }});
    await page.locator('#board-metadata-retry').click();
    await page.waitForFunction(()=>document.querySelector('#f-assignee-picker .member-avatar')?.dataset.id==='u1');
    await page.evaluate(()=>void window.openSheet('edit','one'));
    await page.locator('#f-title').waitFor();
    assert.equal(await page.locator('#f-assignee-picker .member-avatar.active').count(),1);
    assert.equal(await page.locator('#f-direction-picker .tag-choice.active').count(),1);
    assert.equal(await page.locator('#f-label-picker .tag-choice.active').count(),1);
    assert.equal(await page.locator('#f-sprint').inputValue(),'sprint1');
    await page.locator('#f-title').fill('Yangilangan nom');
    await page.evaluate(()=>window.saveTask());
    assert.equal(savedPayload.title,'Yangilangan nom');
    assert.equal(Object.hasOwn(savedPayload,'assigneeIds'),false);
    assert.equal(Object.hasOwn(savedPayload,'directionIds'),false);
    assert.equal(Object.hasOwn(savedPayload,'labelIds'),false);
    assert.equal(await page.evaluate(()=>tasksData.find(t=>t.id==='one').assignees[0].id),'u1');
    assert.equal(await page.evaluate(()=>tasksData.find(t=>t.id==='one').directions[0].id),'dir1');
    assert.equal(await page.evaluate(()=>tasksData.find(t=>t.id==='one').labels[0].id),'label1');
    assert.equal(calls.filter(x=>x.method==='DELETE'&&x.path.includes('/sprints/')).length,0);
    await f.finish();
   }finally{await f.context.close();}
 });
 await check('metadata slower than columns: board visible, safe form gate, retry and preserve draft',async()=>{
   const f=await setup(true);const {page,routes,calls}=f;
   const memberGate=gate(), refreshGate=gate();
   try{
    routes.push({match:p=>p==='/api/workspaces/w1/members',run:async({ok})=>{await memberGate.promise;return ok([user]);}});
    await f.login();await f.ready(2500);
    await page.evaluate(()=>void window.openSheet('edit','one'));
    assert.equal(await page.locator('#task-form-view').isVisible(),false,'editing must wait for safe metadata');
    assert.equal(calls.filter(x=>x.method==='PATCH').length,0);
    memberGate.release();
    await page.waitForFunction(()=>document.querySelector('#f-assignee-picker .member-avatar')?.dataset.id==='u1');
    await page.evaluate(()=>void window.openSheet('edit','one'));
    await page.locator('#f-title').fill('Qo’lda yozilgan matn');
    assert.equal(await page.locator('#f-assignee-picker .member-avatar.active').count(),1);
    assert.equal(await page.locator('#f-sprint').inputValue(),'sprint1');
    routes.unshift({match:p=>p==='/api/workspaces/w1/members',run:async({ok})=>{await refreshGate.promise;return ok([user]);}});
    await page.evaluate(()=>void window.refreshCurrentBoard());
    await page.waitForFunction(()=>document.querySelector('#board-container .card[data-id="one"]'));
    refreshGate.release();
    await delay(250);
    assert.equal(await page.locator('#f-title').inputValue(),'Qo’lda yozilgan matn');
    assert.equal(await page.locator('#f-assignee-picker .member-avatar.active').count(),1);
    assert.equal(await page.locator('#f-sprint').inputValue(),'sprint1');
    await f.finish();
   }finally{memberGate.release();refreshGate.release();await f.context.close();}
 });
}finally{await browser.close();server.close();}
if(failed)process.exitCode=1;
