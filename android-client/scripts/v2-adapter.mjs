import {adaptBoardWindow} from './board-window.mjs';
import {adaptDataSafety} from './data-safety.mjs';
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
    ['Choyxona Arcade — Tanaffus Markazi</h2>','Choyxona Arcade</h2>'],
    ['data-tab="games">O‘yinlar</button>', 'data-tab="games">Tanaffus (O‘yinlar)</button>'],
    ['Klassik va yangi o‘yinlar. Rekordlaringiz shu qurilmada saqlanadi.', 'Faqat tanlangan o‘yin yuklanadi. Keshdagi o‘yinlar internetsiz ochiladi.'],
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
  return html;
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
    ['  const access = await browserSession.resume();', `  if (!Mobile.awake) throw new Error('Internet ulanishi kutilmoqda.');
  if (androidSessionRecovery?.retryAfter > Date.now()) throw androidSessionRecovery.lastError;
  let access;
  try { access = await browserSession.resume(); }
  catch (error) {
    if (epoch === sessionEpoch) handleAndroidRefreshError(error);
    throw error;
  }
  if (epoch === sessionEpoch) { token = access; completeAndroidRefreshRecovery(); }`],
    ['window.setTheme = function (name) {\n  if (!Object.hasOwn(appThemes, name)) return;',"let mobileThemeRequest=0;\nwindow.setTheme = async function (name) {\n  if (!Object.hasOwn(appThemes, name)) return;\n  const request=++mobileThemeRequest;\n  try { await window.cupLoader.theme(name); } catch { if(request===mobileThemeRequest)showErrorNotification('Mavzuni yuklab bo‘lmadi. Qayta urinib ko‘ring.'); return; }\n  if(request!==mobileThemeRequest)return;"],
    ['    document.head.appendChild(script);','    if(!Mobile.lite)document.head.appendChild(script);else if(fallback)fallback.style.opacity=\'1\';'],
    ['function sakuraMotionAllowed() {\n  return !document.hidden','function sakuraMotionAllowed() {\n  return !Mobile.lite && !document.hidden'],
    ["      if (!paused) {\n        home.classList.add('home-intro');","      if (!paused && !Mobile.lite) {\n        home.classList.add('home-intro');"],
    ['    resize();\n    mount();','    resize();\n    if(paused || Mobile.lite)fallback(); else mount();'],
    ['    paused = value;','    if(paused && !value && !scene && !Mobile.lite)mount();\n    paused = value;'],
    ['    if (elapsed < 32 && !paused) {','    if (scene && elapsed < 32 && !paused) {'],
    [/  void api\('\/api\/v1\/config\/public',[\s\S]*?\.catch\(\(\) => \{\}\);/,''],
    ["window.open(gurl, '_blank');",'Mobile.open(gurl);'],
    ["window.open(data.link,'_blank','noopener');",'Mobile.open(data.link);'],
    ["new URL('/app/',location.origin)","new URL('/app/',Mobile.origin)"],
    ['const u=new URL(raw,location.origin);','const u=new URL(raw,Mobile.origin);'],
    ['u.origin!==location.origin||u.search','u.origin!==Mobile.origin||u.search'],
    ["${typeof Mobile==='undefined'? `\n      <div class=\"setting-toggle-row\">",'<div class="setting-toggle-row">'],
    ["</div>` : ''}\n      <div style=\"display:flex;flex-direction:column;gap:10px;\">",'</div><div style="display:flex;flex-direction:column;gap:10px;">'],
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
  s=replace(s, "  if (document.documentElement.dataset.theme === 'pixel') updatePixelDock(0, 0, 0);", `  resetCompactPixelBoard();
  if (document.documentElement.dataset.theme === 'pixel') updatePixelDock(0, 0, 0);`);
  s=replace(s, "};\n\nfunction cycleSortColumn(colId)", "  updateCompactPixelBoard();\n};\n\nfunction cycleSortColumn(colId)");
  s=replace(s, "        countBadge.setAttribute('aria-label',count+", `        countBadge.dataset.visibleCount=list.dataset.paged==='true'?countBadge.dataset.matchedCount:String(count);
        countBadge.setAttribute('aria-label',count+`);
  s=replace(s, 'class="composer-input" placeholder="Tez vazifa"', 'class="composer-input" placeholder="Tez vazifa" enterkeyhint="done"');
  s=replace(s, '          <button type="button" class="composer-expand-btn"', `          <button type="button" class="btn-chip-action primary pixel-quick-submit" aria-label="Tez vazifani saqlash">Saqlash</button>
          <button type="button" class="composer-expand-btn"`);
  s=replace(s, "    const isFormData = opts.body instanceof FormData;", "    const requestToken = token;\n    const isFormData = opts.body instanceof FormData;");
  s=replace(s, `        try {
          await refreshAuthToken();
          return api(path, opts, false);
        } catch (e) {
          throw new Error('AUTH');
        }`, `        if (requestToken === token) await refreshAuthToken();
        return api(path, opts, false);`);
  s=replace(s, "  const meRes = await api('/api/me');", "  const meRes = await api('/api/me', {silent:true,timeoutMs:interactiveReadTimeout});\n  if (!(meRes?.data || meRes)?.id) throw new Error('Hisob ma’lumoti yuklanmadi');");
  s=replace(s, /await initCore\(\)/g, 'await openAndroidWorkspace()');
  s=replace(s, '  if (!token) return;\n  ++sessionEpoch;', '  if (!token && !browserSession.available()) return;\n  clearAndroidSessionRecovery();\n  ++sessionEpoch;');
  s=replace(s, "  if (location.hash === '#logoutFailed') {", `  if (location.hash === '#sessionExpired') {
    history.replaceState(null, '', location.pathname);
    showAuthScreen();
    loginError.textContent = 'Sessiya tugagan. Qayta kiring.';
    return;
  }
  if (location.hash === '#logoutFailed') {`);
  const reconnect = read(new URL('../src/reconnect.js',import.meta.url),'utf8');
  s=replace(s,'function disconnectWebSocket() {', reconnect+'\nfunction disconnectWebSocket() {\n  cancelReconnectTicket();');
  s=replace(s, /if \(wasConnected\) \{\s*chatBlockEpoch=-1;queueBoardSync\(\);[\s\S]*?wasConnected = true;/,
    'const reconnecting = wasConnected;\n        wasConnected = true;');
  s=replace(s,"subscribeChatRoom();\n      } else if (data.startsWith('ERROR'))",
    "subscribeChatRoom();\n        connectedAndroidData(reconnecting);\n      } else if (data.startsWith('ERROR'))");
  const focus = read(new URL('../src/focus-recovery.js',import.meta.url),'utf8');
  s=replace(s,/async function loadActiveFocusTimer\(\) \{[\s\S]*?\n\}/,focus);
  s=replace(s,/window\.startFocusTimerForCurrentTask = async function[\s\S]*?window\.stopFocusTimer = window\.stopActiveFocusTimer;/,
    'window.stopFocusTimer = window.stopActiveFocusTimer;');
  s=replace(s,'let elapsed = Number(activeFocusTimer.elapsedSeconds || 0);',
    'const initial = Number(activeFocusTimer.elapsedSeconds || 0);');
  s=replace(s,'const mm = String(Math.floor(elapsed / 60))',
    'const elapsed = initial + Math.max(0,Math.floor((performance.now()-focusAnchor)/1000));\n    const mm = String(Math.floor(elapsed / 60))');
  s=replace(s,'const target = `${targetMin} daqiqa`;', "const target = `${targetMin} daqiqa` + (focusApproximate ? ' · Taxminiy' : '');");
  s=replace(s,'elapsed += 1;', '');
  s=replace(s,'focusTimerInterval = setInterval(updateTick, 1000);',
    'if (Mobile.awake) focusTimerInterval = setInterval(updateTick, 1000);');
  s=adaptDataSafety(s,replace);
  s=replace(s,'function forgetDrafts() {','function forgetDrafts() {\n  window.ChoyGames?.destroyCurrent();');
  s=adaptBoardWindow(s,replace);
  const fileLabel=read(new URL('../src/file-label.js',import.meta.url),'utf8');
  s=replace(s,'async function loadAttachments(taskId) {',fileLabel+'\nasync function loadAttachments(taskId) {');
  s=replace(s,"row.querySelector('.f-name').textContent = f.fileName || 'fayl';",
    `setFileLabel(row.querySelector('.f-name'),f.fileName || 'fayl');
      row.querySelector('.dl-btn').setAttribute('aria-label',(f.fileName || 'fayl')+' faylini yuklab olish');`);
  s=replace(s,"label.textContent=entry.file.name+(entry.uploaded?' · Yuklangan':'');row.append(label);",
    "setFileLabel(label,entry.file.name);row.append(label);if(entry.uploaded)row.append(' · Yuklangan');");
  s=replace(s,'if(previous!==wsId)boardWorkspaceGeneration++;',
    'if(previous!==wsId){resetWorkspaceFilters();boardWorkspaceGeneration++;}');
  const sessionRecovery = read(new URL('../src/session-recovery.js',import.meta.url),'utf8');
  const pixelBoard = read(new URL('../src/pixel-board.js',import.meta.url),'utf8');
  const arcade = read(new URL('../src/arcade.js',import.meta.url),'utf8');
  const hooks = read(new URL('../src/hooks-v2.js',import.meta.url),'utf8');
  return replace(s,'init().catch(window.cupLoader.fail);',pixelBoard+'\n'+sessionRecovery+'\n'+arcade+'\n'+hooks);
}
