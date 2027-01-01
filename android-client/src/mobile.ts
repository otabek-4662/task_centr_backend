import {Capacitor,registerPlugin} from '@capacitor/core';
import {App} from '@capacitor/app';
import {Network} from '@capacitor/network';
import {Haptics,ImpactStyle} from '@capacitor/haptics';
import {Share} from '@capacitor/share';
import {allowExternal,ORIGIN,route} from './policy.ts';
import {drafts,request,prepareSession,encode,socket,telegramPendingStore,telegramAttemptStore} from './transport.ts';
import {attachLaunchLinks} from './launch-links.ts';
import {chatDownloadPath} from './chat-file.ts';
import {nativeFiles,recoverTransfer} from './native-files.ts';
import {createTelegramAttemptFlow,createTelegramNativeFlow,launchTelegramBrowser} from './telegram-handoff.ts';
import {telegramPrompt} from './telegram-prompt.ts';
declare const __QA__:boolean, __HANDOFF__:boolean, __INDEPENDENT__:boolean;
interface DeviceApi {
  info():Promise<{low:boolean}>;
  open(options:{url:string}):Promise<void>;
  save(options:{name:string,mime:string,base64:string}):Promise<void>;
}
const device=registerPlugin<DeviceApi>('Device');
interface Shell {
  back():boolean;
  signedIn():boolean;
  suspend():void;
  reconnect(wasOffline:boolean):void;
  task(id:string):void;
  profile?(id:string):void;
  proof(value:URLSearchParams):void;
  select(value:unknown):void|Promise<void>;
  message(text:string):void;
  notice?(text:string):void;
  telegramError(text:string):void;
}
let ui:Shell|undefined, online=navigator.onLine, nativeActive=true, suspended=false;
const active=()=>nativeActive && !document.hidden;
let connectionType:string|undefined;
let low=(navigator as Navigator & {deviceMemory?:number}).deviceMemory! <=4 || navigator.hardwareConcurrency<=4;
const status=document.createElement('div');
status.id='mobile-status';
status.role='status';
status.setAttribute('aria-live','polite');
function update(){
  status.hidden=online;
  status.textContent=online?'':'Internet yo‘q · Ulanish tiklanganda yangilanadi';
  const stop=!online || !active();
  document.documentElement.classList.toggle('paused-app',!active());
  if(stop!==suspended){
    suspended=stop;
    if(stop)ui?.suspend();
    else ui?.reconnect(lostNetwork);
  }
  if(!stop)lostNetwork=false;
  if(ui)void telegramAttempt?.foreground(!stop);
}
let lostNetwork=!online;
function network(connected:boolean,type?:string){
  const changedTransport=online && connected && !!type && !!connectionType && type!==connectionType;
  online=connected;
  if(type)connectionType=type;
  if(!online)lostNetwork=true;
  update();
  if(changedTransport && active() && ui){
    ui.suspend();
    ui.reconnect(true);
  }
}
function back(){
  if(prompt?.back())return;
  if(!ui?.back() && !__QA__)void App.minimizeApp();
}
function haptic(type:string){
  if(__QA__ || document.hidden || matchMedia('(prefers-reduced-motion: reduce)').matches)return;
  const action=type==='selection'?Haptics.selectionChanged():Haptics.impact({style:ImpactStyle.Light});
  void action.catch(()=>{});
}
async function save(blob:Blob,name:string){
  if(__QA__)return;
  await device.save({base64:await encode(blob),name,mime:blob.type.split(';')[0]||'application/octet-stream'});
}
async function share(title:string,id:string){
  try { await Share.share({title,text:title,url:ORIGIN+'/app/?task='+encodeURIComponent(id),dialogTitle:'Vazifani ulashish'}) }
  catch { /* User dismissed the chooser. */ }
}
async function open(url:string){
  if(!allowExternal(url) || __QA__)return;
  try {await device.open({url})} catch {ui?.message('Havolani ochadigan ilova topilmadi.')}
}
// Profile links remain out of the privileged WebView. Approved external
// destinations open normally; others can be copied explicitly without expanding
// the native launch allowlist.
async function profileLink(url:string){
  if(allowExternal(url)){await open(url);return;}
  try{
    const link=new URL(url);
    if(link.protocol!=='https:'||link.username||link.password)return;
    try{await navigator.clipboard.writeText(link.href);ui?.notice?.('Havola nusxalandi. Brauzerda ochishingiz mumkin.');}
    catch{window.prompt('Havolani nusxalang va brauzerda oching:',link.href);}
  }catch{ui?.message('Havola yaroqsiz.');}
}
const telegramFlow=__HANDOFF__&&!__INDEPENDENT__?createTelegramNativeFlow({
  pendingStore:__QA__?undefined:telegramPendingStore,
  open:url=>launchTelegramBrowser(url,options=>device.open(options)),request,choose:data=>ui?.select(data),signedIn:()=>Boolean(ui?.signedIn()),
  onError:text=>ui?.telegramError(text),
  confirmRestart:()=>confirm('Telegram tasdig‘i hali yakunlanmagan. Uni bekor qilib yangidan boshlaysizmi?')
}):undefined;
let qaAttempt:Awaited<ReturnType<typeof telegramAttemptStore.load>>=null;
const prompt=__INDEPENDENT__?telegramPrompt({
  start:()=>telegramAttempt?.retry(), check:()=>telegramAttempt?.check(), cancel:()=>telegramAttempt?.cancel()
}):undefined;
const telegramAttempt=__INDEPENDENT__?createTelegramAttemptFlow({
  pendingStore:__QA__?{
    load:async()=>qaAttempt, save:async value=>{qaAttempt=value;}, clear:async()=>{qaAttempt=null;}
  }:telegramAttemptStore,
  open:async url=>{
    if(!allowExternal(url))throw Error('LINK');
    if(!__QA__)await device.open({url});
  },
  request, choose:data=>ui?.select(data), signedIn:()=>Boolean(ui?.signedIn()),
  available:()=>active()&&online, onStatus:value=>prompt?.update(value)
}):undefined;
async function telegram(){
  if(telegramAttempt){await telegramAttempt.start();return;}
  if(__QA__)return;
  const start=ORIGIN+'/api/v2/auth/telegram/authorize';
  if(!__HANDOFF__){
    if(confirm('Telegram orqali kirish brauzerda davom etadi. Android ilovasida ishlash uchun login va parol yoki Gmail bilan kiring. Brauzerni ochasizmi?'))await open(start);
    return;
  }
  await telegramFlow?.start();
}
async function handleLink(value:string){
  const parsed=route(value);
  if(!parsed || !ui)return;
  if(parsed.task) {ui.task(parsed.task);return}
  if(parsed.profile) {ui.profile?.(parsed.profile);return}
  if(parsed.proof) {ui.proof(parsed.proof);return}
  if(parsed.telegram){await telegramAttempt?.check();return;}
  if(!__HANDOFF__ || !parsed.code || ui.signedIn())return;
  await telegramFlow?.acceptCode(parsed.code);
}
async function prepare(){
  if(!__QA__ && (!Capacitor.isNativePlatform() || location.origin!=='https://localhost'))throw Error('Platform');
  if(__QA__ && location.hostname!=='127.0.0.1')throw Error('QA');
  const [session,info]=await Promise.all([prepareSession(),__QA__ ? null : device.info()]);
  Object.assign(window,{browserSession:session});
  low=low || !!info?.low;
  document.documentElement.classList.toggle('mobile-lite',low);
  document.body.append(status);
  if (__QA__) {
    addEventListener('offline',()=>network(false));
    addEventListener('online',()=>network(true));
  }
  document.addEventListener('visibilitychange',update);
  document.addEventListener('click',e=>{
    const a=e.composedPath().find(o=>o instanceof HTMLAnchorElement);
    if(!(a instanceof HTMLAnchorElement) || a.id==='loader-retry')return;
    const telegramAction=a.hasAttribute('data-telegram');
    if(!telegramAction && a.getAttribute('href')?.startsWith('#'))return;
    e.preventDefault();
    if(a.getAttribute('aria-disabled')==='true')return;
    if(telegramAction) void telegram();
    else if(a.classList.contains('sp-link'))void profileLink(a.href);
    else void open(a.href);
  },true);
  let focusScroll:ReturnType<typeof setTimeout>|undefined;
  const cancelFocusScroll=()=>clearTimeout(focusScroll);
  // Keep the form still once a user starts tapping a control.
  document.addEventListener('pointerdown',cancelFocusScroll,true);
  document.addEventListener('focusin',e=>{
    cancelFocusScroll();
    const input=e.composedPath()[0];
    if(input instanceof HTMLInputElement || input instanceof HTMLTextAreaElement)
      focusScroll=setTimeout(()=>{if(input.matches(':focus'))input.scrollIntoView({block:'nearest'})},280);
  });
  if(!__QA__){
    await Network.addListener('networkStatusChange',s=>network(s.connected,s.connectionType));
    await App.addListener('appStateChange',s=>{nativeActive=s.isActive;update()});
    await App.addListener('backButton',back);
    const networkStatus = await Network.getStatus();
    network(networkStatus.connected,networkStatus.connectionType);
  }
  update();
}
async function attach(shell:Shell){
  ui=shell;
  void telegramAttempt?.foreground(active()&&online);
  if(!__QA__)void recoverTransfer().then(interrupted=>{if(interrupted)ui?.message('Avvalgi fayl uzatish to‘xtagan. Qayta urinib ko‘ring.');}).catch(()=>{});
  if(!__QA__)await attachLaunchLinks(App,value=>handleLink(value).catch(()=>ui?.message('Havolani ochib bo‘lmadi. Qayta urinib ko‘ring.')));
}
Object.assign(window,{Mobile:{arcade:registerPlugin("Arcade"),drafts,prepare,attach,request,socket,open,back,haptic,save,share,files:nativeFiles,chatDownloadPath,
  get lite(){return low},get awake(){return active() && online},origin:ORIGIN}});
