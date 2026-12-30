import {readFileSync as read} from 'node:fs';
import {repairNativeFileUI} from './file-ui-repair.mjs';
function replace(s,anchor,replacement){
  if(typeof anchor==='string'?!s.includes(anchor):!anchor.test(s))throw Error('V2 native adapter anchor missing: '+anchor);
  return s.replace(anchor,()=>replacement);
}
const many=(s,rules)=>rules.reduce((value,[a,b])=>replace(value,a,b),s);
export function adaptIndex(s,handoff,qa){
  const csp="default-src 'none'; script-src 'self'; style-src 'self' 'unsafe-inline'; img-src 'self' data: blob:; font-src 'self' data:; connect-src 'self'"+(qa?' ws://127.0.0.1:*':'')+"; frame-src 'none'; object-src 'none'; base-uri 'none'; form-action 'none'";
  const html=many(s,[
    ['<meta charset="UTF-8">','<meta charset="UTF-8">\n<meta name="referrer" content="no-referrer">\n<meta http-equiv="Content-Security-Policy" content="'+csp+'">'],
    ['viewport-fit=cover','viewport-fit=auto'],
    [/<link rel="modulepreload" href="\/app\/cosmic-cup\.js[^\n]+>/,''],
    [/<link data-entry-style media="print" href="\/app\/eclipse\/scene\.css[^"]+" rel="stylesheet">/,'<link data-entry-theme="eclipse" media="print" data-href="/app/eclipse/scene.css?v=1" rel="stylesheet">'],
    [/<link data-entry-style media="print" href="\/app\/lunar\/theme\.css[^"]+" rel="stylesheet">/,'<link data-entry-theme="lunar" media="print" data-href="/app/lunar/theme.css?v=3" rel="stylesheet">'],
    [/<link [^\n]+browser-session\.js[^\n]+/,'<link rel="preload" as="script" href="/app/mobile.js">'],
    [/href="https:\/\/fonts\.googleapis\.com[^"]+"/,'href="/app/fonts.css"'],
    [/="piyola-3d\.png"/g,'="/app/piyola-3d.png"'],
    ['href="style.css','href="/app/style.css'],
    ['</head>','<link rel="stylesheet" href="/app/mobile.css">\n</head>'],
    ['<script async src="/app/startup','<script src="/app/mobile.js"></script>\n<script async src="/app/startup'],
    [/href="\/api\/v2\/auth\/telegram\/authorize"/g,'href="#telegram" data-telegram="true"'],
    ['Telegram orqali<b',handoff?'Telegram orqali <b':'Telegram · brauzerda<b'],
    ['</svg>Telegram</a>',handoff?'</svg>Telegram orqali</a>':'</svg>Telegram · veb</a>']
  ]);
  const nav=/<nav class="bottom-tab-bar"[^>]*>([\s\S]*?)<\/nav>/.exec(html);
  if(!nav)throw Error('V2 bottom navigation missing');
  const tabs=[...nav[1].matchAll(/<div class="tab-btn[^>]*data-tab="([^"]+)"[^>]*>[\s\S]*?<\/div>/g)];
  const daily=['board','mytasks','chat','profile'],secondary=['stats','sprints','workspace','games','admin'];
  const find=name=>{const tab=tabs.find(t=>t[1]===name);if(!tab)throw Error('Missing navigation '+name);return tab[0];};
  const compact='<nav class="bottom-tab-bar v2-bottom-nav" aria-label="Mobil navigatsiya">'+daily.map(find).join('')+
    '<button type="button" class="tab-btn" id="mobile-more-button" aria-haspopup="dialog" aria-controls="mobile-more-menu" aria-expanded="false"><svg viewBox="0 0 24 24" aria-hidden="true" fill="currentColor"><circle cx="5" cy="12" r="2"/><circle cx="12" cy="12" r="2"/><circle cx="19" cy="12" r="2"/></svg><span>Ko‘proq</span></button></nav>';
  const menu='<dialog id="mobile-more-menu" aria-labelledby="mobile-more-title"><header><h2 id="mobile-more-title">Ko‘proq</h2><button type="button" id="mobile-more-close" aria-label="Yopish">×</button></header><div class="v2-more-items">'+secondary.map(find).join('')+'</div></dialog>';
  return html.replace(nav[0],compact+menu);
}
export function adaptAuth(s){
  return many(s,[
    ['await fetch(', 'await Mobile.request('],
    [/location\.replace\('\/app\/'\)/g,"location.replace('/')"],
    ['url?.origin !== location.origin','url?.origin !== Mobile.origin || url.username || url.password'],
    ['window.authFlow = {action,','window.authFlow = {openLink,reportError:notice,action,']
  ]);
}
export function adaptApp(s,{qa=false}={}){
  // Canonical v2 already implements shared board/profile/chat fixes. Never apply the old v1 patches on top.
  s=many(s,[
    [/^const tg = [^\n]+;\nconst isTma = [^\n]+;/,'const tg = {};\nconst isTma = false;'],
    ['const API = location.origin;','const API = Mobile.origin;'],
    ["window.switchTab = function (tabId) {","window.switchTab = function (tabId) {\n  closeMobileMore();"],
    ["  currentTab = tabId;","  currentTab = tabId;\n  document.getElementById('mobile-more-button')?.classList.toggle('active',['stats','sprints','workspace','admin'].includes(tabId));"],
    [/function haptic\([\s\S]*?\n}/,'function haptic(type){Mobile.haptic(type)}'],
    [/const urlToken = [\s\S]*?\n}\n/,''],
    [/await fetch\(/g,'await Mobile.request('],
    ["    const fetchFile=async()=>fetch(API+file.path","    const fetchFile=async()=>Mobile.request(API+file.path"],
    ["history.replaceState(null, '', '/app/' + next);","history.replaceState(null, '', '/' + next);"],
    ["https://cdn.jsdelivr.net/npm/sortablejs@1.15.2/Sortable.min.js","/app/Sortable.min.js"],
    [/  const proto = location.protocol[\s\S]*?const wsUrl =.*?;\n/,''],
    ['const socket = new WebSocket(wsUrl);','const socket = Mobile.socket();'],
    ['function initWebSocket() {\n  if (!token) return;','function initWebSocket() {\n  if (!token || !Mobile.awake) return;'],
    ['if (wsReconnectTimer || wsIntentionallyClosed) return;','if (!Mobile.awake || wsReconnectTimer || wsIntentionallyClosed) return;'],
    ['Math.min(1000 * Math.pow(1.5, wsReconnectAttempts), 15000)','Math.min(1000 * Math.pow(1.7, wsReconnectAttempts), 30000) + Math.random()*500'],
    ['    if (wsIntentionallyClosed) return;','    if (wsIntentionallyClosed || !Mobile.awake) return;'],
    ['  const epoch = sessionEpoch;\n  const access = await browserSession.resume();',"  const epoch = sessionEpoch;\n  let access;\n  try { access=await browserSession.resume() } catch(e) { if(epoch===sessionEpoch && token && !browserSession.available()){++sessionEpoch;token=null;disconnectWebSocket();document.getElementById('app-shell').hidden=true;history.replaceState(null,'','/#login');location.reload()} throw e }"],
    ['window.setTheme = function (name) {\n  if (!Object.hasOwn(appThemes, name)) return;',"let mobileThemeRequest=0;\nwindow.setTheme = async function (name) {\n  if (!Object.hasOwn(appThemes, name)) return;\n  const request=++mobileThemeRequest;\n  try { await window.cupLoader.theme(name); } catch { if(request===mobileThemeRequest)showErrorNotification('Mavzuni yuklab bo‘lmadi. Qayta urinib ko‘ring.'); return; }\n  if(request!==mobileThemeRequest)return;"],
    ['    document.head.appendChild(script);','    if(!Mobile.lite)document.head.appendChild(script);else if(fallback)fallback.style.opacity=\'1\';'],
    ['function sakuraMotionAllowed() {\n  return !document.hidden','function sakuraMotionAllowed() {\n  return !Mobile.lite && !document.hidden'],
    ["      if (!paused) {\n        home.classList.add('home-intro');","      if (!paused && !Mobile.lite) {\n        home.classList.add('home-intro');"],
    ['    resize();\n    mount();','    resize();\n    if(paused || Mobile.lite)fallback(); else mount();'],
    ['    paused = value;','    if(paused && !value && !scene && !Mobile.lite)mount();\n    paused = value;'],
    ['    if (elapsed < 32 && !paused) {','    if (scene && elapsed < 32 && !paused) {'],
    [/  try \{\n    const configRes = await api\('\/api\/v1\/config\/public'[\s\S]*?  \} catch \(e\) \{\}/,''],
    ['  await loadWorkspacesList();\n  if(initialProfileId','  displayEntry(false);\n  hideLoader();\n  await openMobileWorkspaces();\n  if(initialProfileId'],
    [/    await initCore\(\);\n    displayEntry\(false\);\n    hideLoader\(\);/g,'    await initCore();'],
    ["    try {\n      const created = await api(endpoints.workspaces, {","    let created;\n    try {\n      created = await api(endpoints.workspaces, {"],
    ["      if (created?.data) allWorkspaces = [created.data];\n    } catch (e) {}","    } catch (e) {}\n    if (!current()) return;\n    if (created?.data) allWorkspaces = [created.data];"],
    ['      tgAlert("Vazifa topilmadi yoki ko\'rish uchun ruxsat yo\'q.");\n      initialTaskId = null;',
      '      if (!current()) return;\n      tgAlert("Vazifa topilmadi yoki ko\'rish uchun ruxsat yo\'q.");\n      initialTaskId = null;'],
    ["} else if (val && allWorkspaces.some(w => w.id === val)) {","} else if (!preferredWsId && val && allWorkspaces.some(w => w.id === val)) {"],
    [/      if \(container\) container.innerHTML = [^\n]+Doskani yuklashda xatolik[^\n]+/,"      if(container)showWorkspaceLoadState('Doska yuklanmadi. Internetni tekshirib, qayta urinib ko‘ring.',()=>loadBoard(wsId));"],
    ["window.open(gurl, '_blank');",'Mobile.open(gurl);'],
    ["window.open(data.link,'_blank','noopener');",'Mobile.open(data.link);'],
    ["new URL('/app/',location.origin)","new URL('/app/',Mobile.origin)"],
    ['const u=new URL(raw,location.origin);','const u=new URL(raw,Mobile.origin);'],
    ['u.origin!==location.origin||u.search','u.origin!==Mobile.origin||u.search'],
    [/function gamesMenuEnabled\(\) \{[\s\S]*?\n}/,'function gamesMenuEnabled(){return false}'],
    [/window\.shareTask = function \(\) \{[\s\S]*?\n};/,"window.shareTask=function(){if(!currentTaskId)return;const task=tasksData.find(t=>t.id===currentTaskId);return Mobile.share(task?.title||'Vazifa',currentTaskId);};"]
  ]);
  // Keep the secure existing file adapter and deliberately avoid a browser Blob download in release.
  if(!qa){
    s=repairNativeFileUI(s);
    s=replace(s,/function safeChatFileUrl\(raw\)\{[\s\S]*?\n}/,'function safeChatFileUrl(raw){return Mobile.chatDownloadPath(raw);}');
    s=replace(s,/window\.pickChatFile=function\(\)\{[\s\S]*?\n};/,"window.pickChatFile=async function(){const key=chatDraftKey(),scope=chatScope(),epoch=sessionEpoch,current=()=>chatCurrent(scope,epoch);if(!chatCanSend()||!chatRoomPerm('canFiles'))return tgAlert('Bu suhbatda fayl yuborish huquqi yo‘q');if(chatPendingFiles.length>=5)return showErrorNotification('Bir xabarga 5 tagacha fayl');if(chatSending.has(key))return;chatSending.add(key);syncChatComposer();renderChatPendingFiles();try{const receipt=await Mobile.files.uploadChat(()=>token,refreshAuthToken,current);if(current()&&chatCanSend()&&chatRoomPerm('canFiles')){chatPendingFiles.push(receipt);renderChatPendingFiles();}}catch(e){if(current()&&e.code!=='CANCELLED')showErrorNotification(e.message||'Fayl yuborilmadi.');}finally{chatSending.delete(key);if(current()){syncChatComposer();renderChatPendingFiles();}}};");
    // Native receipt is already uploaded; never stream it through FormData/Base64 again.
    s=replace(s,"      const fd=new FormData();fd.append('file',entry.file);\n      const res=await api('/api/files/upload',{method:'POST',body:fd});\n      if(epoch!==sessionEpoch)return;\n      const safe=safeChatFileUrl(res?.data?.fileUrl);\n      if(!safe||!safe.path.startsWith('/api/files/chat-attachments/'))throw Error('Faylni biriktirib bo‘lmadi');\n      entry.uploaded=res.data;","      throw Error('Fayl hali biriktirilmagan. Qayta tanlang.');");
    s=replace(s,/window\.downloadChatAttachment=async function\(raw\)\{[\s\S]*?\n};/,
      "window.downloadChatAttachment=async function(raw){const file=safeChatFileUrl(raw);if(!file)return showErrorNotification('Fayl manzili yaroqsiz');const epoch=sessionEpoch,scope=chatScope(),current=()=>chatCurrent(scope,epoch);try{await Mobile.files.download(file.path,file.name,()=>token,refreshAuthToken,current);if(current())showToast('Fayl saqlandi');}catch(e){if(current()&&e.code!=='CANCELLED')showErrorNotification(e.message||'Fayl saqlanmadi.');}};");
  }
  return replace(s,'init().catch(window.cupLoader.fail);',read(new URL('../src/hooks-v2.js',import.meta.url),'utf8'));
}
