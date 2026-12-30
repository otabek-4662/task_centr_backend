// Isolated QA fixture; no live server or account. CHROME=/usr/bin/chromium.
import assert from 'node:assert/strict';
import { once } from 'node:events';
import { createServer } from 'node:http';
import { readFile, realpath } from 'node:fs/promises';
import { extname, join, sep } from 'node:path';
import { chromium } from 'playwright';
import { mockBackend } from './fixtures/mobile-api.mjs';
const root=await realpath('www-qa'),types={'.html':'text/html','.js':'text/javascript','.css':'text/css','.json':'application/json','.woff2':'font/woff2','.webp':'image/webp','.png':'image/png','.svg':'image/svg+xml'};
const server=createServer(async(req,res)=>{try{const p=new URL(req.url,'http://127.0.0.1').pathname;const f=await realpath(join(root,decodeURIComponent(p),p.endsWith('/')?'index.html':''));if(!f.startsWith(root+sep))throw Error();res.writeHead(200,{'Content-Type':types[extname(f)]||'application/octet-stream'});res.end(await readFile(f));}catch{res.writeHead(404).end()}});
server.listen(0,'127.0.0.1');await once(server,'listening');const origin='http://127.0.0.1:'+server.address().port;
const browser=await chromium.launch({executablePath:process.env.CHROME||undefined,args:['--no-sandbox']});
function gate(){let done;const promise=new Promise(resolve=>done=resolve);return {promise,done};}
async function openBoard(){
 const context=await browser.newContext({viewport:{width:393,height:851},isMobile:true,hasTouch:true,deviceScaleFactor:2,reducedMotion:'reduce',serviceWorkers:'block',locale:'uz-UZ'});
 await mockBackend(context,origin); const page=await context.newPage();page.setDefaultTimeout(12000);
 await page.goto(origin+'/#login');await page.locator('#login-username').fill('sinov');await page.locator('#login-password').fill('Sinov2026');await page.locator('#btn-auth-submit').tap();
 await page.locator('.list[data-col="w1-todo"]').waitFor();await page.locator('#loader').waitFor({state:'hidden'});await page.locator('#live-indicator.connected').waitFor({state:'attached'});
 return {context,page};
}
const wrap=data=>({success:true,data});
let failures=0;
async function check(name,fn){try{await fn();console.log('PASS',name)}catch(e){failures++;console.error('FAIL',name,e.message)}}
try{
 await check('summary, sprint and feed appear independently while columns are slow; stale workspace guarded',async()=>{
 const {context,page}=await openBoard();
 const cols=gate(),velocity=gate(),activities=gate(),old=gate(), requests=[];
 try{
  await page.route('**/api/workspaces/*/reports/summary',async route=>{requests.push('summary');const path=new URL(route.request().url()).pathname; await route.fulfill({json:wrap({totalTasks:path.includes('w2')?22:7,doneTasks:2,todoTasks:3,inProgressTasks:path.includes('w2')?17:2,completionPercentage:29,workload:[]})})});
  await page.route('**/api/workspaces/*/columns',async route=>{requests.push('columns');await cols.promise;await route.fulfill({status:503,json:{message:'fixture unavailable'}})});
  await page.route('**/api/workspaces/*/sprints/velocity',async route=>{requests.push('velocity');await velocity.promise;await route.fulfill({json:wrap({sprints:[{sprintName:'Fixture Sprint',completedStoryPoints:4}]})})});
  await page.route('**/api/workspaces/*/activities?*',async route=>{requests.push('activity');await activities.promise;await route.fulfill({json:wrap({content:[{userFullName:'Fixture Activity',actionType:'CHANGE'}]})})});
  await page.locator('.tab-btn[data-tab="stats"]').tap();
  await page.locator('#stats-container .stats-grid .stat-num').first().filter({hasText:/^7$/}).waitFor({timeout:3000});
  assert.match(await page.locator('#stats-container').innerText(),/Jamoa a’zolari samaradorligi/);
  assert.ok(requests.includes('columns')&&requests.includes('velocity')&&requests.includes('activity'));
  velocity.done();await page.getByText('Fixture Sprint',{exact:true}).waitFor({timeout:3000});
  activities.done();await page.getByText('Fixture Activity',{exact:true}).waitFor({timeout:3000});
  cols.done();await page.waitForFunction(()=>document.querySelector('#stats-container').innerText.includes('Qisman ma’lumot'));
  assert.equal(await page.locator('#stats-container .stats-grid .stat-num').first().innerText(),'7');
  // A second workspace supersedes an in-flight old summary.
  await page.route('**/api/workspaces/w1/reports/summary',async route=>{await old.promise;await route.fulfill({json:wrap({totalTasks:99,doneTasks:99,todoTasks:0,inProgressTasks:0,completionPercentage:100,workload:[]})})});
  await page.evaluate(()=>void window.loadStats());
  await page.evaluate(()=>{allWorkspaces.push({id:'w2',title:'Other'});const s=document.getElementById('stats-ws');s.add(new Option('Other','w2'));s.value='w2';void window.loadStats()});
  await page.locator('#stats-container .stats-grid .stat-num').first().filter({hasText:/^22$/}).waitFor({timeout:3000});
  old.done();await page.waitForTimeout(250);
  assert.equal(await page.locator('#stats-container .stats-grid .stat-num').first().innerText(),'22');
 }finally{cols.done();velocity.done();activities.done();old.done();await context.close()}
 });
 await check('Kanban reuses unchanged card DOM, preserves composer and sortable, updates move/order/filter',async()=>{
 const {context,page}=await openBoard();
 try{
 const result=await page.evaluate(()=>{
   const board=document.getElementById('board-container');
   const list=board.querySelector('.list[data-col="w1-todo"]');
   const old=board.querySelector('.card[data-id="first"]');
   const input=list.closest('.col').querySelector('.composer-input');input.value='Saqlanadigan matn';
   const task=tasksData.find(t=>t.id==='first');
   tasksData.push({...task,id:'second',publicId:'CH-2',title:'Ikkinchi',lexoRank:'b'});
   renderBoard();
   const retained=board.querySelector('.card[data-id="first"]')===old, composer=board.querySelector('.composer-input')===input && input.value==='Saqlanadigan matn', listKept=board.querySelector('.list[data-col="w1-todo"]')===list;
   const second=board.querySelector('.card[data-id="second"]');
   task.title='Yangilandi';renderBoard();
   const changed=board.querySelector('.card[data-id="first"]')?.querySelector('.card-title')?.textContent==='Yangilandi';
   const secondKept=board.querySelector('.card[data-id="second"]')===second;
   const moved=tasksData.find(t=>t.id==='second');moved.columnId='w1-done';renderBoard();
   const movedCorrect=board.querySelector('.list[data-col="w1-done"] .card[data-id="second"]')!==null;
   tasksData=tasksData.filter(t=>t.id!=='second');renderBoard();
   const removed=!board.querySelector('.card[data-id="second"]');
   document.getElementById('search-input').value='notfound';applyFilters();
   const filtered=board.querySelector('.card[data-id="first"]').style.display==='none';
   return {retained,composer,listKept,changed,secondKept,movedCorrect,removed,filtered};
 });
 for(const [key,value]of Object.entries(result))assert.equal(value,true,key);
 }finally{await context.close()}
 });
}finally{await browser.close();server.close()}
if(failures)process.exitCode=1;
