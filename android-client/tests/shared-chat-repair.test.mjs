import test from 'node:test';
import assert from 'node:assert/strict';
import fs from 'node:fs';
import vm from 'node:vm';
import {repairChatUI,repairTaskUI} from '../scripts/shared-ui-repair.mjs';
const source=fs.readFileSync(new URL('../upstream/app.js',import.meta.url),'utf8');
const repaired=repairChatUI(repairTaskUI(source));
function section(s,a,b){return s.slice(s.indexOf(a),s.indexOf(b,s.indexOf(a)+a.length))}
test('stale destructive confirmation cannot delete another task',async()=>{
 const calls=[];let confirm;
 const env={currentTaskId:'A',currentWsId:'W1',sessionEpoch:1,window:{},taskScopeGuard:id=>()=>env.currentTaskId===id&&env.currentWsId==='W1',tgConfirm:(msg,cb)=>confirm=cb,endpoints:{taskDetails:(ws,id)=>ws+'/'+id},api:async(...a)=>{calls.push(a)},tasksData:[],closeSheet:()=>calls.push('close'),renderBoard:()=>{}};
 vm.createContext(env); vm.runInContext(section(repaired,'window.deleteTask =','window.toggleWatchTask ='),env);
 env.window.deleteTask();env.currentTaskId='B';env.currentWsId='W2';await confirm(true);assert.deepEqual(calls,[]);
});
test('send completion preserves a newer composer draft',async()=>{
 let release; const input={value:'FIRST',disabled:false,focus(){}};
 const env={window:{},document:{getElementById:()=>input},chatScope:()=> 'public:',chatDraftKey:()=> 'a',chatSending:new Set(),chatDrafts:new Map(),chatReplyToId:null,sessionEpoch:1,chatChannel:'public',currentTab:'chat',api:()=>new Promise(r=>release=r),cancelChatReply(){},loadChatMessages:async()=>{}};
 vm.createContext(env);vm.runInContext(section(repaired,'window.sendChatMessage =','// ===== TAB 5:'),env);
 const pending=env.window.sendChatMessage();input.value='FIRST NEXT';release();await pending;assert.equal(input.value,'FIRST NEXT');assert.equal(input.disabled,false);
});
test('only active direct conversation reloads',()=>{
 let reloads=0,contacts=0;
 const env={currentTab:'chat',chatChannel:'direct',activeChatPartner:{id:'B'},currentUserId:'A',document:{querySelector:()=>null},loadChatMessages:()=>reloads++,loadChatTab:()=>contacts++};
 vm.createContext(env);vm.runInContext(section(repaired,'function handleRealTimeEvent(','  if (rawFrame.includes(\'/queue/notifications\'))')+'}',env);
 const frame='MESSAGE\ndestination:/user/queue/private-chat\n\n{}';
 env.handleRealTimeEvent({senderId:'C',recipientId:'A'},frame);
 env.handleRealTimeEvent({senderId:'B',recipientId:'A'},frame);
 env.handleRealTimeEvent({},'MESSAGE\ndestination:/topic/public-chat\n\n{}');
 assert.equal(reloads,1);assert.equal(contacts,2);
});
