import {test} from 'node:test';
import assert from 'node:assert/strict';
let H;
try { H=await import('../src/telegram-handoff.ts'); } catch (e) { assert.fail('Missing guarded handoff: '+e.code); }
test('pending handoff does not get overwritten without explicit restart; injected code failure retains verifier',()=>{
 let time=0;const h=H.createHandoff(()=>time);
 const first=h.begin('first');
 assert.equal(h.begin('second'),null);
 const exchange=h.claim();assert.equal(exchange.verifier,'first');
 assert.equal(h.claim(),null);
 h.finish(exchange,false);
 assert.equal(h.claim().verifier,'first');
 h.restart();assert.ok(h.begin('second'));assert.equal(h.claim().verifier,'second');
});
test('expired and successful handoffs cannot be replayed; stale response does not erase new flow',()=>{
 let time=0;const h=H.createHandoff(()=>time);
 h.begin('a');const a=h.claim();h.finish(a,true);assert.equal(h.claim(),null);
 h.begin('b');const b=h.claim();time=300001;
 assert.equal(h.claim(),null);h.begin('c');h.finish(b,true);
 assert.equal(h.claim().verifier,'c');
});
