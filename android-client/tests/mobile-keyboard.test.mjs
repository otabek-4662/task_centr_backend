import test from 'node:test';
import assert from 'node:assert/strict';
import fs from 'node:fs';
import vm from 'node:vm';
import {repairKeyboardBinder} from '../scripts/shared-ui-repair.mjs';

const upstream=fs.readFileSync(new URL('../upstream/ui-bind.js',import.meta.url),'utf8');
const binder=repairKeyboardBinder(upstream);
function runKey(id,fields={}){
 const called=[], listeners={};
 const target={id,matches:selector=>selector==='[data-auth-field]' && id==='auth-field',dataset:{}};
 const document={addEventListener:(type,fn)=>{listeners[type]=fn},getElementById:()=>null,querySelector:()=>null};
 const window={sendChatMessage:()=>called.push('sendChatMessage'),addChecklist:()=>called.push('addChecklist'),authFlow:{action:step=>called.push(step)}};
 vm.runInNewContext(binder,{document,window,console});
 let cancelled=false;
 listeners.keydown({key:'Enter',isComposing:false,keyCode:13,target,composedPath:()=>[target],preventDefault:()=>{cancelled=true},...fields});
 return {called,cancelled};
}
test('IME confirmation Enter must not send chat draft',()=>{
 assert.deepEqual(runKey('chat-msg-input',{isComposing:true}),{called:[],cancelled:false});
});
test('Android browsers reporting legacy composition keyCode 229 must not send draft',()=>{
 assert.deepEqual(runKey('chat-msg-input',{keyCode:229}),{called:[],cancelled:false});
});
test('IME confirmation must not add incomplete checklist text',()=>{
 assert.deepEqual(runKey('checklist-input',{isComposing:true}),{called:[],cancelled:false});
});
test('normal explicit Enter still sends chat and submits auth',()=>{
 assert.deepEqual(runKey('chat-msg-input'),{called:['sendChatMessage'],cancelled:true});
 assert.deepEqual(runKey('auth-field'),{called:['submit'],cancelled:true});
});
