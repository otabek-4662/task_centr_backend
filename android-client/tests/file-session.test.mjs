import test from 'node:test';
import assert from 'node:assert/strict';
import {withFileSession} from '../src/file-session.ts';
test('download refreshes on 401 and retries once with replacement token',async()=>{
  let token='old',refresh=0;const seen=[];
  const result=await withFileSession(()=>token,async()=>{refresh++;token='new'},()=>true,async(auth)=>{
    seen.push(auth);return {status:auth==='old'?401:200};
  });
  assert.equal(result.status,200);assert.deepEqual(seen,['old','new']);assert.equal(refresh,1);
});
test('already rotated token does not rotate again after delayed 401',async()=>{
  let token='old',refresh=0;const seen=[];
  const result=await withFileSession(()=>token,async()=>{refresh++},()=>true,async(auth)=>{
    seen.push(auth);token='new';return {status:auth==='old'?401:200};
  });
  assert.equal(result.status,200);assert.deepEqual(seen,['old','new']);assert.equal(refresh,0);
});
test('download does not retry after scope changes during refresh',async()=>{
  let live=true,calls=0;
  await assert.rejects(withFileSession(()=> 'old',async()=>{live=false},()=>live,async()=>{calls++;return {status:401}}),/AUTH/);
  assert.equal(calls,1);
});
test('401 retry is bounded and upload cannot replay a POST',async()=>{
  let calls=0,refresh=0;
  await assert.rejects(withFileSession(()=> 'old',async()=>{refresh++},()=>true,async()=>{calls++;return {status:401}}),/AUTH/);
  assert.equal(calls,2);assert.equal(refresh,1);
  calls=0;refresh=0;
  await assert.rejects(withFileSession(()=> 'old',async()=>{refresh++},()=>true,async()=>{calls++;return {status:401}},false),/AUTH/);
  assert.equal(calls,1);assert.equal(refresh,0);
});
