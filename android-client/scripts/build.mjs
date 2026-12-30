import {build} from 'esbuild';
import {repairNativeFileUI} from './file-ui-repair.mjs';
import {repairKanbanStability} from './kanban-stability-repair.mjs';
import {repairProfileUI,repairProfileBinder,repairProfileAuthFlow,profileLayoutRepair} from './profile-ui-repair.mjs';
import {repairTaskUI,repairChatUI,repairAndroidReleaseUI,repairKeyboardBinder,repairMobileMetadataSafety,chatLayoutRepair} from './shared-ui-repair.mjs';
import {createHash} from 'node:crypto';
import {readFileSync as read,writeFileSync as write,cpSync,mkdirSync,rmSync} from 'node:fs';
const qa=process.argv.includes('--qa');
const handoff=process.env.ANDROID_TELEGRAM_HANDOFF==='1';
const dir=qa?'www-qa':'www', app=dir+'/app/';
const source=JSON.parse(read('upstream.json','utf8'));
rmSync(dir,{recursive:true,force:true});
mkdirSync(app,{recursive:true});
for(const [path,hash] of Object.entries(source.files)){
  if(!/^[a-zA-Z0-9_.\\/-]+$/.test(path)||path.includes('..'))throw Error('Invalid source path');
  const file='upstream/'+path;
  if(createHash('sha256').update(read(file)).digest('hex')!==hash)throw Error('Changed upstream asset '+path);
  if(path!=='index.html')cpSync(file,app+path);
}
function patch(file,rules,out=file){
  let s=read('upstream/'+file,'utf8');
  for(const [anchor,value] of rules){
    const before=s;
    s=s.replace(anchor,()=>value);
    if(s===before)throw Error('Check patch '+file+': '+anchor);
  }
  write(dir+'/'+out,s);
}
const csp="default-src 'none'; script-src 'self'; style-src 'self' 'unsafe-inline'; img-src 'self' data: blob:; font-src 'self' data:; connect-src 'self'"+(qa?' ws://127.0.0.1:*':'')+"; frame-src 'none'; object-src 'none'; base-uri 'none'; form-action 'none'";
patch('index.html',[
 ['<meta charset="UTF-8">','<meta charset="UTF-8">\n<meta name="referrer" content="no-referrer">\n<meta http-equiv="Content-Security-Policy" content="'+csp+'">'],
 ['viewport-fit=cover','viewport-fit=auto'],
 // The native loader already uses the local poster; the animated Home scene
 // imports cosmic-cup itself only when supported, so do not eagerly load it.
 [/<link rel="modulepreload" href="\/app\/cosmic-cup\.js[^\n]+>/,''],
 [/<link data-entry-style media="print" href="(\/app\/eclipse\/scene\.css[^"]+)" rel="stylesheet">/,
  '<link data-entry-theme="eclipse" media="print" data-href="/app/eclipse/scene.css?v=1" rel="stylesheet">'],
 [/<link data-entry-style media="print" href="(\/app\/lunar\/theme\.css[^"]+)" rel="stylesheet">/,
  '<link data-entry-theme="lunar" media="print" data-href="/app/lunar/theme.css?v=3" rel="stylesheet">'],
 [/<link [^\n]+browser-session\.js[^\n]+/,'<link rel="preload" as="script" href="/app/mobile.js">'],
 [/href="https:\/\/fonts\.googleapis\.com[^"]+"/,'href="/app/fonts.css"'],
 [/="piyola-3d\.png"/g,'="/app/piyola-3d.png"'],
 ['href="style.css','href="/app/style.css'],
 ['</head>','<link rel="stylesheet" href="/app/mobile.css">\n</head>'],
 ['<script async src="/app/startup','<script src="/app/mobile.js"></script>\n<script async src="/app/startup'],
 [/href="\/api\/v2\/auth\/telegram\/authorize"/g,'href="#telegram" data-telegram="true"'],
 ['Telegram orqali<b',handoff?'Telegram orqali <b':'Telegram · brauzerda<b'],
 ['</svg>Telegram</a>',handoff?'</svg>Telegram orqali</a>':'</svg>Telegram · veb</a>'],
 ['aria-label="Telegram orqali kirish"',handoff?'aria-label="Telegram bilan kirish"':'aria-label="Telegram orqali brauzerda kirish"']
]);
cpSync('src/startup.js',app+'startup.js');
patch('auth-flow.js',[
 ['await fetch(', 'await Mobile.request('],
 ["location.replace('/app/')","location.replace('/')"],
 ["location.replace('/app/')","location.replace('/')"],
 ['url?.origin !== location.origin','url?.origin !== Mobile.origin || url.username || url.password'],
 ['window.authFlow = {action,','window.authFlow = {openLink,reportError:notice,action,']
],'app/auth-flow.js');
patch('ui-bind.js',[
 ["if (e.target.id === 'search-input') call('applyFilters');","if(e.target.id==='search-input'){clearTimeout(searchTimer);searchTimer=setTimeout(()=>call('applyFilters'),105)}"],
 ["  function call(name)",'  let searchTimer;\n  function call(name)']
],'app/ui-bind.js');
write(app+'ui-bind.js',repairProfileBinder(repairKeyboardBinder(read(app+'ui-bind.js','utf8'))));
patch('app.js',[
 ["window.setTheme = function (name) {\n  if (!Object.hasOwn(appThemes, name)) return;",
  "let mobileThemeRequest=0;\nwindow.setTheme = async function (name) {\n  if (!Object.hasOwn(appThemes, name)) return;\n  const request=++mobileThemeRequest;\n  try { await window.cupLoader.theme(name); } catch { if(request===mobileThemeRequest)showErrorNotification('Mavzuni yuklab bo‘lmadi. Qayta urinib ko‘ring.'); return; }\n  if(request!==mobileThemeRequest)return;"],
 ["      if (!paused) {\n        home.classList.add('home-intro');", "      if (!paused && !Mobile.lite) {\n        home.classList.add('home-intro');"],
 ["  await loadWorkspacesList();\n}", "  displayEntry(false);\n  hideLoader();\n  await openMobileWorkspaces();\n  initWebSocket();\n  void refreshNotificationsBadge();\n}"],
 [/    await initCore\(\);\n    displayEntry\(false\);\n    hideLoader\(\);/g, '    await initCore();'],
 ['    if (elapsed < 32 && !paused) {', '    if (scene && elapsed < 32 && !paused) {'],
 ['  initWebSocket();\n  refreshNotificationsBadge();\n', ''],
 [/    const \[colsRes, membersRes, labelsRes, dirsRes, sprintsRes\] = await Promise\.all\(\[[\s\S]*?    \]\);/, '    const colsRes = await api(endpoints.columns(wsId));'],
 [/    workspaceMembers = \(membersRes[^\n]+\n    workspaceLabels =[^\n]+\n    workspaceDirections =[^\n]+\n    workspaceSprints =[^\n]+/, ''],
 ["    if (currentFilter === 'archived') loadArchivedCards();", "    if (currentFilter === 'archived') loadArchivedCards();\n    void loadMobileBoardMetadata(wsId,version);"],
 [/      const container = document.getElementById\('board-container'\);\n      if \(container\) container.innerHTML = [^\n]+Doskani yuklashda xatolik[^\n]+/, "      showWorkspaceLoadState('Doska yuklanmadi. Internetni tekshirib, qayta urinib ko‘ring.',()=>loadBoard(wsId));"],
 ['      showErrorNotification(errMsg);', '      if(!opts.silent) showErrorNotification(errMsg);'],
 ["    if (!err.isHandled && err.message !== 'AUTH'", "    if (!opts.silent && !err.isHandled && err.message !== 'AUTH'"],

 ["} else if (val && allWorkspaces.some(w => w.id === val)) {","} else if (!preferredWsId && val && allWorkspaces.some(w => w.id === val)) {"],
 [/^const tg = [^\n]+;\nconst isTma = [^\n]+;/,'const tg = {};\nconst isTma = false;'],
 ['const API = location.origin;', 'const API = Mobile.origin;'],
 [/function haptic\([\s\S]*?\n}/,'function haptic(type){Mobile.haptic(type)}'],
 [/const urlToken = [\s\S]*?\n}\n/,''],
 [/await fetch\(/g, 'await Mobile.request('],
 ["history.replaceState(null, '', '/app/' + next);","history.replaceState(null, '', '/' + next);"],
 ["https://cdn.jsdelivr.net/npm/sortablejs@1.15.2/Sortable.min.js",'/app/Sortable.min.js'],
 [/  const proto = location.protocol[\s\S]*?const wsUrl =.*?;\n/,''],
 ['const socket = new WebSocket(wsUrl);','const socket = Mobile.socket();'],
 ['function initWebSocket() {\n  if (!token) return;', 'function initWebSocket() {\n  if (!token || !Mobile.awake) return;'],
 ['if (wsReconnectTimer || wsIntentionallyClosed) return;', 'if (!Mobile.awake || wsReconnectTimer || wsIntentionallyClosed) return;'],
 ['Math.min(1000 * Math.pow(1.5, wsReconnectAttempts), 15000)','Math.min(1000 * Math.pow(1.7, wsReconnectAttempts), 30000) + Math.random()*500'],
 ['    if (wsIntentionallyClosed) return;', '    if (wsIntentionallyClosed || !Mobile.awake) return;'],
 ['  const epoch = sessionEpoch;\n  const access = await browserSession.resume();',
  "  const epoch = sessionEpoch;\n  let access;\n  try { access=await browserSession.resume() } catch(e) { if(epoch===sessionEpoch && token && !browserSession.available()){++sessionEpoch;token=null;disconnectWebSocket();document.getElementById('app-shell').hidden=true;history.replaceState(null,'','/#login');location.reload()} throw e }"],
 [/  try \{\n    const configRes = await api\('\/api\/v1\/config\/public'[\s\S]*?  \} catch \(e\) \{\}/,''],
 [/  const url = botUsername[\s\S]*?\n  fallbackCopy\(url\);/,"  haptic('selection');\n  return Mobile.share(taskTitle,currentTaskId);"],
 [/window\.open\((link|gurl|result\.data\.link), '_blank'(?:, 'noopener')?\);/,'Mobile.open(link);'],
 ["window.open(gurl, '_blank');",'Mobile.open(gurl);'],
 ["window.open(result.data.link, '_blank', 'noopener');",'Mobile.open(result.data.link);'],
 [/    const url = URL\.createObjectURL\(blob\);[\s\S]*?    \}, 300\);/,"    await Mobile.save(blob,fileName||'attachment');"],
 [/    const url = URL\.createObjectURL\(blob\);[\s\S]*?    \}, 300\);/,"    await Mobile.save(blob, 'daily_report_'+wsId+'.pdf');"],
 [/    const url = URL\.createObjectURL\(blob\);[\s\S]*?    URL\.revokeObjectURL\(url\);/,"    await Mobile.save(blob, 'workspace_'+wsId+'_tasks.csv');"],
 [/      <!-- Games Hub Menu Toggle -->[\s\S]*?<\/label>\n      <\/div>/,''],
 [/      <div class="setting-toggle-row">\s*<div>\s*<strong style="font-size:13px;">🎮[\s\S]*?<\/button>\n      <\/div>/,''],
 [/function gamesMenuEnabled\(\) \{[\s\S]*?\n}/,'function gamesMenuEnabled(){return false}'],
 ['    const task = tasksData.find(t => t.id === taskId);\n    if (!task) return;\n\n    let match', '    const task = taskIndex.get(taskId);\n    if (!task) return;\n\n    let match'],
 ["  document.querySelectorAll('#board-container .card').forEach(card => {\n    const taskId", "  const taskIndex = new Map(tasksData.map(t=>[String(t.id),t]));\n  document.querySelectorAll('#board-container .card').forEach(card => {\n    const taskId"],
 ["    if (c.wipLimit && c.wipLimit > 0) {","    if (c.wipLimit && c.wipLimit > 0) {countEl.dataset.wip=c.wipLimit;"],
 ["if (countBadge) countBadge.textContent = count;", "if (countBadge) countBadge.textContent=countBadge.dataset.wip ? count+'/'+countBadge.dataset.wip : count;"],
 ['    resize();\n    mount();','    resize();\n    if(paused || Mobile.lite)fallback(); else mount();'],
 ['    paused = value;', '    if(paused && !value && !scene)mount();\n    paused = value;'],
 ["    if (fallback) fallback.src = fallback.dataset.src;","    if (fallback) fallback.src = fallback.dataset.src;\n    if(Mobile.lite && fallback)fallback.style.opacity='1';"],
 ['    document.head.appendChild(script);','    if(!Mobile.lite)document.head.appendChild(script);'],
 ['@${m.name} • Rol: ${m.role}', '@${escapeHtmlText(m.name)} • Rol: ${escapeHtmlText(m.role)}'],
 ['${getInitials(m.fullName || m.name)}','${escapeHtmlText(getInitials(m.fullName || m.name))}'],
 ["init().catch(window.cupLoader.fail);",read('src/hooks.js','utf8')]
],'app/app.js');
write(app+'app.js',repairMobileMetadataSafety(repairAndroidReleaseUI(repairChatUI(repairTaskUI(read(app+'app.js','utf8'))))));
write(app+'app.js',repairKanbanStability(read(app+'app.js','utf8')));
write(app+'app.js',repairProfileUI(read(app+'app.js','utf8')));
write(app+'auth-flow.js',repairProfileAuthFlow(read(app+'auth-flow.js','utf8')));
if(!qa){
  write(app+'app.js',repairNativeFileUI(read(app+'app.js','utf8')));
  const index=read(dir+'/index.html','utf8');
  if(!index.includes('<input type="file" id="attachment-file-input">'))throw Error('File picker anchor missing');
  write(dir+'/index.html',index.replace('<input type="file" id="attachment-file-input">','<input type="file" id="attachment-file-input" hidden style="display:none" aria-hidden="true">'));
}
const authCss=read('upstream/auth-flow.css','utf8').replace(/((?:min-)?height:\s*[^;{}]*100dvh[^;{}]*);?/g,
  (_, declaration)=>declaration.replaceAll('100dvh','100vh')+';'+declaration+';');
write(app+'auth-flow.css',authCss);
write(app+'style.css',read(app+'style.css','utf8')+chatLayoutRepair+profileLayoutRepair);
cpSync('src/mobile.css',app+'mobile.css');
write(app+'fonts.css','@font-face{font-family:Inter;src:url(manrope.woff2);font-weight:400 800;font-display:swap}@font-face{font-family:"Plus Jakarta Sans";src:url(manrope.woff2);font-weight:400 800;font-display:swap}');
cpSync('node_modules/sortablejs/Sortable.min.js',app+'Sortable.min.js');
cpSync('node_modules/sortablejs/LICENSE',app+'Sortable-LICENSE.txt');
await build({entryPoints:['src/mobile.ts'],outfile:app+'mobile.js',format:'iife',bundle:true,platform:'browser',target:'chrome96',
  define:{__QA__:String(qa),__HANDOFF__:String(handoff),__INDEPENDENT__:"false"},minify:true,legalComments:'eof'});
if(!qa && read(app+'mobile.js','utf8').includes('qa-session'))throw Error('Fixture in native bundle');
write(app+'build-profile.json',JSON.stringify({schema:1,qa,telegramNativeHandoff:handoff,embeddedWebRevision:source.revision},null,2));
console.log('Built '+dir+' at '+source.revision.slice(0,8));

