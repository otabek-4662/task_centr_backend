import {registerPlugin,type PluginListenerHandle} from '@capacitor/core';
import {apiPath,discardDuplicates,makeSession,type Vault} from './policy.ts';

declare const __QA__:boolean;
interface Part {name:string;value?:string;filename?:string;mime?:string;base64?:string}
interface RequestData {path:string;method:string;body?:string;authorization?:string;parts?:Part[]}
interface Reply {status:number;body:string;contentType:string;binary:boolean;retryAfter?:string}
interface SocketEvent {id:number;type:'open'|'message'|'error'|'close';data?:string}
interface Transport extends Vault {
  readDrafts(input:{owner:string}):Promise<{value:string}>;
  writeDrafts(input:{owner:string,value:string}):Promise<void>;
  request(input:RequestData):Promise<Reply>;
  hasSession():Promise<{available:boolean}>;
  loadTelegramHandoff():Promise<{available:boolean;verifier?:string;expires?:number;attempt?:string}>;
  saveTelegramHandoff(value:{verifier:string;expires:number;attempt?:string}):Promise<void>;
  clearTelegramHandoff():Promise<void>;
  connect(data:{id:number}):Promise<void>;
  send(data:{id:number,data:string}):Promise<void>;
  close(data:{id:number}):Promise<void>;
  addListener(name:'socket',fn:(event:SocketEvent)=>void):Promise<PluginListenerHandle>;
}
const native=registerPlugin<Transport>('Transport');
export const drafts={
  async load(owner:string){
    if(__QA__)return sessionStorage.getItem('qa-drafts-'+owner)||'';
    return (await native.readDrafts({owner})).value;
  },
  async save(owner:string,value:string){
    if(__QA__)return sessionStorage.setItem('qa-drafts-'+owner,value);
    await native.writeDrafts({owner,value});
  }
};
export const telegramPendingStore={
  async load(){
    const data=await native.loadTelegramHandoff();
    if(!data.available)return null;
    if(typeof data.verifier!=='string'||typeof data.expires!=='number')throw Error('Invalid handoff');
    return {verifier:data.verifier,expires:data.expires,attempt:data.attempt};
  },
  save:(value:{verifier:string;expires:number;attempt?:string})=>native.saveTelegramHandoff(value),
  clear:()=>native.clearTelegramHandoff()
};
export const telegramAttemptStore={
  async load(){
    const value=await telegramPendingStore.load();
    if (!value?.attempt) return null;
    return {...value,attempt:value.attempt};
  },
  save:telegramPendingStore.save,
  clear:telegramPendingStore.clear
};
const dedupe=discardDuplicates<Reply>();
let generation=0;
function purge(){
  generation++;
  for(const name of Object.keys(localStorage)){
    if(!/^(tc_(games_enabled|theme|anim_disabled|eclipse_\w+|auth_lang|auth_reduced|hero_collapsed)|choy_hero_collapsed)$/.test(name))localStorage.removeItem(name);
  }
  sessionStorage.clear();
}
export async function prepareSession(){
  const driver=__QA__ ? (await import('../tests/qa.ts')).fixture : native;
  const active=await driver.hasSession();
  const session=makeSession(active.available,driver,purge);
  if(__QA__) {
    const save=session.save;
    session.save=async (value)=>{
      const access=await save({...value,refreshToken:'stored'});
      sessionStorage.setItem('qa-session','1');
      return access;
    };
  }
  return session;
}
export function encode(blob:Blob):Promise<string>{
  if(blob.size>10*1024*1024) return Promise.reject(Error('Fayl 10 MB dan katta.'));
  return new Promise((ok,fail)=>{
    const reader=new FileReader();
    reader.onload=()=>ok(String(reader.result).split(',')[1]);
    reader.onerror=()=>fail(Error('Fayl o‘qilmadi.'));
    reader.readAsDataURL(blob);
  });
}
async function partsOf(form:FormData){
  const parts:Part[]=[];
  for (const [name,item] of form.entries()){
    if (typeof item==='string') parts.push({name,value:item});
    else parts.push({name,filename:item.name, mime:item.type||'application/octet-stream',base64:await encode(item)});
  }
  return parts;
}
const abortError=()=>new DOMException('Vaqt tugadi','AbortError');
function abortIfNeeded(signal?:AbortSignal|null){
  if(signal?.aborted)throw abortError();
}
function waitForRead<T>(reply:Promise<T>,signal?:AbortSignal|null){
  if(!signal)return reply;
  return new Promise<T>((resolve,reject)=>{
    const abort=()=>reject(abortError());
    signal.addEventListener('abort',abort,{once:true});
    if(signal.aborted)abort();
    void reply.then(resolve,reject).finally(()=>signal.removeEventListener('abort',abort));
  });
}
// The UI receives the same Response contract for JSON, CSV, PDF and file uploads.
export async function request(url:string,options:RequestInit={}){
  const path=apiPath(url);
  abortIfNeeded(options.signal);
  if(__QA__ && !navigator.onLine)throw new TypeError('Internet yo‘q. Ulangach qayta urinib ko‘ring.');
  if(__QA__)return fetch(path,options);
  const method=(options.method||'GET').toUpperCase();
  const authorization=new Headers(options.headers).get('Authorization') || undefined;
  const input:RequestData={path,method,authorization};
  if(options.body instanceof FormData) input.parts=await partsOf(options.body);
  else if(typeof options.body==='string') input.body=options.body;
  else if(options.body!=null)throw new TypeError('Qo‘llanmaydigan format');
  const send=()=>native.request(input);
  let reply:Reply;
  try {
    // app.js shares columns reads and invalidates them on writes or workspace events.
    const columnsRead = /^\/api\/workspaces\/[^/?]+\/columns(?:\?|$)/.test(path);
    const pending=method==='GET' && !columnsRead && path!=='/api/timers/active' && !path.includes('/auth/') && !path.includes('link-token') && !path.includes('/export/')
      ? dedupe(generation+'|'+path+'|'+(authorization||''),send) : send();
    // Cancel this reader without interrupting other readers of a shared native request.
    reply=await (method==='GET'?waitForRead(pending,options.signal):pending);
  } catch {
    if(method==='GET')abortIfNeeded(options.signal);
    throw new TypeError('Server bilan bog‘lanib bo‘lmadi. Ulanishni tekshiring.');
  }
  // An auth mutation can have completed on the server. Never discard or replay it on a timer.
  if(method==='GET')abortIfNeeded(options.signal);
  const headers=new Headers({'Content-Type':reply.contentType || 'application/octet-stream'});
  if(reply.retryAfter)headers.set('Retry-After',String(reply.retryAfter));
  const body=reply.status===204 || reply.status===205 || reply.status===304 ? null :
    reply.binary ? Uint8Array.from(atob(reply.body), c=>c.charCodeAt(0)) : reply.body;
  return new Response(body,{status:reply.status,headers});
}
let nextSocket=0;
class NativeSocket {
  readonly id=++nextSocket;
  readyState:number=WebSocket.CONNECTING;
  onopen?:()=>void; onclose?:()=>void; onerror?:()=>void; onmessage?:(event:{data:string})=>void;
  private handle?:PluginListenerHandle;
  constructor(){void this.start()}
  private async start(){
    try {
      const handle=await native.addListener('socket',event=>{
        if(event.id!==this.id || this.readyState===WebSocket.CLOSED)return;
        if(event.type==='open'){this.readyState=WebSocket.OPEN; this.onopen?.()}
        if(event.type==='message')this.onmessage?.({data:event.data||''});
        if(event.type==='error')this.fail();
        if(event.type==='close')this.finish();
      });
      if(this.readyState===WebSocket.CLOSED){await handle.remove();return}
      this.handle=handle;
      await native.connect({id:this.id});
    } catch {this.fail()}
  }
  send(data:string){
    if(this.readyState!==WebSocket.OPEN)throw Error('Ulanish yo‘q');
    void native.send({id:this.id,data}).catch(()=>this.fail());
  }
  private finish(){
    if(this.readyState===WebSocket.CLOSED)return;
    this.readyState=WebSocket.CLOSED;
    void this.handle?.remove();
    this.onclose?.();
  }
  private fail(){if(this.readyState!==WebSocket.CLOSED){this.onerror?.(); this.finish()}}
  close(){
    if(this.readyState===WebSocket.CLOSED)return;
    this.finish();
    void native.close({id:this.id}).catch(()=>{});
  }
}
export function socket(){
  if(__QA__)return new WebSocket('ws://'+location.host+'/ws');
  return new NativeSocket();
}
