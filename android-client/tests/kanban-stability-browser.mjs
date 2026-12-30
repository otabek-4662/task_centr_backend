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
  try { await fn(); console.log('PASS',name); }
  catch(e){ failed++; console.error('FAIL',name,e.message); }
}
async function setup(mobile){
  const context=await browser.newContext({viewport:mobile?{width:393,height:851}:{width:1440,height:900},
    isMobile:mobile,hasTouch:mobile,reducedMotion:'reduce',serviceWorkers:'block',locale:'uz-UZ'});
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
const repro=async(name,fn)=>check(mode+' '+name,async()=>{
 const f=await setup(true);
 try { await f.login();await f.ready();await f.page.waitForFunction(()=>document.querySelector('#f-assignee-picker [data-id="u1"]'));await fn(f);assert.deepEqual(f.errors,[]);}
 finally {await f.context.close().catch(()=>{});}
});
const wait=async(predicate,label)=>{for(let i=0;i<120;i++){if(predicate())return;await delay(50);}throw Error('Timed out '+label);};
const boardCols=p=>p.evaluate(()=>[...document.querySelectorAll('#board-container .list[data-col]')].map(e=>e.dataset.col));
try {
 await repro('column-create late completion never contaminates switched board',async f=>{
   const hold=gate();let posts=0;f.routes.unshift({match:(p,m)=>p==='/api/workspaces/w1/columns'&&m==='POST',run:async({ok})=>{posts++;await hold.promise;return ok({id:'w1-newcol',title:'Old workspace column',isDone:false,wipLimit:null});}});
   await f.page.evaluate(()=>window.promptAddColumn());await f.page.locator('#modal-col-title').fill('Old workspace column');await f.page.locator('#modal-col-save').click();
   await wait(()=>posts===1,'column request');
   await f.page.evaluate(()=>window.selectWorkspace('w2'));
   await f.page.waitForFunction(()=>document.querySelector('.list[data-col="w2-todo"]'));
   hold.release();await delay(250);
   console.log('EVIDENCE column cross workspace',await boardCols(f.page));
   assert.deepEqual(await boardCols(f.page),['w2-todo','w2-done']);
 });
 await repro('column-add double activation single POST',async f=>{
   const hold=gate();let posts=0;f.routes.unshift({match:(p,m)=>p==='/api/workspaces/w1/columns'&&m==='POST',run:async({ok})=>{const k=++posts;await hold.promise;return ok({id:'w1-newcol'+k,title:'Duplicate',isDone:false,wipLimit:null});}});
   await f.page.evaluate(()=>window.promptAddColumn());await f.page.locator('#modal-col-title').fill('Duplicate');
   await f.page.locator('#modal-col-save').click();await f.page.locator('#modal-col-save').evaluate(el=>el.click());
   await delay(250);hold.release();await f.page.waitForFunction(()=>document.querySelector('.list[data-col="w1-newcol1"]'));assert.equal(posts,1);
   console.log('EVIDENCE column duplicate POST',posts);
 });
 await repro('late PATCH never closes newer task sheet',async f=>{
   const hold=gate();let writes=0;f.routes.unshift({match:(p,m)=>p==='/api/workspaces/w1/tasks/one'&&m==='PATCH',run:async({ok})=>{writes++;await hold.promise;return ok({...f.tasks[0],title:'Saved old draft'});}});
   await f.page.evaluate(()=>window.openSheet('edit','one'));await f.page.locator('#f-title').fill('Saved old draft');
   await f.page.evaluate(()=>{void window.saveTask();});await wait(()=>writes===1,'save started');
   // Change sheet while a request is pending: same underlying UI entry point as card click.
   await f.page.evaluate(()=>window.openSheet('view','two'));await f.page.waitForFunction(()=>document.querySelector('#task-detail-view').style.display==='block');
   assert.equal(await f.page.evaluate(()=>currentTaskId),'two');
   hold.release();await delay(250);assert.equal(await f.page.evaluate(()=>currentTaskId),'two');assert.equal(await f.page.locator('#bottom-sheet').evaluate(el=>el.classList.contains('active')),true);
   console.log('EVIDENCE task B dismissed',writes);
 });
 await repro('older snapshot preserves newer WebSocket event',async f=>{
   const hold=gate();let reads=0;const snapshot=[{...col('w1'),tasks:structuredClone(f.tasks)},{...col('w1',true),tasks:[]}];
   f.routes.unshift({match:(p,m)=>p==='/api/workspaces/w1/columns'&&m==='GET',run:async({ok})=>{reads++;await hold.promise;return ok(snapshot);}});
   await f.page.evaluate(()=>{void window.refreshCurrentBoard()});await wait(()=>reads===1,'read started');
   f.send({type:'TASK_UPDATED',workspaceId:'w1',data:{...f.tasks[0],title:'Live after GET'}});
   await f.page.waitForFunction(()=>document.querySelector('.card[data-id="one"] .card-title')?.textContent==='Live after GET');
   hold.release();await delay(250);assert.equal(await f.page.locator('.card[data-id="one"] .card-title').innerText(),'Live after GET');
   console.log('EVIDENCE live title regressed to',await f.page.locator('.card[data-id="one"] .card-title').innerText());
 });
 await repro('task details lazy tab requests',async f=>{
  f.calls.length=0;await f.page.locator('#board-container .card[data-id="one"]').click();
  const detail=/^\/api\/(?:workspaces\/w1\/)?tasks\/one\/(checklists|subtasks|dependencies|worklogs|comments|attachments|activities)$/;
  await wait(()=>f.calls.some(c=>c.path==='/api/tasks/one/checklists'),'checklist');
  await delay(250);assert.equal(f.calls.filter(c=>detail.test(c.path)).length,1);
  await f.page.locator('.sub-tab[data-subtab="comments"]').click();
  await wait(()=>f.calls.some(c=>c.path==='/api/tasks/one/comments'),'comment');assert.equal(f.calls.filter(c=>detail.test(c.path)).length,2);
 });
 await repro('sorted drag does not issue ambiguous same-column reorder',async f=>{
   f.tasks[0].priority='URGENT';f.tasks[0].lexoRank='z000000000';f.tasks[1].priority='LOW';f.tasks[1].lexoRank='1000000000';
   f.tasks.push({...task('mid','Mid'),priority:'MEDIUM',lexoRank:'m000000000'});
   f.routes.unshift({match:(p,m)=>p==='/api/workspaces/w1/tasks/mid/reorder'&&m==='PATCH',run:async({route,ok})=>ok({...f.tasks[2],...route.request().postDataJSON()})});
   await f.page.evaluate(()=>window.refreshCurrentBoard());
   await f.page.waitForFunction(()=>document.querySelector('.card[data-id=mid]'));
   await f.page.waitForFunction(()=>typeof Sortable!=='undefined'&&Sortable.get(document.querySelector('.list[data-col="w1-todo"]')));
   await f.page.evaluate(()=>cycleSortColumn('w1-todo'));
   await f.page.waitForFunction(()=>[...document.querySelectorAll('.list[data-col="w1-todo"] .card')].map(x=>x.dataset.id).join(',')==='one,mid,two');
   // Real Sortable.onEnd callback with DOM arrangement. Not a physical gesture.
   await f.page.evaluate(async()=>{const list=document.querySelector('.list[data-col="w1-todo"]'),item=list.querySelector('[data-id="mid"]'),s=Sortable.get(list);s.option('onStart')({item});await s.option('onEnd')({item,to:list,from:list});});
   const req=f.calls.find(x=>x.path==='/api/workspaces/w1/tasks/mid/reorder');
   assert.equal(req,undefined);
   console.log('EVIDENCE sorted reorder omitted');
 });
 await repro('cached archived cards never inflate active WIP',async f=>{
   const archived=[1,2,3,4].map(i=>({...task('arc'+i,'Archived '+i),isArchived:true}));
   f.routes.unshift({match:(p,m)=>p==='/api/workspaces/w1/tasks'&&m==='GET',run:async({ok})=>ok({...pageOf(archived),last:true})});
   await f.page.evaluate(()=>window.setFilter({dataset:{filter:'archived'}}));
   await f.page.waitForFunction(()=>document.querySelectorAll('.list[data-col="w1-todo"] .card[data-id^="arc"]').length===4);
   await f.page.evaluate(()=>window.setFilter({dataset:{filter:'all'}}));
   const count=await f.page.locator('.col:has(.list[data-col="w1-todo"]) .col-count').evaluate(x=>({text:x.textContent,bg:x.style.background,title:x.title}));
   console.log('EVIDENCE misleading WIP',JSON.stringify(count));assert.equal(count.text,'2/3');assert.equal(count.bg,'');assert.doesNotMatch(count.title,/WIP limitdan oshib/);
 });
 await repro('keyboard My Tasks opens in its actual workspace',async f=>{
   const foreign={...task('foreign','Foreign card','w2'),assignees:[user]};
   f.routes.unshift({match:(p,m)=>p==='/api/users/me/tasks'&&m==='GET',run:async({ok})=>ok(pageOf([foreign]))},
     {match:(p,m)=>p==='/api/tasks/foreign'&&m==='GET',run:async({ok})=>ok(foreign)});
   await f.page.evaluate(()=>window.switchTab('mytasks'));
   const card=f.page.locator('#mytasks-container .card[data-id="foreign"]');await card.waitFor();
   await card.focus();await card.press('Enter');
   await f.page.waitForFunction(()=>document.querySelector('#task-detail-view').style.display==='block');
   const state=await f.page.evaluate(()=>({ws:currentWsId,task:currentTaskId,foreignInBoard:tasksData.some(t=>t.id==='foreign')}));
   console.log('EVIDENCE keyboard foreign state',JSON.stringify(state));
   assert.deepEqual(state,{ws:'w2',task:'foreign',foreignInBoard:true});
 });
 await repro('three checklist events coalesce into bounded board refresh',async f=>{
   f.calls.length=0;
   for(let i=0;i<3;i++)f.send({type:'CHECKLIST_ITEM_UPDATED',workspaceId:'w1',data:{taskId:'one',id:'check-'+i,isCompleted:true}});
   const board=/^\/api\/workspaces\/w1\/(columns|members|labels|directions|sprints)$/;
   await delay(600);
   const count=f.calls.filter(c=>c.method==='GET'&&c.path==='/api/workspaces/w1/columns').length;
   assert.ok(count<=2,`too many board refreshes: ${count}`);
   assert.ok(f.calls.filter(c=>c.method==='GET'&&board.test(c.path)).length<=5);

 });
 await repro('completed sprint quick create rejected before mutation',async f=>{
   f.routes.unshift({match:(p,m)=>p==='/api/workspaces/w1/sprints'&&m==='GET',run:async({ok})=>ok([{id:'completed',name:'Finished Sprint',status:'COMPLETED'}])},
      {match:(p,m)=>p==='/api/workspaces/w1/tasks'&&m==='POST',run:async({route,ok})=>ok({...task('quick','New task'),...route.request().postDataJSON(),sprintId:null})},
      {match:(p,m)=>p==='/api/workspaces/w1/sprints/completed/tasks'&&m==='POST',run:async({route})=>route.fulfill({status:400,json:{message:'Completed sprint'}})});
   await f.page.evaluate(()=>window.refreshCurrentBoard());
   await f.page.waitForFunction(()=>document.querySelector('#board-sprint-select option[value="completed"]'));
   await f.page.evaluate(()=>{document.getElementById('board-sprint-select').value='completed';window.applyFilters();});
   const input=f.page.locator('.col:has(.list[data-col="w1-todo"]) .composer-input');
   await input.fill('New task');await input.press('Enter');
   await delay(250);
   assert.equal(f.calls.filter(c=>c.method==='POST'&&c.path.startsWith('/api/workspaces/w1')).length,0);
   assert.equal(await input.inputValue(),'New task');

 });
 await repro('title-only edit preserves concurrent remote priority',async f=>{
   const live={...f.tasks[0],priority:'LOW'};let body;
   f.routes.unshift({match:(p,m)=>p==='/api/workspaces/w1/tasks/one'&&m==='PATCH',run:async({route,ok})=>{body=route.request().postDataJSON();return ok({...live,...body});}});
   await f.page.evaluate(()=>window.openSheet('edit','one'));await f.page.locator('#f-title').fill('Only new title');
   f.send({type:'TASK_UPDATED',workspaceId:'w1',data:live});
   await f.page.waitForFunction(()=>document.querySelector('#board-container .card[data-id="one"]').dataset.prio==='LOW');
   assert.equal(await f.page.locator('#f-priority').inputValue(),'HIGH');
   await f.page.evaluate(()=>window.saveTask());
   assert.equal(Object.hasOwn(body,'priority'),false);assert.equal(body.title,'Only new title');
   await f.page.waitForFunction(()=>document.querySelector('#board-container .card[data-id="one"]').dataset.prio==='LOW');
   console.log('EVIDENCE dirty PATCH',JSON.stringify(body));
 });
 await repro('title-only edit preserves assignee absent from member picker',async f=>{
   const former={id:'old',name:'former',fullName:'Former member'};
   f.tasks[0].assignees=[user,former];let body;
   f.routes.unshift({match:(p,m)=>p==='/api/workspaces/w1/tasks/one'&&m==='PATCH',run:async({route,ok})=>{body=route.request().postDataJSON();return ok({...f.tasks[0],...body,assignees:(body.assigneeIds||['u1','old']).map(id=>id==='u1'?user:former)});}});
   await f.page.evaluate(()=>window.refreshCurrentBoard());
   await f.page.waitForFunction(()=>document.querySelector('.list[data-col="w1-todo"] .card[data-id="one"] .avatar-stack').children.length===2);
   await delay(100);
   await f.page.evaluate(()=>window.openSheet('edit','one'));
   await f.page.locator('#f-title').fill('New title only');
   
   await f.page.evaluate(()=>window.saveTask());
   assert.equal(Object.hasOwn(body,'assigneeIds'),false);
   console.log('EVIDENCE prior assignees u1,old -> PATCH assigneeIds',JSON.stringify(body.assigneeIds));
 });
} finally {
 await browser.close();server.close();
}
if(failed)process.exitCode=1;
