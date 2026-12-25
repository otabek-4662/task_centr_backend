import test from 'node:test';
import assert from 'node:assert/strict';
import fs from 'node:fs';
import vm from 'node:vm';
const repaired=fs.readFileSync(new URL('../../main/resources/static/app/app.js',import.meta.url),'utf8');
function section(s,a,b){return s.slice(s.indexOf(a),s.indexOf(b,s.indexOf(a)+a.length))}
test('stale destructive confirmation cannot delete another task',async()=>{
 const calls=[];let confirm;
 const env={currentTaskId:'A',currentWsId:'W1',sessionEpoch:1,window:{},taskScopeGuard:id=>()=>env.currentTaskId===id&&env.currentWsId==='W1',tgConfirm:(msg,cb)=>confirm=cb,endpoints:{taskDetails:(ws,id)=>ws+'/'+id},api:async(...a)=>{calls.push(a)},tasksData:[],closeSheet:()=>calls.push('close'),renderBoard:()=>{}};
 vm.createContext(env); vm.runInContext(section(repaired,'window.deleteTask =','window.toggleWatchTask ='),env);
 env.window.deleteTask();env.currentTaskId='B';env.currentWsId='W2';await confirm(true);assert.deepEqual(calls,[]);
});
test('send completion preserves a newer composer draft',async()=>{
 let release; const input={value:'FIRST',disabled:false,focus(){}};
 const env={window:{},document:{getElementById:()=>input},chatScope:()=> 'public:',chatDraftKey:()=> 'a',chatSending:new Set(),chatDrafts:new Map(),chatReplyToId:null,chatPendingFiles:[],renderChatPendingFiles(){},chatCanSend:()=>true,chatRoomPerm:()=>true,sharedChat:()=>false,chatIdempotency:new Map(),crypto:{randomUUID:()=> 'fixture-message-id'},syncChatComposer:()=>{input.disabled=false},chatRoomVisible:()=>true,scheduleChatConversations(){},scheduleChatRead(){},sessionEpoch:1,chatChannel:'public',activeChatPartner:null,currentTab:'chat',api:()=>new Promise(r=>release=r),cancelChatReply(){},loadChatMessages:async()=>{}};
 vm.createContext(env);vm.runInContext(section(repaired,'window.sendChatMessage=','// ===== TAB 5:'),env);
 const pending=env.window.sendChatMessage();input.value='FIRST NEXT';release();await pending;assert.equal(input.value,'FIRST NEXT');assert.equal(input.disabled,false);
});
test('only active direct conversation receives realtime messages, with coalesced directory refresh',()=>{
 let applied=0,contacts=0;
 const env={currentTab:'chat',chatChannel:'direct',activeChatPartner:{id:'B'},currentUserId:'A',document:{querySelector:()=>null},
  chatScope:()=> 'direct:B',chatRoomVisible:()=>true,messageNode:()=>null,applyChatMessage:()=>applied++,scheduleChatConversations:()=>contacts++,scheduleChatRead:()=>{}};
 vm.createContext(env);vm.runInContext(section(repaired,'function handleRealTimeEvent(','  if (rawFrame.includes(\'/queue/notifications\'))')+'}',env);
 const frame='MESSAGE\ndestination:/user/queue/private-chat\n\n{}';
 env.handleRealTimeEvent({id:'1',senderId:'C',recipientId:'A',type:'DIRECT'},frame);
 env.handleRealTimeEvent({id:'2',senderId:'B',recipientId:'A',type:'DIRECT'},frame);
 env.handleRealTimeEvent({id:'3',type:'PUBLIC'},'MESSAGE\ndestination:/topic/public-chat\n\n{}');
 assert.equal(applied,1);assert.equal(contacts,3);
});
