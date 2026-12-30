import test from 'node:test';
import assert from 'node:assert/strict';
import fs from 'node:fs';
import vm from 'node:vm';
import {repairTaskUI,repairChatUI} from '../scripts/shared-ui-repair.mjs';
const source=fs.readFileSync(new URL('../upstream/app.js',import.meta.url),'utf8');
const mod=await import('../scripts/shared-ui-repair.mjs');
const patched=mod.repairAndroidReleaseUI?mod.repairAndroidReleaseUI(repairChatUI(repairTaskUI(source))):repairChatUI(repairTaskUI(source));
function section(s,a,b){return s.slice(s.indexOf(a),s.indexOf(b,s.indexOf(a)+a.length))}
function mockStats(ws){
 function node(){return {innerHTML:'',children:[],textContent:'',append(...n){this.children.push(...n)},replaceChildren(...n){this.children=n;this.innerHTML=''},setAttribute(){}};}
 const container=node();container.innerHTML='STALE';
 const sel={value:ws||''};const document={getElementById:id=>id==='stats-ws'?sel:container,createElement:node};
 const env={window:{},document,currentWsId:ws,allWorkspaces:ws?[{id:ws}]:[],currentTab:'stats',guardAction:(_,fn)=>fn,latestRead:()=>()=>true,api:async()=>{throw Error('network')},endpoints:{columns:()=>'/columns'},openMobileWorkspaces:async()=>{},loadWorkspacesList:async()=>{}};
 vm.createContext(env); vm.runInContext(section(patched,'function statsWorkspaceId()','// ===== Live Pomodoro').length?section(patched,'function statsWorkspaceId()','// ===== Live Pomodoro'):section(patched,'window.loadStats =','// ===== Live Pomodoro'),env);env.loadStats=env.window.loadStats;
 return {env,container,sel};
}
const nodeText=n=>(n.innerHTML||'')+(n.textContent||'')+(n.children||[]).map(nodeText).join(' ');
test('stats without selected workspace renders explicit state rather than stale blank',async()=>{
 const {env,container}=mockStats(null);await env.window.loadStats();assert.notEqual(container.innerHTML,'STALE');assert.match(nodeText(container),/Ish maydoni/);
});
test('stats network failure exposes retry',async()=>{
 const {env,container}=mockStats('w1');await env.window.loadStats();assert.match(nodeText(container),/Qayta urinish/);
});
test('attachment upload exposes pending state and restores UI after error',async()=>{
 let reject;
 const file={size:100,name:'hisobot 2026.pdf'},input={files:[file],value:'selected'},button={textContent:'📎 Biriktirish',disabled:false};
 const env={window:{},document:{getElementById:()=>input,querySelector:()=>button},currentTaskId:'A',currentWsId:'W',sessionEpoch:1,sheetRevision:1,taskScopeGuard:()=>()=>true,pendingTaskUploads:new Set(),FormData:class{append(){}},tgAlert(){},api:()=>new Promise((_,r)=>reject=r),showToast(){},loadAttachments(){},showErrorNotification(){}};
 vm.createContext(env);vm.runInContext(section(patched,'window.uploadTaskAttachment =','async function loadActivities('),env);
 const pending=env.window.uploadTaskAttachment();assert.match(button.textContent,/Yuklanmoqda/);assert.equal(button.disabled,true);
 reject(Error('network'));await pending;assert.equal(button.textContent,'📎 Biriktirish');assert.equal(button.disabled,false);assert.equal(input.value,'selected');
});
