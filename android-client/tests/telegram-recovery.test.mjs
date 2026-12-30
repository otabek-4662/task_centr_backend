import test from 'node:test';
import assert from 'node:assert/strict';
import {randomBytes,createHash} from 'node:crypto';
import {createTelegramNativeFlow} from '../src/telegram-handoff.ts';
const code=()=>randomBytes(32).toString('base64url');
const digest=v=>createHash('sha256').update(v).digest('base64url');
const choice={flowId:'00000000-0000-4000-8000-000000000001',accounts:[]};
function harness(){
 let saved=null, time=100000, challenge, requests=0, selections=0, opens=0, failSave=false;
 const errors=[];
 const store={load:async()=>saved,save:async value=>{if(failSave)throw Error('vault');saved={...value}},clear:async()=>{saved=null}};
 const make=()=>createTelegramNativeFlow({pendingStore:store,open:async url=>{opens++;assert.ok(saved,'verifier was persisted before leaving app');challenge=new URL(url).searchParams.get('android_challenge')},request:async(path,options)=>{requests++;const data=JSON.parse(options.body);return new Response(JSON.stringify({data:choice}),{status:digest(data.verifier)===challenge?200:401})},choose:()=>{selections++},signedIn:()=>false,onError:m=>errors.push(m),confirmRestart:()=>true},()=>time);
 return {make,store,errors,advance:ms=>time+=ms,failSave:()=>failSave=true,opens:()=>opens,counts:()=>({requests,selections})};
}
test('secure pending verifier survives process recreation and is removed on successful exchange',async()=>{
 const h=harness();await h.make().start();assert.ok(await h.store.load());
 const second=h.make();const result=code();await second.acceptCode(result);await second.acceptCode(result);
 assert.deepEqual(h.counts(),{requests:1,selections:1});assert.equal(await h.store.load(),null);
});
test('expired persisted verifier is removed without an exchange',async()=>{
 const h=harness();await h.make().start();assert.ok(await h.store.load());h.advance(300001);
 await h.make().acceptCode(code());assert.deepEqual(h.counts(),{requests:0,selections:0});assert.equal(await h.store.load(),null);assert.match(h.errors.at(-1),/qayta/i);
});
test('failure to save secure verifier never opens external authorization',async()=>{
 const h=harness(); h.failSave();await h.make().start();assert.equal(h.opens(),0);assert.equal(await h.store.load(),null);assert.match(h.errors.at(-1),/qayta/i);
});
test('session change clears vault and same WebView cannot reuse old in-memory verifier',async()=>{
 const h=harness();const old=h.make();await old.start();await h.store.clear();await old.acceptCode(code());
 assert.deepEqual(h.counts(),{requests:0,selections:0});
});
test('malformed or overlong persistence cannot reach exchange',async()=>{
 for(const value of [{verifier:'bad',expires:100001},{verifier:code(),expires:400001}]){
  const h=harness();await h.store.save(value);await h.make().acceptCode(code());
  assert.deepEqual(h.counts(),{requests:0,selections:0});assert.equal(await h.store.load(),null);
 }
});
