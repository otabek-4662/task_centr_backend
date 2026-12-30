import test from 'node:test';
import assert from 'node:assert/strict';
import fs from 'node:fs';
import vm from 'node:vm';
import {repairNativeFileUI} from '../scripts/file-ui-repair.mjs';
const raw=fs.readFileSync(new URL('../upstream/app.js',import.meta.url),'utf8');
const patched=repairNativeFileUI(raw);
const slice=(a,b)=>patched.slice(patched.indexOf(a),patched.indexOf(b,patched.indexOf(a)+a.length));
test('native attachment download uses direct file path, scope and shared session',async()=>{
 let captured,toast;
 const env={currentTaskId:'task',token:'tok',taskScopeGuard:()=>()=>true,refreshAuthToken:async()=>{},Mobile:{files:{download:async(...args)=>{captured=args}}},showToast:s=>{toast=s},tgAlert(){}};
 vm.createContext(env);vm.runInContext(slice('async function downloadTaskAttachment(','window.uploadTaskAttachment='),env);
 await env.downloadTaskAttachment('id','hisobot.pdf');
 assert.equal(captured[0],'/api/attachments/id/download');assert.equal(captured[1],'hisobot.pdf');assert.equal(captured[2](),'tok');assert.equal(captured[4](),true);assert.match(toast,/saqlandi/);
});
test('native upload has no browser file payload, preserves captured task scope',async()=>{
 const button={disabled:false,textContent:'Biriktirish'};let captured,loaded,toast;
 const env={window:{},currentTaskId:'task',token:'tok',taskScopeGuard:()=>()=>true,refreshAuthToken:async()=>{},document:{querySelector:()=>button},Mobile:{files:{upload:async(...args)=>{captured=args; assert.equal(button.disabled,true)}}},showToast:s=>{toast=s},loadAttachments:id=>{loaded=id},showErrorNotification(){}};
 vm.createContext(env);vm.runInContext(slice('window.uploadTaskAttachment=','async function loadActivities('),env);
 await env.window.uploadTaskAttachment();
 assert.equal(captured[0],'/api/tasks/task/attachments');assert.equal(captured[1](),'tok');assert.equal(loaded,'task');assert.equal(button.disabled,false);assert.match(toast,/yuklandi/);
});
test('native exports use direct download and preserve the existing routes',()=>{
 const body=slice('async function exportNativeReport','// ===== TAB 6:');
 assert.ok(body.includes("'/export/'+(pdf?'daily-report.pdf':'csv')"));
 assert.ok(body.includes('Mobile.files.download'));
 assert.ok(!body.includes('new Blob'));
});
