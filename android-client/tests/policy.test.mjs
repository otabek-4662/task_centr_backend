import test from 'node:test';
import assert from 'node:assert/strict';
import {route,ORIGIN,apiPath,allowExternal,discardDuplicates,makeSession} from '../src/policy.ts';
const uuid='b787af1d-7378-40bb-b01a-7028c2843679';
const code='c'.repeat(43);
test('Only structured app links with a UUID or one handoff code',()=>{
  assert.deepEqual(route(ORIGIN+'/app/?task='+uuid),{task:uuid});
  assert.deepEqual(route('choylashamiz://task/'+uuid),{task:uuid});
  assert.deepEqual(route('choylashamiz://telegram?code='+code),{code});
  assert.ok(route(ORIGIN+'/auth/verify#purpose=LOGIN&flow='+uuid+'&proof='+code)?.proof);
  for (const input of ['javascript:alert()','http://task-centr-backend.onrender.com/app/?task='+uuid,
   ORIGIN+'.example.org/app/?task='+uuid,ORIGIN+'/app/?task='+uuid+'&jwt=1',
   ORIGIN+'/app/?task='+uuid+'&task='+uuid,ORIGIN+'/app/?task=a/b',
   ORIGIN+'/app/?task='+uuid+'#login','choylashamiz://telegram?code=foo',
   'choylashamiz://task/'+uuid+'?token=1','choylashamiz://telegram?code='+code+'&next=bad',
   ORIGIN+'/auth/verify#purpose=LOGIN&flow='+uuid+'&proof=x'])assert.equal(route(input),null,input);
});
test('Reject cross-origin requests, encoded paths and traversal',()=>{
  assert.equal(apiPath('/api/workspaces?q=%20'),'/api/workspaces?q=%20');
  assert.equal(apiPath(ORIGIN+'/api/me'),'/api/me');
  for(const path of ['//attacker/api/me','/api/../me','/api/%2E%2e/a','/api/a%2fb','/api/a#jwt','https://elsewhere/api/me',ORIGIN+'.evil/api/me']) assert.throws(()=>apiPath(path));
});
test('Only approved external destinations',()=>{
  assert.ok(allowExternal('https://t.me/bot?start=xyz'));
  for(const bad of ['file:///tmp/a','https://t.me.evil/','https://telegram.org@t.me/test','https://t.me:8081','http://t.me/a','intent://t.me','data:text/html,ok']) assert.equal(allowExternal(bad),false);
});
test('Coalesce pending GETs, never cache a settled response',async()=>{
  const run=discardDuplicates(); let calls=0;
  const task=async()=>++calls;
  assert.deepEqual(await Promise.all([run('a',task),run('a',task),run('b',task)]),[1,1,2]);
  assert.equal(await run('a',task),3);
  await assert.rejects(run('a',async()=>{throw Error('failed')}));
  assert.equal(await run('a',task),4);
});
test('One rotation and no resurrection after logout',async()=>{
  let unblock; let calls=0;
  const s=makeSession(true,{refresh:()=>{calls++; return new Promise(r=>{unblock=r})},logout:async()=>{}},()=>{});
  const a=s.resume(),b=s.resume();
  assert.equal(calls,1); await s.logout(); unblock({token:'stale'});
  await Promise.all([assert.rejects(a),assert.rejects(b)]);
  assert.equal(s.available(),false); await assert.rejects(s.resume());
});
test('Offline retains marker, server expiry removes it',async()=>{
  let code='NETWORK_ERROR';
  const s=makeSession(true,{refresh:async()=>{throw {code}},logout:async()=>{}},()=>{});
  await assert.rejects(s.resume()); assert.equal(s.available(),true);
  code='SESSION_EXPIRED'; await assert.rejects(s.resume()); assert.equal(s.available(),false);
  await assert.rejects(s.save({token:'A',refreshToken:'raw'}));
  assert.equal(await s.save({token:'A',refreshToken:'stored'}),'A');
});
