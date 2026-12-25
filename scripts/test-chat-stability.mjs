// Read-only end-to-end browser fixture for embedded /app/. All API and STOMP
// traffic is handled in memory; no production network, credentials or writes.
// PLAYWRIGHT_MODULE=/abs/path/playwright/index.mjs SORTABLE_JS=/abs/path/Sortable.min.js CHROME=/path/to/chrome node scripts/test-web-stability.mjs
import assert from 'node:assert/strict';
import { createServer } from 'node:http';
import { once } from 'node:events';
import { readFile, realpath } from 'node:fs/promises';
import { join, sep, extname, resolve } from 'node:path';
import { pathToFileURL } from 'node:url';
const { chromium } = await import(process.env.PLAYWRIGHT_MODULE
  ? pathToFileURL(resolve(process.env.PLAYWRIGHT_MODULE)) : 'playwright');
const apk=Boolean(process.env.APK_PUBLIC);
const root = await realpath(process.env.APK_PUBLIC || process.env.WEB_STATIC || 'src/main/resources/static');
const sortable = await readFile(process.env.SORTABLE_JS || 'node_modules/sortablejs/Sortable.min.js');
const types = {'.html':'text/html','.js':'text/javascript','.css':'text/css','.json':'application/json',
  '.woff2':'font/woff2','.webp':'image/webp','.png':'image/png','.svg':'image/svg+xml'};
const server = createServer(async(req,res)=>{
  try {
    const path = decodeURIComponent(new URL(req.url,'http://127.0.0.1').pathname);
    const file = await realpath(join(root,path,path.endsWith('/')?'index.html':''));
    if (!file.startsWith(root+sep)) throw Error('outside static root');
    res.writeHead(200,{'Content-Type':types[extname(file)] || 'application/octet-stream'});
    res.end(await readFile(file));
  } catch { res.writeHead(404).end(); }
});
server.listen(0,'127.0.0.1'); await once(server,'listening');
const origin='http://127.0.0.1:'+server.address().port;
const browser=await chromium.launch({executablePath:process.env.CHROME||undefined,args:['--no-sandbox']});
const user={id:'u1',name:'sinov',fullName:'Sinovchi',role:'USER',telegramLinked:true,credentialsConfigured:true,statusNickname:'Okaxon'};
const wsList=[{id:'w1',title:'Jamoa',role:'OWNER'},{id:'w2',title:'Ikkinchi',role:'OWNER'}];
const col=(id,done=false)=>({id:id+(done?'-done':'-todo'),title:done?'Bajarildi':'Rejada',isDone:done,wipLimit:done?null:3});
const task=(id,title,workspace='w1')=>({id,title,publicId:'CH-'+id,workspaceId:workspace,columnId:workspace+'-todo',
  priority:'HIGH',lexoRank:id,assignees:[user],directions:[{id:'dir1',name:'Backend'}],labels:[{id:'label1',name:'Test'}],sprintId:'sprint1'});
const pageOf=content=>({content,number:0,totalPages:1,totalElements:content.length});
const summary=n=>({totalTasks:n,doneTasks:2,todoTasks:3,inProgressTasks:n-5,completionPercentage:29,workload:[]});
const wrap=data=>({success:true,message:'ok',data});
const gate=()=>{let release;const promise=new Promise(r=>release=r);return{release,promise};};
const delay=ms=>new Promise(r=>setTimeout(r,ms));
const fixtureToken='fixture.'+Buffer.from(JSON.stringify({exp:Math.floor(Date.now()/1000)+86400})).toString('base64url')+'.fixture';
const session={token:fixtureToken,refreshToken:'fixture-refresh'};
let failed=0;
async function check(name,fn){
  if(process.env.CHAT_TEST_MATCH&&!name.includes(process.env.CHAT_TEST_MATCH))return;
  try { await fn(); console.log('PASS',name); }
  catch(e){ failed++; console.error('FAIL',name,e.message); }
}
async function setup(mobile){
  const context=await browser.newContext({viewport:mobile?{width:393,height:851}:{width:1440,height:900},
    isMobile:mobile,hasTouch:mobile,reducedMotion:'reduce',serviceWorkers:'block',locale:'uz-UZ'});
  const tasks=[task('one','Birinchi'),task('two','Ikkinchi')], routes=[], calls=[], errors=[];
  let signedIn=false,me={...user},socket=null;
  const peerA={id:'a',name:'aziz',fullName:'Aziz',online:true};
  const peerB={id:'b',name:'madina',fullName:'Madina',online:false};
  const msg=(id,from='a',to='u1',content=id)=>({id,senderId:from,senderName:from,senderFullName:from,recipientId:to,content,type:to?'DIRECT':'PUBLIC',createdAt:'2026-12-25T01:00:00',readCount:0,reactions:[],attachments:[]});
  const chats={public:Array.from({length:80},(_,i)=>msg('pub'+(i+1),'a',null)),a:Array.from({length:80},(_,i)=>msg('a'+(i+1))),b:[msg('b1','b')]};
  chats.public.push({...msg('file-only','a',null,''),attachments:[{id:'att1',fileUrl:'/api/files/chat-attachments/fixture.png',fileType:'image/png',fileSize:23}]});
  const roomMessages={GROUP:{g1:[{...msg('group1','b',null,'Sakura jamoasi xabari'),type:'GROUP',roomId:'g1',blockedSender:false},{...msg('group2','a',null,'Bloklangan matn'),type:'GROUP',roomId:'g1',blockedSender:true}]},WORKSPACE:{w1:[{...msg('work1','a',null,'Ish maydoni xabari'),type:'WORKSPACE',roomId:'w1'}]}};
  const settings={title:'Sakura Design',description:'Dizayn',publicGroup:true,approvalRequired:false,fullHistory:true,memberWrite:true,memberFiles:true,memberReactions:true,memberInvite:false,memberPin:false};
  const group={id:'g1',ownerId:'u1',settings},access={owner:true,rights:31,canWrite:true,canFiles:true,canReact:true,canInvite:true,canPin:true};
  const preferences=new Map(),pins=new Map(),readScopes=new Set(),subscriptions=[];
  const contacts=[peerA],convs=[{user:peerA,lastMessage:chats.a.at(-1),unreadCount:3},{user:peerB,lastMessage:chats.b[0],unreadCount:1}];
  tasks[1].columnId='w1-done';
  tasks.push({...task('arch','Archived'),isArchived:true});
  await context.route('**/*',async route=>{
    const req=route.request(), url=new URL(req.url());
    if(url.origin!==origin){
      if(url.hostname==='cdn.jsdelivr.net' && url.pathname==='/npm/sortablejs@1.15.2/Sortable.min.js')
        return route.fulfill({body:sortable,contentType:'text/javascript'});
      if(url.hostname==='fonts.googleapis.com')return route.fulfill({body:'',contentType:'text/css'});
      if(url.hostname==='fonts.gstatic.com')return route.abort();
      return route.abort('blockedbyclient');
    }
    if(url.pathname==='/app/mobile.js') return route.fulfill({contentType:'text/javascript',body:`window.Mobile={origin:location.origin,lite:true,awake:true,prepare:async()=>{window.browserSession={available:()=>false,save:async s=>s.token,resume:async()=>{throw Error('AUTH')},purge:()=>{},logout:async()=>{}}},attach:async()=>{},request:(p,o)=>fetch(p,o),socket:()=>new WebSocket(location.origin.replace('http','ws')+'/ws'),open:()=>{},haptic:()=>{},back:()=>{},files:{}};`});
    if(!url.pathname.startsWith('/api/')) return route.continue();
    const p=url.pathname,method=req.method();
    calls.push({path:p,method,body:req.postData()});
    const ok=data=>route.fulfill({json:wrap(data)});
    const err=()=>route.fulfill({status:503,json:{message:'Fixture vaqtincha ishlamayapti'}});
    if(p==='/api/v2/auth/login'&&method==='POST'){signedIn=true;return ok({session});}
    if(p==='/api/auth/browser/bind'&&method==='POST'){assert.equal(req.postDataJSON()?.token,fixtureToken);return ok({token:fixtureToken});}
    if(p==='/api/auth/browser/resume'&&method==='POST')return ok({token:fixtureToken});
    if(p==='/api/auth/browser/logout'&&method==='POST'){signedIn=false;return ok(null);}
    if(!signedIn||req.headers().authorization!=='Bearer '+fixtureToken){errors.push('Unexpected auth '+method+' '+p);return route.fulfill({status:401,json:{}});}
    const entry=routes.find(r=>r.match(p,method));
    if(entry)return entry.run({route,ok,err,p});
    if(p==='/api/me')return ok(me);
    if(p==='/api/profiles/me')return ok({id:me.id,owner:true,name:me.name,fullName:me.fullName,statusNickname:me.statusNickname,stats:{assigned:0,done:0,focusSessions:0},relations:{followers:0,followingCount:0,friends:0},visibility:{}});
    if(p==='/api/xp/me')return ok({enabled:false,lifetimeXp:0,availableXp:0,adminBonusXp:0,level:null,achievements:[]});
    if(p==='/api/xp/me/shop')return ok({availableXp:0,items:[],inventory:[]});

    if(p==='/api/v2/auth/2fa')return ok({enabled:false,channels:['TELEGRAM','GMAIL']});
    if(p==='/api/v1/config/public')return ok({botUsername:'fixture_bot'});
    if(p==='/api/notifications')return ok(pageOf([]));
    if(p==='/api/timers/active')return ok(null);
    if(p==='/api/workspaces')return ok(pageOf(wsList));
    if(p==='/api/contacts'&&method==='GET')return ok(contacts);
    if(p==='/api/chat/conversations')return ok(convs);
    if(p==='/api/chat/conversations/unified'){
      const rows=[{kind:'PUBLIC',key:'global',title:'Umumiy xona',lastPreview:'Salom',unread:0},...convs.map(c=>({kind:'DIRECT',key:c.user.id,title:c.user.fullName,lastPreview:c.lastMessage.content,lastMessageId:c.lastMessage.id,lastMessageAt:c.lastMessage.createdAt,unread:c.unreadCount})),{kind:'GROUP',key:'g1',title:'Sakura Design',lastPreview:'Yangi dizayn',lastMessageId:roomMessages.GROUP.g1.at(-1)?.id,lastMessageAt:roomMessages.GROUP.g1.at(-1)?.createdAt,unread:readScopes.has('GROUP/g1')?0:2},{kind:'WORKSPACE',key:'w1',title:'Backend jamoasi',lastPreview:'CI yashil',lastMessageId:roomMessages.WORKSPACE.w1.at(-1)?.id,lastMessageAt:roomMessages.WORKSPACE.w1.at(-1)?.createdAt,unread:readScopes.has('WORKSPACE/w1')?0:3}].map(r=>({...r,pinned:false,archived:false,notificationMode:r.kind==='PUBLIC'?'MUTED':'ALL',...(preferences.get(r.kind+'/'+r.key)||{})}));
      const kind=url.searchParams.get('kind')||'ALL',archived=url.searchParams.get('archived')==='true',unreadOnly=url.searchParams.get('unreadOnly')==='true';
      const items=rows.filter(r=>(kind==='ALL'||r.kind===kind)&&r.archived===archived&&(!unreadOnly||r.unread)&&(!url.searchParams.get('query')||r.title.toLowerCase().includes(url.searchParams.get('query').toLowerCase()))).sort((a,b)=>Number(b.pinned)-Number(a.pinned));
      return ok({items,hasMore:false,nextOffset:items.length});
    }
    const state=/^\/api\/chat\/state\/(PUBLIC|DIRECT|GROUP|WORKSPACE)\/([^/]+)(?:\/(.*))?$/.exec(p);
    if(state){const [,kind,key,action]=state;const k=kind+'/'+key;
      if(action==='preferences'&&method==='PUT'){preferences.set(k,req.postDataJSON());return ok({preferences:preferences.get(k)});}
      if(action==='read'&&method==='PUT'){readScopes.add(k);const row=convs.find(c=>kind==='DIRECT'&&c.user.id===key);if(row)row.unreadCount=0;return ok({lastReadId:req.postDataJSON().messageId,lastReadAt:'2026-12-25T01:00:00',preferences:preferences.get(k)||{pinned:false,archived:false,notificationMode:'ALL'}});}
      if(action?.startsWith('readers/'))return ok(pageOf([peerA]));
      return ok({preferences:preferences.get(k)||{pinned:false,archived:false,notificationMode:'ALL'}});
    }
    const tools=/^\/api\/chat\/tools\/(PUBLIC|DIRECT|GROUP|WORKSPACE)\/([^/]+)\/(pin|reports)(?:\/(.*))?$/.exec(p);
    if(tools){const k=tools[1]+'/'+tools[2];if(tools[3]==='pin'){if(method==='PUT')pins.set(k,req.postDataJSON().messageId);if(method==='DELETE')pins.delete(k);return ok(pins.get(k)||null);}return ok(method==='GET'?pageOf([]):null);}
    if(p==='/api/chat/blocks')return ok(pageOf([]));
    if(p==='/api/chat/capabilities')return ok({canModeratePublic:false});
    if(p.startsWith('/api/chat/blocks/')&&['PUT','DELETE'].includes(method))return ok(null);
    if(p==='/api/chat/rooms/groups/g1')return ok({group,access});
    if(p==='/api/chat/rooms/groups/g1/members')return ok(pageOf([{userId:'u1',name:'sinov',fullName:'Sinovchi',role:'OWNER',rights:31},{userId:'a',name:'aziz',fullName:'Aziz',role:'MEMBER',rights:0}]));
    if(p==='/api/chat/rooms/groups/g1/requests')return ok(pageOf([{userId:'b',name:'madina',fullName:'Madina',role:'MEMBER',state:'REQUESTED',rights:0}]));
    if(p==='/api/chat/rooms/groups/discover'||p==='/api/chat/rooms/groups/invitations')return ok(pageOf([group]));
    if(p==='/api/chat/rooms/groups'&&method==='POST')return ok({...group,settings:req.postDataJSON()});
    if(/^\/api\/chat\/rooms\/groups\/g1\//.test(p)&&method!=='GET')return ok(null);
    const room=/^\/api\/chat\/rooms\/(GROUP|WORKSPACE)\/([^/]+)\/messages(?:\/([^/]+))?(?:\/(reactions))?$/.exec(p);
    if(room){const [,kind,key,id,action]=room,rows=roomMessages[kind][key]||[];
      if(method==='GET'){if(id){const m=rows.find(m=>m.id===id);return m?ok(m):route.fulfill({status:404,json:{message:'Not found'}});}const q=url.searchParams.get('query')||'';return ok(pageOf([...rows].reverse().filter(m=>!q||m.content.includes(q))));}
      if(method==='POST'&&!id){const body=req.postDataJSON(),m={...msg('room-sent'+rows.length,'u1',null,body.content),type:kind,roomId:key,attachments:body.attachments||[],blockedSender:false};rows.push(m);return ok(m);}
      if(method==='DELETE'){const i=rows.findIndex(m=>m.id===id);if(i>=0)rows.splice(i,1);return ok(null);}
      if(method==='PUT'){const m=rows.find(m=>m.id===id);m.content=req.postDataJSON().content;return ok(m);}
      if(action==='reactions'){const m=rows.find(m=>m.id===id);m.reactions=[{emoji:req.postDataJSON().emoji,userId:'u1'}];return ok(m);}
    }
    if(p==='/api/chat/users')return ok([peerA,peerB]);
    if(p==='/api/chat/users/search')return ok(pageOf([peerA,peerB].filter(u=>u.name.includes((url.searchParams.get('query')||'').replace(/^@/,'')))));
    if(p==='/api/chat/public/search')return ok(pageOf(chats.public.filter(m=>m.content.includes(url.searchParams.get('q')||''))));
    if(/^\/api\/chat\/direct\/(a|b)\/search$/.test(p))return ok(pageOf(chats[p.split('/')[4]].filter(m=>m.content.includes(url.searchParams.get('q')||''))));
    if(p==='/api/files/upload'&&method==='POST')return ok({fileUrl:'/api/files/chat-attachments/uploaded.txt',fileType:'text/plain',fileSize:5});
    if(p==='/api/chat/public'||/^\/api\/chat\/direct\/(a|b)$/.test(p)){
      const key=p.endsWith('/public')?'public':p.slice(p.lastIndexOf('/')+1);
      if(method==='GET'){const page=Number(url.searchParams.get('page')||0),size=Number(url.searchParams.get('size')||40),content=[...chats[key]].reverse();
        return ok({content:content.slice(page*size,(page+1)*size),number:page,totalPages:Math.ceil(content.length/size),totalElements:content.length});}
      if(method==='POST'){const body=req.postDataJSON(),m={...msg('sent'+(chats[key].length+1),'u1',key==='public'?null:key,body.content),attachments:body.attachments||[]};
        chats[key].push(m);return ok(m);}
    }
    if(p==='/api/chat/direct'&&method==='POST'){const body=req.postDataJSON(),key=body.recipientId,m={...msg('sent'+(chats[key].length+1),'u1',key,body.content),attachments:body.attachments||[]};chats[key].push(m);return ok(m);}
    if(/^\/api\/chat\/direct\/(a|b)\/read-all$/.test(p)){const row=convs.find(c=>c.user.id===p.split('/')[4]),count=row?.unreadCount||0;if(row)row.unreadCount=0;return ok(count);}
    if(/^\/api\/chat\/messages\/.+$/.test(p)&&method==='DELETE')return ok(null);
    if(p.startsWith('/api/files/chat-attachments/'))return route.fulfill({body:'synthetic',contentType:'application/octet-stream'});
    if(method!=='GET'){errors.push('Unexpected write '+method+' '+p);return route.fulfill({status:500,json:{}});}
    const m=/^\/api\/workspaces\/(w1|w2)\/(.*)$/.exec(p);
    if(m){
      const [,w,sub]=m;
      if(sub==='columns')return ok([col(w),col(w,true)].map(c=>({...c,tasks:tasks.filter(t=>t.columnId===c.id)})));
      if(sub==='members')return ok([user]);
      if(sub==='labels')return ok([{id:'label1',name:'Test'}]);
      if(sub==='directions')return ok([{id:'dir1',name:'Backend'}]);
      if(sub==='sprints')return ok([{id:'sprint1',name:'Sprint',status:'ACTIVE'}]);
      if(sub==='reports/summary')return ok(summary(w==='w1'?7:22));
      if(sub==='sprints/velocity')return ok({sprints:[]});
      if(sub==='activities')return ok(pageOf([]));
      if(sub.endsWith('/worklogs')||sub.endsWith('/subtasks'))return ok([]);
    }
    if(/^\/api\/tasks\/(one|two)\/(checklists|subtasks|worklogs|attachments)$/.test(p))return ok([]);
    if(/^\/api\/tasks\/(one|two)\/(comments|activities)$/.test(p))return ok(pageOf([]));
    if(/^\/api\/tasks\/(one|two)\/dependencies$/.test(p))return ok({blocking:[],blockedBy:[]});
    errors.push('Unknown API '+method+' '+p);return route.fulfill({status:500,json:{message:'Unexpected fixture route'}});
  });
  await context.routeWebSocket(/.*/,ws=>{
    socket=ws;
    if(socket.url()!==origin.replace('http:','ws:')+'/ws'){errors.push('Unexpected WS');return socket.close();}
    socket.onMessage(frame=>{subscriptions.push(frame);if(frame.startsWith('CONNECT\n'))socket.send('CONNECTED\nversion:1.2\nheart-beat:0,0\n\n\0');});
  });
  const page=await context.newPage();page.setDefaultTimeout(6000);
  page.on('pageerror',error=>errors.push('Page error: '+error.message));
  async function login(){
    await page.goto(origin+(apk?'/':'/app/')+'#login');
    await page.locator('#login-username').fill('sinov');
    await page.locator('#login-password').fill('Fixture123');
    await page.locator('#btn-auth-submit').click();
  }
  async function ready(timeout=12000){
    await page.locator('.list[data-col="w1-todo"] .card[data-id="one"]').waitFor({timeout});
    await page.locator('#loader').waitFor({state:'hidden',timeout});
  }
  async function tab(name){await page.locator((mobile?'.tab-btn':'.nav-item')+'[data-tab="'+name+'"]').click();}
  async function finish(){assert.deepEqual(errors,[]);await context.close();}
  function emit(destination,data){socket.send('MESSAGE\ndestination:'+destination+'\n\n'+JSON.stringify(data)+'\0');}
  return{context,page,tasks,routes,calls,errors,login,ready,tab,finish,emit,chats,msg,convs,contacts,roomMessages,subscriptions,preferences,pins,readScopes,setMe:v=>{me=v;}};
}


async function withChat(name,fn,mobile=true){
 await check(name,async()=>{
  const f=await setup(mobile);
  try{await f.login();await f.ready();await f.tab('chat');await f.page.locator('[data-chat-kind="PUBLIC"][data-chat-key="global"] .chat-select-user').click();await f.page.locator('[data-message-id="file-only"]').waitFor();await fn(f);assert.deepEqual(f.errors,[]);}
  finally{await f.context.close();}
 });
}
try{
 await withChat('PUBLIC scope is global, not private team chat',async({page})=>{
   assert.match(await page.locator('#chat-room-subtitle').innerText(),/barcha tizim/i);
 });
 await withChat('IME Enter must not send incomplete text',async({page,calls})=>{
   await page.locator('#chat-msg-input').fill('Composing');
   await page.locator('#chat-msg-input').dispatchEvent('keydown',{key:'Enter',isComposing:true,bubbles:true});
   await page.waitForTimeout(150);
   assert.equal(calls.filter(c=>c.method==='POST'&&c.path==='/api/chat/public').length,0);
 });
 await withChat('Attachment-only message renders a usable protected attachment',async({page})=>{
   assert.equal(await page.locator('[data-message-id="file-only"] [data-action="chat-file-download"]').count(),1);
 });
 await withChat('File-only composer uses existing upload and sends once',async(f)=>{
   const {page,calls}=f;
   await page.locator('#chat-file-input').setInputFiles({name:'fixture.txt',mimeType:'text/plain',buffer:Buffer.from('hello')});
   await page.locator('[data-action=send-chat-msg]').click();
   await page.locator('[data-message-id^=sent] [data-action=chat-file-download]').waitFor();
   assert.equal(calls.filter(c=>c.path==='/api/files/upload'&&c.method==='POST').length,1);
   assert.equal(calls.filter(c=>c.path==='/api/chat/public'&&c.method==='POST').length,1);
 });
 await withChat('Search uses the existing scoped endpoint without changing the chat history',async(f)=>{
   const {page,calls}=f;await page.locator('[data-action=search-chat]').click();
   await page.locator('#chat-search-input').fill('pub77');await page.locator('#chat-search-submit').click();
   await page.locator('#chat-search-results').getByText('pub77',{exact:true}).waitFor();
   assert.equal(calls.filter(c=>c.path==='/api/chat/public/search').length,1);
 });
 await withChat('Code text retains issue IDs literally',async({page})=>{
   const fmt=await page.evaluate(()=>formatChatMessageContent('```js\nCH-123\n```'));
   assert.doesNotMatch(fmt,/chat-task-tag/);
   assert.match(fmt,/CH-123/);
 });
 await withChat('Burst realtime messages append without history reload and preserve old page',async(f)=>{
   const {page,calls,chats,msg}=f;
   await page.locator('[data-older]').click();await page.locator('[data-message-id="pub2"]').waitFor();
   const before=calls.filter(c=>c.method==='GET'&&c.path==='/api/chat/public').length;
   for(let i=0;i<5;i++){const m=msg('new'+i,'a',null,'New '+i);chats.public.push(m);f.emit('/topic/public-chat',m);}
   await page.locator('[data-message-id="new4"]').waitFor();
   assert.equal(await page.locator('[data-message-id="pub2"]').count(),1);
   assert.equal(calls.filter(c=>c.method==='GET'&&c.path==='/api/chat/public').length,before);
 });
 await withChat('Conversation remains visible when contacts fail',async(f)=>{
   const {page,routes}=f;routes.push({match:(p,m)=>p==='/api/contacts'&&m==='GET',run:({err})=>err()});
   await page.locator('[data-action=chat-back]').click();await page.locator('[data-action=chat-channel][data-channel=direct]').click();
   await page.getByText('Madina',{exact:false}).first().waitFor();
   assert.match(await page.locator('#chat-users-list').innerText(),/Madina/);
 });
 await withChat('Direct history load failure never marks unread as read',async(f)=>{
   const {page,routes,calls}=f;
   await page.locator('[data-action=chat-back]').click();await page.locator('[data-action=chat-channel][data-channel=direct]').click();
   await page.getByText('Aziz',{exact:false}).first().waitFor();
   routes.push({match:(p,m)=>p==='/api/chat/direct/a'&&m==='GET',run:({err})=>err()});
   await page.locator('.chat-user-item').filter({hasText:'Aziz'}).locator('.chat-select-user').click();await page.waitForTimeout(350);
   assert.equal(calls.filter(c=>c.path==='/api/chat/state/DIRECT/a/read').length,0);
 });
 await withChat('Unified rows and scoped group subscription; blocked content initially collapsed',async(f)=>{
   const {page,calls,subscriptions,roomMessages}=f;
   await page.locator('[data-action=chat-back]').click();await page.locator('[data-chat-kind=GROUP][data-chat-key=g1] .chat-select-user').click();
   await page.locator('[data-message-id=group1]').waitFor();assert.equal(await page.locator('[data-message-id=group2] .cb-content').isVisible(),false);
   assert.ok(subscriptions.some(s=>s.includes('/topic/chat-room/GROUP/g1')));
   await page.locator('#chat-msg-input').fill('Salom guruh');await page.locator('[data-action=send-chat-msg]').click();await page.locator('[data-message-id^=room-sent]').waitFor();
   const sent=calls.find(c=>c.path==='/api/chat/rooms/GROUP/g1/messages'&&c.method==='POST');assert.ok(JSON.parse(sent.body).clientMessageId);
   const before=calls.filter(c=>c.path==='/api/chat/rooms/GROUP/g1/messages'&&c.method==='GET').length;
   for(let i=0;i<5;i++)f.emit('/topic/chat-room/GROUP/g1',{type:'ROOM_CHANGED',data:{kind:'GROUP',roomId:'g1'}});
   await page.waitForTimeout(450);
   assert.equal(calls.filter(c=>c.path==='/api/chat/rooms/GROUP/g1/messages'&&c.method==='GET').length,before+1);
   await page.locator('[data-action=chat-back]').click();await page.locator('[data-chat-kind=WORKSPACE][data-chat-key=w1] .chat-select-user').click();await page.locator('[data-message-id=work1]').waitFor();
   const groupHistory=calls.filter(c=>c.path==='/api/chat/rooms/GROUP/g1/messages'&&c.method==='GET').length;
   f.emit('/topic/chat-room/GROUP/g1',{type:'ROOM_CHANGED',data:{kind:'GROUP',roomId:'g1'}});await page.waitForTimeout(250);assert.ok(await page.locator('[data-message-id=work1]').count());assert.equal(await page.locator('[data-message-id=group1]').count(),0);assert.equal(calls.filter(c=>c.path==='/api/chat/rooms/GROUP/g1/messages'&&c.method==='GET').length,groupHistory);
 });
 await withChat('Scoped point edit/delete updates a loaded message without reloading room history',async(f)=>{
   const {page,calls,roomMessages}=f;await page.locator('[data-action=chat-back]').click();await page.locator('[data-chat-kind=GROUP][data-chat-key=g1] .chat-select-user').click();await page.locator('[data-message-id=group1]').waitFor();
   const before=calls.filter(c=>c.path==='/api/chat/rooms/GROUP/g1/messages'&&c.method==='GET').length;
   roomMessages.GROUP.g1[0].content='Tahrirlangan eski xabar';
   for(let i=0;i<5;i++)f.emit('/topic/chat-room/GROUP/g1',{type:'ROOM_CHANGED',data:{kind:'GROUP',roomId:'g1',messageId:'group1',action:'EDITED'}});
   await page.locator('[data-message-id=group1]').getByText('Tahrirlangan eski xabar').waitFor();
   assert.equal(calls.filter(c=>c.path==='/api/chat/rooms/GROUP/g1/messages/group1'&&c.method==='GET').length,1);
   assert.equal(calls.filter(c=>c.path==='/api/chat/rooms/GROUP/g1/messages'&&c.method==='GET').length,before);
   roomMessages.GROUP.g1.shift();f.emit('/topic/chat-room/GROUP/g1',{type:'ROOM_CHANGED',data:{kind:'GROUP',roomId:'g1',messageId:'group1',action:'DELETED'}});
   await page.locator('[data-message-id=group1]').waitFor({state:'detached'});
 });
 await withChat('Unified directory preferences persist; group draft not mixed with workspace',async(f)=>{
   const {page,calls}=f;await page.locator('[data-action=chat-back]').click();
   const group=page.locator('[data-chat-kind=GROUP][data-chat-key=g1]');await group.locator('.chat-row-menu').click();await page.locator('#chat-pref-pin').click();
   await page.waitForFunction(()=>document.querySelector('[data-chat-kind=GROUP]')?.classList.contains('pinned'));
   await group.locator('.chat-select-user').click();await page.locator('#chat-msg-input').fill('draft group');await page.locator('[data-action=chat-back]').click();
   await page.locator('[data-chat-kind=WORKSPACE][data-chat-key=w1] .chat-select-user').click();assert.equal(await page.locator('#chat-msg-input').inputValue(),'');
   await page.locator('[data-action=chat-back]').click();await group.locator('.chat-select-user').click();assert.equal(await page.locator('#chat-msg-input').inputValue(),'draft group');
 });
 await withChat('Profile and public/direct current layout sample screenshots',async(f)=>{
  const {page}=f;
  if(!process.env.CHAT_ARTIFACTS)return;
  await page.screenshot({path:process.env.CHAT_ARTIFACTS+'/chat-public.png'});
  await page.locator('[data-action=chat-back]').click();await page.locator('[data-action=chat-channel][data-channel=direct]').click();
  await page.locator('.chat-user-item').filter({hasText:'Aziz'}).locator('.chat-select-user').click();
  await page.locator('[data-message-id="a80"]').waitFor();await page.locator('.chat-user-item').filter({hasText:'Aziz'}).locator('.chat-user-unread').waitFor({state:'hidden'});await page.screenshot({path:process.env.CHAT_ARTIFACTS+'/chat-direct.png'});
  await page.locator('[data-action=chat-back]').click();await f.tab('profile');await page.locator('#prof-fullname-input').waitFor();await page.waitForFunction(()=>!document.querySelector('[data-action=save-profile]')?.disabled);assert.equal(await page.evaluate(()=>[...document.querySelectorAll('#prof-fullname-input,#prof-name-input')].every(e=>{const b=e.getBoundingClientRect();return b.left>=0&&b.right<=innerWidth;})),true);await page.screenshot({path:process.env.CHAT_ARTIFACTS+'/profile-current.png',fullPage:true});
 });
 await check('Actual mobile list, room, light and reduced viewport match Sakura Dusk II',async()=>{
   if(!process.env.CHAT_ARTIFACTS)return;
   const f=await setup(true);
   try{f.roomMessages.WORKSPACE.w1=[
    {...f.msg('visual-1','a',null,'Assalomu alaykum! Yangi chat tizimi uchun API tayyor.'),type:'WORKSPACE',roomId:'w1',senderFullName:'Aziz'},
    {...f.msg('visual-2','b',null,'Takliflar va profilga o‘tish ham juda qulay bo‘libdi ✨'),type:'WORKSPACE',roomId:'w1',senderFullName:'Madina'},
    {...f.msg('visual-3','u1',null,'Avval N+1 va xavfsizlik testlarini tekshiramiz.'),type:'WORKSPACE',roomId:'w1',senderFullName:'Sinovchi'},
    {...f.msg('visual-4','a',null,'CI yashil. Guruhga kirish huquqlari ham tekshirildi!'),type:'WORKSPACE',roomId:'w1',senderFullName:'Aziz'}
   ];
   await f.login();await f.ready();await f.tab('chat');
   await f.page.locator('[data-chat-kind=WORKSPACE][data-chat-key=w1]').waitFor();
   await f.page.screenshot({path:process.env.CHAT_ARTIFACTS+'/muloqot-mobile-list.png'});
   await f.page.locator('[data-chat-kind=WORKSPACE][data-chat-key=w1] .chat-select-user').click();await f.page.locator('[data-message-id=visual-4]').waitFor();
   await f.page.screenshot({path:process.env.CHAT_ARTIFACTS+'/muloqot-mobile-room.png'});
   await f.page.locator('#chat-msg-input').fill('Xabar yozilmoqda…');await f.page.setViewportSize({width:393,height:500});await f.page.waitForTimeout(150);
   const composer=await f.page.locator('.chat-composer').boundingBox();assert.ok(composer.y+composer.height<=501);await f.page.screenshot({path:process.env.CHAT_ARTIFACTS+'/muloqot-mobile-compact.png'});
   await f.page.setViewportSize({width:393,height:851});await f.page.locator('[data-action=chat-back]').click();await f.page.locator('[data-action=chat-theme]').click();await f.page.locator('[data-chat-kind=WORKSPACE][data-chat-key=w1] .chat-select-user').click();await f.page.locator('[data-message-id=visual-4]').waitFor();await f.page.screenshot({path:process.env.CHAT_ARTIFACTS+'/muloqot-mobile-light.png'});
   assert.deepEqual(f.errors,[]);
   }finally{await f.context.close();}
 });
 await check('Correction: desktop shell tone and compact rail isolated to Muloqot, board tools preserved',async()=>{
   const f=await setup(false);try{await f.login();await f.ready();const {page}=f,sidebar=page.locator('.sidebar'),header=page.locator('#main-header');
   const boardWidth=(await sidebar.boundingBox()).width,original=await sidebar.evaluate(el=>getComputedStyle(el).backgroundColor);
   await f.tab('chat');await page.locator('[data-chat-kind=GROUP]').waitFor();
   assert.ok((await sidebar.boundingBox()).width<=80,'compact global rail');
   assert.notEqual(await sidebar.evaluate(el=>getComputedStyle(el).backgroundColor),original,'chat dark shell');
   assert.equal(await header.evaluate(el=>getComputedStyle(el).backgroundColor),await sidebar.evaluate(el=>getComputedStyle(el).backgroundColor),'cohesive header/sidebar');
   for(const selector of ['.sidebar-ws-box','#board-sprint-select','.header-new-task-btn','#btn-hero-toggle','#btn-refresh','#btn-theme-toggle'])assert.equal(await page.locator(selector).isVisible(),false,selector);
   for(const selector of ['#live-indicator','#header-profile-btn','#main-header [data-action=open-notifications]'])assert.equal(await page.locator(selector).isVisible(),true,selector);
   assert.equal(await page.locator('#chat-dev-bar').isVisible(),false);
   await page.locator('[data-action=chat-quick-toggle]').click();assert.equal(await page.locator('#chat-dev-bar').isVisible(),true);
   await page.locator('#chat-msg-input').fill('Draft');await page.locator('#chat-dev-bar [data-action=send-quick-dev-msg]').first().click();assert.match(await page.locator('#chat-msg-input').inputValue(),/Draft.*API tayyor/);assert.equal(await page.locator('#chat-dev-bar').isVisible(),false);
   await page.locator('[data-action=chat-theme]').click();await page.waitForFunction(()=>document.getElementById('app-shell').dataset.chatTone==='light');await page.waitForFunction(()=>getComputedStyle(document.querySelector('.sidebar')).backgroundColor!=='rgb(24, 27, 49)');assert.notEqual(await sidebar.evaluate(el=>getComputedStyle(el).backgroundColor),'rgb(24, 27, 49)');
   await page.locator('.nav-item[data-tab=board]').click();await page.waitForFunction(()=>!document.getElementById('app-shell').classList.contains('muloqot-active'));await page.waitForFunction(width=>Math.round(document.querySelector('.sidebar').getBoundingClientRect().width)===width,Math.round(boardWidth));assert.equal((await sidebar.boundingBox()).width,boardWidth);assert.equal(await sidebar.evaluate(el=>getComputedStyle(el).backgroundColor),original);assert.equal(await page.locator('.header-new-task-btn').isVisible(),true);assert.equal(await page.locator('#btn-hero-toggle').isVisible(),true);assert.equal(await page.locator('#board-sprint-select').isVisible(),true);
   assert.deepEqual(f.errors,[]);
   }finally{await f.context.close();}
 });
 await check('Correction: mobile chat list keeps bell and connection, room has optional quick statuses',async()=>{
   const f=await setup(true);try{await f.login();await f.ready();await f.tab('chat');const {page}=f;
   await page.locator('[data-chat-kind=GROUP]').waitFor();
   assert.equal(await page.locator('#chat-mobile-notifications').isVisible(),true);assert.equal(await page.locator('#chat-mobile-live').isVisible(),true);
   assert.equal(await page.locator('.tab-btn[data-tab=profile]').isVisible(),true);
   await page.locator('[data-chat-kind=GROUP] .chat-select-user').click();await page.locator('[data-message-id=group1]').waitFor();await page.waitForFunction(()=>!document.querySelector('#chat-msg-input').disabled);
   await page.locator('[data-action=chat-quick-toggle]').click();assert.equal(await page.locator('#chat-dev-bar').isVisible(),true);
   await page.locator('#chat-dev-bar [data-action=send-quick-dev-msg]').first().click();assert.equal(await page.locator('#chat-dev-bar').isVisible(),false);
   assert.match(await page.locator('#chat-msg-input').inputValue(),/API tayyor/);assert.deepEqual(f.errors,[]);
   }finally{await f.context.close();}
 });
 await check('Correction: read ack prevents stale directory unread resurrection, requests coalesce',async()=>{
   const f=await setup(false);try{await f.login();await f.ready();await f.tab('chat');const {page,calls,routes}=f;
   const group=page.locator('[data-chat-kind=GROUP][data-chat-key=g1]');await group.locator('.chat-user-unread').waitFor();
   const readGate=gate(),listGate=gate();let readStarted=false,listStarted=false;
   routes.push({match:(p,m)=>p==='/api/chat/state/GROUP/g1/read'&&m==='PUT',run:async({ok})=>{readStarted=true;await readGate.promise;f.readScopes.add('GROUP/g1');return ok({lastReadId:'group2',lastReadAt:'2026-12-25T01:00:00'});}});
   // Hold a stale pre-read snapshot until after a confirmed read.
   const stale={kind:'GROUP',key:'g1',title:'Sakura Design',lastMessageId:'group2',lastMessageAt:'2026-12-25T01:00:00',unread:2,pinned:false,archived:false,notificationMode:'ALL'};
   routes.push({match:(p,m)=>p==='/api/chat/conversations/unified'&&m==='GET'&&!listStarted,run:async({ok})=>{listStarted=true;await listGate.promise;return ok({items:[stale],hasMore:false,nextOffset:1});}});
   await group.locator('.chat-select-user').click();await page.locator('[data-message-id=group2]').waitFor();await page.waitForFunction(()=>!document.querySelector('#chat-msg-input').disabled);
   await page.evaluate(()=>{refreshChatConversations();});await page.waitForFunction(()=>document.querySelector('[data-chat-kind=GROUP] .chat-user-unread').textContent==='2');
   for(let i=0;(!readStarted||!listStarted)&&i<200;i++)await delay(20);assert.ok(readStarted&&listStarted);
   assert.equal(await group.locator('.chat-user-unread').isVisible(),true,'no clear before server success');
   const before=calls.filter(c=>c.path==='/api/chat/conversations/unified').length;
   await page.evaluate(()=>{for(let i=0;i<10;i++)scheduleChatConversations();refreshChatConversations();refreshChatConversations();});
   await delay(50);assert.equal(calls.filter(c=>c.path==='/api/chat/conversations/unified').length,before,'same-filter refresh coalesces');
   readGate.release();await group.locator('.chat-user-unread').waitFor({state:'hidden'});
   listGate.release();
   await page.waitForTimeout(50);assert.equal(await group.locator('.chat-user-unread').isVisible(),false,'stale GET cannot revive acknowledged count');
   await delay(350);assert.equal(await group.locator('.chat-user-unread').isVisible(),false);
   assert.ok(calls.filter(c=>c.path==='/api/chat/conversations/unified').length<=before+1,'at most one trailing directory request');assert.deepEqual(f.errors,[]);
   }finally{await f.context.close();}
 });
 await check('Actual desktop proportional split, fold and keyboard resize',async()=>{
   const f=await setup(false);try{
     f.roomMessages.WORKSPACE.w1=[
       {...f.msg('visual-1','a',null,'Assalomu alaykum! Yangi chat tizimi uchun API tayyor.'),type:'WORKSPACE',roomId:'w1',senderFullName:'Aziz'},
       {...f.msg('visual-2','b',null,'Takliflar va profilga o‘tish ham juda qulay bo‘libdi ✨'),type:'WORKSPACE',roomId:'w1',senderFullName:'Madina'},
       {...f.msg('visual-3','u1',null,'Avval N+1 va xavfsizlik testlarini tekshiramiz.'),type:'WORKSPACE',roomId:'w1',senderFullName:'Sinovchi'},
       {...f.msg('visual-4','a',null,'CI yashil. Guruhga kirish huquqlari ham tekshirildi!'),type:'WORKSPACE',roomId:'w1',senderFullName:'Aziz'}
     ];
     await f.login();await f.ready();await f.tab('chat');await f.page.locator('[data-chat-kind=WORKSPACE][data-chat-key=w1] .chat-select-user').click();await f.page.locator('[data-message-id=visual-4]').waitFor();
     const layout=await f.page.locator('.chat-layout').boundingBox(),left=await f.page.locator('#chat-sidebar').boundingBox();assert.ok(left.width/layout.width>.25&&left.width/layout.width<.32);
     await f.page.locator('[data-chat-kind=WORKSPACE][data-chat-key=w1] .chat-user-unread').waitFor({state:'hidden'});if(process.env.CHAT_ARTIFACTS)await f.page.screenshot({path:process.env.CHAT_ARTIFACTS+'/muloqot-desktop.png'});
     await f.page.locator('[data-action=chat-fold]').click();assert.ok((await f.page.locator('#chat-sidebar').boundingBox()).width<=80);
     await f.page.locator('[data-action=chat-fold]').click();await f.page.locator('#chat-divider').focus();await f.page.keyboard.press('ArrowRight');assert.ok((await f.page.locator('#chat-sidebar').boundingBox()).width>left.width);
     if(process.env.CHAT_ARTIFACTS){await f.page.locator('[data-action=chat-theme]').click();await f.page.waitForFunction(()=>document.getElementById('app-shell').dataset.chatTone==='light'&&getComputedStyle(document.querySelector('.sidebar')).backgroundColor==='rgb(249, 250, 255)');await f.page.screenshot({path:process.env.CHAT_ARTIFACTS+'/muloqot-desktop-light.png'});}
     assert.deepEqual(f.errors,[]);
   }finally{await f.context.close();}
 });
}finally{await browser.close();server.close();}
if(failed)process.exitCode=1;
