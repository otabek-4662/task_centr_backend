import test from 'node:test';
import assert from 'node:assert/strict';
import {createHash,randomBytes} from 'node:crypto';
import {createServer} from 'node:http';
import {once} from 'node:events';
import {createTelegramNativeFlow} from '../src/telegram-handoff.ts';
import {route,ORIGIN} from '../src/policy.ts';
const auth='/api/v2/auth/telegram';
const fixtureId='00000000-0000-4000-8000-000000000001';
const secret=()=>randomBytes(32).toString('base64url');
const hash=v=>createHash('sha256').update(v).digest('base64url');
async function fixture(){
 const codes=new Map(), requests=[];let usedCookie=false,time=0;
 const server=createServer(async(req,res)=>{
  const url=new URL(req.url,'http://127.0.0.1');
  const reply=(status,body,headers={})=>{res.writeHead(status,{'Content-Type':'application/json',...headers});res.end(JSON.stringify(body));};
  if(url.pathname===auth+'/authorize'){
   const challenge=url.searchParams.get('android_challenge');assert.match(challenge,/^[\w-]{43}$/);
   const code=secret();codes.set(code,{challenge,expires:time+60000});
   res.writeHead(303,{Location:'choylashamiz://telegram?code='+code});return res.end();
  }
  let body='';for await(const chunk of req)body+=chunk;const payload=JSON.parse(body||'{}');
  requests.push([url.pathname,payload]);
  if(url.pathname===auth+'/android/exchange'){
   const row=codes.get(payload.code);
   if(!row||row.expires<=time||hash(payload.verifier)!==row.challenge)return reply(401,{});
   codes.delete(payload.code);
   return reply(200,{data:{flowId:fixtureId,accounts:[{id:'local-fixture'}]}},{'Set-Cookie':'__Secure-tg_choice='+fixtureId+'; Path=/api/v2/auth/telegram/; Secure; HttpOnly; SameSite=Lax; Max-Age=300'});
  }
  if(url.pathname===auth+'/select-login'){
   usedCookie=req.headers.cookie==='__Secure-tg_choice='+fixtureId;
   return reply(usedCookie&&payload.flowId===fixtureId?200:401,{data:{accepted:usedCookie}});
  }
  return reply(404,{});
 });
 server.listen(0,'127.0.0.1');await once(server,'listening');
 const local='http://127.0.0.1:'+server.address().port;
 return {requests,origin:local,advance:ms=>time+=ms,cookieUsed:()=>usedCookie,close:()=>new Promise(r=>server.close(r)),fetch:(path,options)=>fetch(local+path,options)};
}
function h(flowServer){
 let link=null,cookie='',selected=null,restart=false,logged=false;const messages=[];
 const controller=createTelegramNativeFlow({
  open:async url=>{assert.equal(new URL(url).origin,ORIGIN);const u=new URL(url);const r=await flowServer.fetch(u.pathname+u.search,{redirect:'manual'});link=r.headers.get('location');},
  request:async(path,options)=>{assert.equal(path,auth+'/android/exchange');const r=await flowServer.fetch(path,options);const s=r.headers.get('set-cookie');if(s)cookie=s.split(';')[0];return r;},
  choose:async data=>{selected=data;const r=await flowServer.fetch(auth+'/select-login',{method:'POST',headers:{'Content-Type':'application/json',cookie},body:JSON.stringify({flowId:data.flowId,userId:'local-fixture'})});assert.equal(r.status,200);},
  signedIn:()=>logged,onError:text=>messages.push(text),confirmRestart:()=>restart,
 });
 return {controller,link:()=>link,selected:()=>selected,messages,setRestart:v=>restart=v,setLogged:v=>logged=v};
}
test('local HTTP authorize→fixed scheme callback→exchange→account select performs bound one-use flow',async()=>{
 const f=await fixture();try{const a=h(f);await a.controller.start();
 assert.match(a.link(),/^choylashamiz:\/\/telegram\?code=[\w-]{43}$/);
 const parsed=route(a.link());assert.ok(parsed.code);
 await a.controller.acceptCode(parsed.code);assert.equal(a.selected().flowId,fixtureId);assert.ok(f.cookieUsed());
 const [[endpoint,data]]=f.requests;assert.equal(endpoint,auth+'/android/exchange');assert.match(data.verifier,/^[\w-]{43}$/);
 await a.controller.acceptCode(parsed.code);assert.equal(f.requests.filter(([p])=>p.endsWith('/exchange')).length,1);
 }finally{await f.close();}
});
test('wrong callback, denied restart and malformed code cannot discard pending valid verifier',async()=>{
 const f=await fixture();try{const a=h(f);await a.controller.start();const good=a.link();await a.controller.start();assert.equal(a.link(),good);
 await a.controller.acceptCode('bad');assert.equal(f.requests.length,0);
 await a.controller.acceptCode(secret());assert.equal(a.messages.length,1);
 await a.controller.acceptCode(route(good).code);assert.equal(a.selected().flowId,fixtureId);
 }finally{await f.close();}
});
test('already-signed-in and expired server code do not produce selection; explicit restart recovers',async()=>{
 const f=await fixture();try{const a=h(f);await a.controller.start();const first=a.link();f.advance(60001);
 await a.controller.acceptCode(route(first).code);assert.equal(a.selected(),null);
 a.setRestart(true);await a.controller.start();assert.notEqual(a.link(),first);
 a.setLogged(true);await a.controller.acceptCode(route(a.link()).code);assert.equal(a.selected(),null);
 a.setLogged(false);await a.controller.acceptCode(route(a.link()).code);assert.equal(a.selected().flowId,fixtureId);
 }finally{await f.close();}
});
test('side-by-side manifest scheme stays isolated; parser refuses QA alias under production route',()=>{
 assert.equal(route('choylashamiz-qa://telegram?code='+secret()),null);
 assert.equal(route('choylashamiz://telegram?code='+secret()+'&extra=1'),null);
});
test('in-flight exchange cannot be restarted and overwrite native choice cookie',async()=>{
 let count=0,release;const held=new Promise(r=>release=r);
 const controller=createTelegramNativeFlow({
  open:async()=>{count++},request:async()=>held,
  choose:()=>{},signedIn:()=>false,onError:()=>{},confirmRestart:()=>true
 });
 await controller.start();const pending=controller.acceptCode(secret());
 await controller.start();assert.equal(count,1);
 release(new Response(JSON.stringify({data:{flowId:fixtureId,accounts:[]}}),{status:200}));
 await pending;
});
test('cold callback after process restart emits retry feedback instead of silently dropping',async()=>{
 let requests=0;const errors=[];
 const c=createTelegramNativeFlow({open:async()=>{},request:async()=>{requests++;return new Response('')},choose:()=>{},signedIn:()=>false,onError:m=>errors.push(m),confirmRestart:()=>true});
 await c.acceptCode(secret());
 assert.equal(requests,0);assert.match(errors[0],/qayta/i);
});
test('completed callback duplicate is ignored but expired callback informs user',async()=>{
 let time=0;const errors=[];let chooses=0;
 const c=createTelegramNativeFlow({open:async()=>{},request:async()=>new Response(JSON.stringify({data:{flowId:fixtureId,accounts:[]}}),{status:200}),choose:()=>{chooses++},signedIn:()=>false,onError:m=>errors.push(m),confirmRestart:()=>true},()=>time);
 const code=secret();await c.start();await c.acceptCode(code);await c.acceptCode(code);assert.equal(chooses,1);assert.equal(errors.length,0);
 await c.start();time=300001;await c.acceptCode(secret());assert.match(errors[0],/qayta/i);
});
test('native external browser failure propagates and restart does not leave a stale pending verifier',async()=>{
 const {launchTelegramBrowser}=await import('../src/telegram-handoff.ts');
 let launches=0,restarts=0;const errors=[];
 const c=createTelegramNativeFlow({open:url=>launchTelegramBrowser(url,async()=>{launches++;throw Error('ACTION_VIEW missing')}),request:async()=>new Response(''),choose:()=>{},signedIn:()=>false,onError:m=>errors.push(m),confirmRestart:()=>{restarts++;return true}});
 await c.start();await c.start();
 assert.equal(launches,2);assert.equal(restarts,0);assert.equal(errors.length,2);
 await assert.rejects(launchTelegramBrowser('https://other.invalid/?android_challenge='+secret(),async()=>{throw Error('unexpected launch')}),/LINK/);
});
