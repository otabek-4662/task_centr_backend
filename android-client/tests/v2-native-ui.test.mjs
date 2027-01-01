import test from 'node:test';
import assert from 'node:assert/strict';
import fs from 'node:fs';
import vm from 'node:vm';
import {adaptApp} from '../scripts/v2-adapter.mjs';
const code=adaptApp(fs.readFileSync(new URL('../upstream-v2/app.js',import.meta.url),'utf8'));
const src=(a,b)=>code.slice(code.indexOf(a),code.indexOf(b,code.indexOf(a)+a.length));
async function picker(){
 let resolve,received=[],errors=[],state='A',sent=0;
 const env={window:{},sessionEpoch:1,token:'tok',chatScope:()=>state,chatDraftKey:()=>state,
 chatCurrent:(scope,epoch)=>scope===state&&epoch===1,chatCanSend:()=>true,chatRoomPerm:()=>true,chatPendingFiles:[],
 chatSending:new Set(),Mobile:{files:{uploadChat:()=>new Promise(r=>resolve=r)}},refreshAuthToken:async()=>{},
 tgAlert:s=>errors.push(s),showErrorNotification:s=>errors.push(s),syncChatComposer(){},renderChatPendingFiles(){},
 api:()=>{sent++;throw Error('unexpected send')}};
 vm.createContext(env);vm.runInContext(src('window.pickChatFile=','window.selectChatFiles='),env);
 return {env,resolve:r=>resolve(r),scope:v=>{state=v;},sent:()=>sent,errors};
}
const receipt={file:{name:'test.pdf',size:42},uploaded:{fileUrl:'/api/files/chat-attachments/test.pdf',fileType:'application/pdf',fileSize:42}};
test('native file picker stages one receipt without sending chat and prevents second simultaneous picker',async()=>{
 const p=await picker();const pending=p.env.window.pickChatFile();
 await p.env.window.pickChatFile();assert.equal(p.env.chatSending.size,1);p.resolve(receipt);await pending;
 assert.equal(p.env.chatPendingFiles.length,1);assert.equal(p.sent(),0);assert.equal(p.env.chatSending.size,0);
});
test('native picker cannot apply previous chat receipt after switching conversation',async()=>{
 const p=await picker();const pending=p.env.window.pickChatFile();p.scope('B');p.resolve(receipt);await pending;
 assert.equal(p.env.chatPendingFiles.length,0);assert.equal(p.sent(),0);assert.equal(p.env.chatSending.size,0);
});
test('Android Back closes a Pixel filter dialog, then a mobile room before leaving Muloqot',async()=>{
 const raw=fs.readFileSync(new URL('../src/hooks-v2.js',import.meta.url),'utf8');
 let shell,back=0,tab=0;
 let pixelFiltersOpen=true;
 const ctx={androidSessionRecovery:null,Mobile:{attach:s=>{shell=s;}},init:async()=>{},installCompactPixelBoard(){},
 closeCompactPixelFilters:()=>{const wasOpen=pixelFiltersOpen;pixelFiltersOpen=false;return wasOpen;},
 authFlow:{open:()=>false},homeMethods:{open:false},
 document:{querySelector:()=>null,getElementById:()=>null},history:{state:null},token:'tok',currentTab:'chat',chatRoomOpen:true,chatMedia:{matches:true},
 switchTab:()=>tab++,showErrorNotification(){},showToast(){},window:{chatBack:()=>back++,cupLoader:{fail:e=>{throw e}}}};
 vm.createContext(ctx);await vm.runInContext(raw,ctx);
 assert.equal(shell.back(),true);assert.equal(back,0);assert.equal(tab,0);
 assert.equal(shell.back(),true);assert.equal(back,1);assert.equal(tab,0);
 ctx.chatRoomOpen=false;assert.equal(shell.back(),true);assert.equal(tab,1);
});
