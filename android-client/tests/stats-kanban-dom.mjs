// Optional deterministic DOM fallback when Chromium is unavailable.
// TEST_DOM_MODULE=/absolute/path/node_modules/jsdom/lib/api.js node tests/stats-kanban-dom.mjs
import assert from 'node:assert/strict';
import vm from 'node:vm';
import fs from 'node:fs';
import {pathToFileURL} from 'node:url';
const {JSDOM}=await import(pathToFileURL(process.env.TEST_DOM_MODULE));
const source=fs.readFileSync('www-qa/app/app.js','utf8');
const section=(start,end)=>source.slice(source.indexOf(start),source.indexOf(end,source.indexOf(start)+start.length));
const gate=()=>{let done;const promise=new Promise(r=>done=r);return {promise,done}};
const tick=()=>new Promise(r=>setTimeout(r,0));
let failures=0;
async function check(name,fn){try{await fn();console.log('PASS',name)}catch(e){failures++;console.error('FAIL',name,e.message)}}
await check('statistics summary/load/error/workspace isolation',async()=>{
 const dom=new JSDOM('<select id="stats-ws"><option>w1</option><option>w2</option></select><div id="stats-container"></div>');
 const gates=[gate(),gate(),gate(),gate()];
 const window=dom.window, document=window.document;
 const workspaces=[{id:'w1'},{id:'w2'}];
 const summary=totalTasks=>({data:{totalTasks,doneTasks:2,todoTasks:3,inProgressTasks:totalTasks-5,completionPercentage:29,workload:[]}});
 let revision=0,old=false;
 const env={window,document,currentWsId:'w1',allWorkspaces:workspaces,currentTab:'stats',guardAction:(_,fn)=>fn,latestRead:()=>{const rev=++revision;return()=>revision===rev},getColColor:()=> '#fff',getInitials:()=> 'F',escapeHtmlText:String,openMobileWorkspaces:async()=>{},endpoints:{columns:ws=>'/columns/'+ws},api:path=>{
   if(path.includes('summary'))return old&&path.includes('w1')?gates[3].promise:Promise.resolve(summary(path.includes('w2')?22:7));
   if(path.includes('columns'))return gates[0].promise;
   if(path.includes('velocity'))return gates[1].promise;
   if(path.includes('activities'))return gates[2].promise;
 }};
 vm.createContext(env);vm.runInContext(section('function statsWorkspaceId()','// ===== Live Pomodoro'),env);env.loadStats=window.loadStats;
 try{
  const p=window.loadStats();await tick();
  assert.equal(document.querySelector('.stats-grid .stat-num')?.textContent,'7','summary must render while other calls are pending');
  gates[1].done({data:{sprints:[{sprintName:'Fixture Sprint',completedStoryPoints:4}]}});await tick();
  assert.match(document.querySelector('#stats-container').textContent,/Fixture Sprint/);
  gates[2].done({data:{content:[{userFullName:'Fixture Activity',actionType:'CHANGE'}]}});await tick();
  assert.match(document.querySelector('#stats-container').textContent,/Fixture Activity/);
  gates[0].done(null);await p;
  assert.match(document.querySelector('#stats-container').textContent,/Qisman ma’lumot/);
  assert.equal(document.querySelector('.stats-grid .stat-num')?.textContent,'7');
  old=true;const stale=window.loadStats();await tick();
  document.getElementById('stats-ws').value='w2';const fresh=window.loadStats();await fresh;
  assert.equal(document.querySelector('.stats-grid .stat-num')?.textContent,'22');
  gates[3].done(summary(99));await stale;
  assert.equal(document.querySelector('.stats-grid .stat-num')?.textContent,'22');
 }finally{gates.forEach(g=>g.done(null));dom.window.close()}
});
await check('Kanban unchanged nodes/composer and targeted card updates',async()=>{
 const dom=new JSDOM('<div id="board-container"></div><input id="search-input">');
 const {document}=dom.window;let drags=0;
 const fixture={id:'first',title:'First',publicId:'CH-1',columnId:'todo',priority:'HIGH',lexoRank:'a'};
 const env={window:dom.window,document,sessionEpoch:1,currentWsId:'w1',currentFilter:'all',currentUserId:'u1',searchQuery:'',selectedSprintFilter:'',selectedDirectionFilter:'',selectedLabelFilter:'',colsData:[{id:'todo',title:'Rejada'},{id:'done',title:'Bajarildi',isDone:true}],tasksData:[fixture],sortPrefs:{},updateHeroLiveStats(){},focusTimerLoadedOnce:true,loadActiveFocusTimer(){},getColColor:()=> '#abcd00',openColumnEditModal(){},shiftBoardColumn(){},cycleSortColumn(){},promptDeleteColumn(){},openSheet(){},quickAddTask(){},promptAddColumn(){},enableDragging(){drags++},getInitials:()=> 'F',applyFilters(){},setTimeout,clearTimeout};
 vm.createContext(env);
 vm.runInContext(section('const BOARD_PAGE_SIZE=','let changingColumnOrder')+'\n'+section('function eclipseColumnTone(','let archiveLoadVersion'),env);
 const render=env.renderBoard;
 render();
 const board=document.querySelector('#board-container'),list=board.querySelector('.list[data-col="todo"]'),first=board.querySelector('.card[data-id="first"]'),input=list.closest('.col').querySelector('input');input.value='draft';
 env.tasksData.push({...fixture,id:'second',title:'Second',lexoRank:'b'});render();
 assert.equal(board.querySelector('.card[data-id="first"]'),first,'unchanged card DOM identity');
 assert.equal(board.querySelector('.list[data-col="todo"]'),list,'unchanged list identity');
 assert.equal(board.querySelector('.composer-input'),input,'composer identity');assert.equal(input.value,'draft');
 assert.equal(drags,2,'unchanged lists must not recreate Sortable');
 const second=board.querySelector('.card[data-id="second"]');
 fixture.title='Changed';render();
 assert.equal(board.querySelector('.card[data-id="first"] .card-title').textContent,'Changed');
 assert.equal(board.querySelector('.card[data-id="second"]'),second);
 env.tasksData[1].columnId='done';render();assert.ok(board.querySelector('.list[data-col="done"] .card[data-id="second"]'));
 env.tasksData.splice(1,1);render();assert.equal(board.querySelector('.card[data-id="second"]'),null);
 // 50/500/2000 fixture: only the bounded visible page is mounted; one visible edit keeps all other nodes.
 for(const n of [50,500,2000]){
  env.tasksData=Array.from({length:n},(_,i)=>({...fixture,id:'f'+i,title:'Task '+i,lexoRank:String(i).padStart(5,'0')}));
  render();const before=[...board.querySelectorAll('.card')];env.tasksData[Math.floor(Math.min(n,100)/2)].title='Edited';
  const start=performance.now();render();const elapsed=performance.now()-start;const after=[...board.querySelectorAll('.card')];
  const visible=Math.min(n,100);assert.equal(after.length,visible);assert.equal(before.filter((card,i)=>card===after[i]).length,visible-1);
  console.log('KANBAN DOM',n,'mounts',visible,'preserved',visible-1,'elapsed jsdom ms',Math.round(elapsed));
 }
 dom.window.close();
});
if(failures)process.exitCode=1;
