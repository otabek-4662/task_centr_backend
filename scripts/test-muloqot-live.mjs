// Actual embedded UI, two browser contexts, real local REST/STOMP server.
// Only a fresh disposable app/database: never production.
import assert from 'node:assert/strict';
import path from 'node:path';
import fs from 'node:fs/promises';
import {pathToFileURL} from 'node:url';
if(process.env.LOCAL_MULOQOT_LIVE!=='true') throw Error('Set LOCAL_MULOQOT_LIVE=true only for a fresh local fixture server');
const base=new URL(process.env.MULOQOT_LOCAL_URL||'http://127.0.0.1:18089');
assert.equal(base.protocol,'http:');assert.equal(base.hostname,'127.0.0.1');assert.equal(base.port,'18089');
const {chromium}=await import(process.env.PLAYWRIGHT_MODULE?pathToFileURL(process.env.PLAYWRIGHT_MODULE).href:'playwright');
const browser=await chromium.launch({executablePath:process.env.CHROME||undefined,headless:true,args:['--no-sandbox']});
const errors=[];let passed=0;
const check=(condition,label)=>{assert.ok(condition,label);passed++;console.log('PASS '+label);};
const password='SyntheticPass7Fixture';
const suffix=Date.now().toString(36);
const artifacts=process.env.MULOQOT_ARTIFACTS;
if(artifacts) await fs.mkdir(artifacts,{recursive:true});
const snap=async(p,name)=>{if(artifacts)await p.screenshot({path:path.join(artifacts,name),animations:'disabled'});};
const call=(page,endpoint,method='GET',body)=>page.evaluate(async ({endpoint,method,body})=>{
    const response=await api(endpoint,{method,...(body?{body:JSON.stringify(body)}:{})});
    return response?.data;
},{endpoint,method,body});
async function client(name,mobile){
  const context=await browser.newContext({viewport:mobile?{width:393,height:851}:{width:1440,height:900},isMobile:mobile,hasTouch:mobile,reducedMotion:'reduce'});
  // No third-party network or real Telegram.
  await context.route('**/*',route=>new URL(route.request().url()).origin===base.origin?route.continue():route.abort());
  await context.addInitScript(()=>{localStorage.setItem('tc_anim_disabled','1');});
  const page=await context.newPage();page.on('pageerror',e=>errors.push(String(e)));
  await page.goto(base.origin+'/app/#register',{waitUntil:'domcontentloaded'});
  await page.locator('#login-username').waitFor({state:'visible',timeout:20000});
  await page.locator('#login-username').fill(name);
  await page.locator('#login-password').fill(password);
  await page.locator('#btn-auth-submit').click();
  await page.waitForFunction(()=>document.querySelector('#app-shell')&&!document.querySelector('#app-shell').inert,{},{timeout:25000});
  await page.waitForFunction(()=>typeof currentUserId==='string'&&!!currentUserId,{},{timeout:15000});
  const id=await page.evaluate(()=>currentUserId);
  await page.waitForFunction(()=>stompReady===true,{},{timeout:15000});
  check(Boolean(id),'real local sign-up and STOMP '+(mobile?'mobile':'desktop'));
  return {context,page,id};
}
async function enter(client,room,title){
  const p=client.page;
  await p.locator('[data-action="tab"][data-tab="chat"]:visible').first().click();
  const row=p.locator('[data-chat-kind="GROUP"][data-chat-key="'+room+'"] .chat-select-user');
  await row.waitFor({state:'visible',timeout:15000});
  if(client.mobile) await snap(p,'actual-muloqot-mobile-list.png');
  await row.click();
  await p.locator('#chat-room-title').filter({hasText:title}).waitFor();
  await p.waitForFunction(()=>!document.querySelector('#chat-msg-input').disabled,{},{timeout:12000});
}
async function send(page,text){
  const msg=page.locator('#chat-msg-input');await msg.fill(text);await page.locator('[data-action="send-chat-msg"]').click();
  await page.locator('#chat-messages-box').getByText(text,{exact:true}).waitFor({timeout:15000});
}
try{
  const a=await client('sakura_aziz_'+suffix,false);
  const b=await client('sakura_madina_'+suffix,true);b.mobile=true;
  const title='Sakura sinov jamoasi';
  const group=await call(a.page,'/api/chat/rooms/groups','POST',{title,description:'Mahalliy fixture',publicGroup:false,approvalRequired:false,fullHistory:true,memberWrite:true,memberFiles:true,memberReactions:true,memberInvite:false,memberPin:false});
  const room=group.id;assert.ok(room);
  await call(a.page,'/api/chat/rooms/groups/'+room+'/invitations','POST',{userId:b.id});
  await call(b.page,'/api/chat/rooms/groups/'+room+'/accept','POST');
  await enter(a,room,title);await enter(b,room,title);
  await send(a.page,'Salom! Sakura Dusk sinovi.');
  await b.page.locator('#chat-messages-box').getByText('Salom! Sakura Dusk sinovi.',{exact:true}).waitFor({timeout:15000});
  check(true,'desktop-to-mobile realtime delivery via actual REST/STOMP');
  await send(b.page,'Xabar yetib keldi!');
  await a.page.locator('#chat-messages-box').getByText('Xabar yetib keldi!',{exact:true}).waitFor({timeout:15000});
  check(true,'mobile-to-desktop realtime delivery');
  await a.page.bringToFront();await a.page.waitForFunction(()=>!document.hidden);
  const incomingId=await a.page.locator('#chat-messages-box [data-message-id]').filter({hasText:'Xabar yetib keldi!'}).first().getAttribute('data-message-id');
  let readConfirmed=false;
  for(let n=0;n<20;n++){
    const state=await call(a.page,'/api/chat/state/GROUP/'+room);
    const row=(await call(a.page,'/api/chat/conversations/unified?kind=GROUP&size=30')).items.find(r=>r.key===room);
    if(state?.lastReadId===incomingId&&row?.unread===0){readConfirmed=true;break;}
    await a.page.waitForTimeout(250);
  }
  check(readConfirmed,'active conversation clears unread only after server confirmation');
  await a.page.waitForFunction(room=>document.querySelector('[data-chat-kind="GROUP"][data-chat-key="'+room+'"] .chat-user-unread')?.hidden,room,{timeout:10000});
  const history=await call(a.page,'/api/chat/rooms/GROUP/'+room+'/messages');
  const first=history.content.find(m=>m.content==='Salom! Sakura Dusk sinovi.');
  assert.ok(first);
  await call(a.page,'/api/chat/rooms/GROUP/'+room+'/messages/'+first.id,'PUT',{content:'Salom! Sakura Dusk sinovi boshlandi.'});
  await b.page.locator('#chat-messages-box').getByText('Salom! Sakura Dusk sinovi boshlandi.',{exact:true}).waitFor({timeout:15000});
  check(true,'scoped realtime message update through metadata hint');
  await send(a.page,'Dizayn va chat API birga ishlayapti.');
  await b.page.locator('#chat-messages-box').getByText('Dizayn va chat API birga ishlayapti.',{exact:true}).waitFor();
  await send(b.page,'Mobil ekranda ham qulay.');
  await a.page.locator('#chat-messages-box').getByText('Mobil ekranda ham qulay.',{exact:true}).waitFor();
  check((await a.page.locator('#chat-messages-box .chat-day').first().innerText()).includes('dekabr')||!(await a.page.locator('#chat-messages-box .chat-day').first().innerText()).includes('M12'),'localized date separator');
  await a.page.bringToFront();await a.page.waitForFunction(()=>!document.hidden);
  await a.page.waitForFunction(room=>document.querySelector('[data-chat-kind="GROUP"][data-chat-key="'+room+'"] .chat-user-unread')?.hidden,room,{timeout:10000});
  await a.page.locator('[data-chat-kind="GROUP"][data-chat-key="'+room+'"] .chat-user-status').filter({hasText:'Mobil ekranda ham qulay.'}).waitFor({timeout:10000});
  check(true,'list preview catches up to latest real message');
  check(await a.page.locator('#board-sprint-select').isHidden()&&await a.page.locator('.header-new-task-btn').isHidden()&&await a.page.locator('#btn-hero-toggle').isHidden(),'chat does not show board-only header controls');
  const shell=await a.page.evaluate(()=>({width:document.querySelector('.sidebar').getBoundingClientRect().width,sidebar:getComputedStyle(document.querySelector('.sidebar')).backgroundColor,header:getComputedStyle(document.querySelector('#main-header')).backgroundColor}));
  check(shell.width<=100&&shell.width>=56&&shell.sidebar===shell.header&&/rgb\(\s*[0-9]{1,2},/.test(shell.sidebar),'compact desktop nav rail shares chat shell palette');
  await snap(a.page,'actual-muloqot-desktop.png');await snap(b.page,'actual-muloqot-mobile-room.png');
  await b.page.setViewportSize({width:393,height:500});
  const composer=await b.page.locator('.chat-composer').boundingBox();
  check(composer&&composer.y+composer.height<=502,'mobile composer stays in reduced visual viewport');
  await snap(b.page,'actual-muloqot-mobile-compact.png');
  await call(a.page,'/api/chat/rooms/GROUP/'+room+'/messages/'+first.id,'DELETE');
  await b.page.locator('#chat-messages-box').getByText('Salom! Sakura Dusk sinovi boshlandi.',{exact:true}).waitFor({state:'detached',timeout:15000});
  check(true,'real scoped deletion removes visible message');
  await call(a.page,'/api/chat/rooms/groups/'+room+'/members/'+b.id,'DELETE');
  await send(a.page,'A’zolik tugagandan keyingi xabar');
  await b.page.locator('#chat-room-alert').waitFor({state:'visible',timeout:15000});
  check(await b.page.locator('#chat-msg-input').isDisabled(),'revoked mobile room disables composition');
  await b.page.waitForTimeout(1800);
  check(await b.page.locator('#chat-messages-box').getByText('A’zolik tugagandan keyingi xabar',{exact:true}).count()===0,'revoked mobile membership receives no private message');
  check(errors.length===0,'no browser JS errors');
  console.log('REAL UI checks passed: '+passed);
}catch(e){for(const [i,c] of browser.contexts().entries())for(const [j,p] of c.pages().entries()){await snap(p,'diagnostic-'+i+'-'+j+'.png').catch(()=>{});console.log('Diagnostic',i,j,await p.locator('body').innerText().then(t=>t.slice(0,500)).catch(()=>''));}console.log('JS errors',errors);throw e;}finally{await browser.close();}
