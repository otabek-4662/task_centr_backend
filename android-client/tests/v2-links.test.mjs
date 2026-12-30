import test from 'node:test';
import assert from 'node:assert/strict';
import {route,ORIGIN} from '../src/policy.ts';
import {attachLaunchLinks} from '../src/launch-links.ts';
const id='b787af1d-7378-40bb-b01a-7028c2843679';
test('profile deep link is an exact safe UUID route and rejects injected tokens',()=>{
 assert.deepEqual(route(ORIGIN+'/app/?profile='+id),{profile:id});
 for(const suffix of ['&jwt=bad','&profile='+id,'#x']) assert.equal(route(ORIGIN+'/app/?profile='+id+suffix),null);
});
test('retained appUrlOpen and getLaunchUrl duplicate once; later explicit clicks still open',async()=>{
 let listener,seen=[];
 const app={async addListener(event,cb){listener=cb;cb({url:'one'});},async getLaunchUrl(){return {url:'one'}}};
 await attachLaunchLinks(app,v=>seen.push(v));
 assert.deepEqual(seen,['one']);
 listener({url:'one'});assert.deepEqual(seen,['one','one']);
});
test('cold start URL is delivered even when no retained event or listener fails',async()=>{
 const seen=[];
 await attachLaunchLinks({async addListener(){throw Error('unavailable')},async getLaunchUrl(){return {url:'cold'}}},v=>seen.push(v));
 assert.deepEqual(seen,['cold']);
});
