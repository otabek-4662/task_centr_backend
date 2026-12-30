import test from 'node:test';
import assert from 'node:assert/strict';
import fs from 'node:fs';
import vm from 'node:vm';
const hooks=fs.readFileSync(new URL('../src/hooks.js',import.meta.url),'utf8');
async function shell(mock={}){
 let mounted;
 const authFlow={open:()=>false,accept:async()=>{throw Error('account rendering error')},reportError:()=>{},...mock.authFlow};
 const context={Mobile:{attach:s=>{mounted=s}},init:async()=>{},authFlow,token:null,homeMethods:{open:false,close:()=>{},...mock.homeMethods},openHomeAuth:()=>{},loginError:{textContent:''},showErrorNotification:()=>{},...mock,window:{cupLoader:{fail:error=>{throw error}}}};
 vm.createContext(context);await vm.runInContext(hooks.slice(0,hooks.indexOf('\nfunction showWorkspaceLoadState')),context);return {mounted,context};
}
test('shell propagates asynchronous account selection failure',async()=>{
 const {mounted}=await shell();await assert.rejects(Promise.resolve(mounted.select({accounts:[]})),/account rendering error/);
});
test('Telegram feedback stays visible during method modal and on login screen',async()=>{
 let closed=0,opened=0;
 const {mounted,context}=await shell({homeMethods:{open:true,close:()=>closed++},openHomeAuth:()=>opened++});
 mounted.telegramError('Telegram orqali qayta kiring.');
 assert.equal(closed,1);assert.equal(opened,1);assert.equal(context.loginError.textContent,'Telegram orqali qayta kiring.');
});
test('Telegram feedback goes to active top-layer auth dialog',async()=>{
 let notice='';const {mounted}=await shell({authFlow:{open:()=>true,reportError:m=>notice=m}});
 mounted.telegramError('Qayta urinib ko‘ring');assert.equal(notice,'Qayta urinib ko‘ring');
});
