interface SavedHandoff {verifier:string; expires:number}
interface PendingHandoff extends SavedHandoff {busy:boolean}
interface PendingStore {
  load:()=>Promise<SavedHandoff|null>;
  save:(value:SavedHandoff)=>Promise<void>;
  clear:()=>Promise<void>;
}
export function createHandoff(now:()=>number=Date.now){
  let active:PendingHandoff|undefined;
  function pending(){
    if(active&&now()>=active.expires)active=undefined;
    return active;
  }
  return {
    begin(verifier:string){
      if(pending())return null;
      active={verifier,expires:now()+5*60*1000,busy:false};
      return active;
    },
    restore(value:SavedHandoff){
      if(pending()||!canonical.test(value.verifier)||!Number.isSafeInteger(value.expires)||value.expires<=now()||value.expires>now()+5*60*1000)return false;
      active={...value,busy:false};return true;
    },
    claim(){
      const current=pending();
      if(!current||current.busy)return null;
      current.busy=true;return current;
    },
    finish(current:PendingHandoff,success:boolean){
      if(active!==current||!pending())return false;
      if(success)active=undefined;else current.busy=false;
      return true;
    },
    isCurrent(current:PendingHandoff){return pending()===current;},
    restart(){active=undefined;},
    pending:()=>Boolean(pending())
  };
}

import {ORIGIN,allowExternal} from './policy.ts';

type Choice={flowId:string;accounts:unknown[]};
interface NativeDependencies {
  pendingStore?:PendingStore;
  open:(url:string)=>Promise<void>;
  request:(path:string,options:RequestInit)=>Promise<Response>;
  choose:(data:Choice)=>void|Promise<void>;
  signedIn:()=>boolean;
  onError:(message:string)=>void;
  confirmRestart:()=>boolean;
}
const format=/^[\w-]{43}$/;
const canonical=/^[A-Za-z0-9_-]{42}[AEIMQUYcgkosw048]$/;
export async function launchTelegramBrowser(url:string,launch:(options:{url:string})=>Promise<void>){
  if(!allowExternal(url)||!url.startsWith(ORIGIN+'/api/v2/auth/telegram/authorize?android_challenge=')||!format.test(url.split('=').pop()||''))throw Error('LINK');
  await launch({url});
}
function url64(bytes:Uint8Array){return btoa(String.fromCharCode(...bytes)).replace(/\+/g,'-').replace(/\//g,'_').replace(/=+$/,'')}

/** The same flow is used by the native shell and deterministic integration tests.
 * The native shell can persist a short-lived verifier in its encrypted vault.
 */
export function createTelegramNativeFlow(deps:NativeDependencies,now:()=>number=Date.now){
  const handoff=createHandoff(now);
  let exchanging=false,starting=false;
  async function restore(){
    if(!deps.pendingStore)return;
    const stored=await deps.pendingStore.load();
    handoff.restart();
    if(stored&&!handoff.restore(stored))await deps.pendingStore.clear();
  }
  async function forget(){
    handoff.restart();
    await deps.pendingStore?.clear();
  }
  let lastCompletedCode:string|undefined;
  return {
    async start(){
      if(deps.signedIn())return;
      if(exchanging||starting){deps.onError("Telegram tasdig‘i tekshirilmoqda. Biroz kuting.");return;}
      starting=true;
      try{
        await restore();
        if(deps.signedIn())return;
        if(handoff.pending()){
          if(!deps.confirmRestart())return;
          handoff.restart();
        }
        const pending=handoff.begin(url64(crypto.getRandomValues(new Uint8Array(32))));
        if(!pending)return;
        await deps.pendingStore?.save({verifier:pending.verifier,expires:pending.expires});
        const digest=await crypto.subtle.digest('SHA-256',new TextEncoder().encode(pending.verifier));
        if(handoff.isCurrent(pending)&&!deps.signedIn())await deps.open(ORIGIN+'/api/v2/auth/telegram/authorize?android_challenge='+url64(new Uint8Array(digest)));
      }catch{
        try{await forget();}catch{/* remain fail closed */}
        deps.onError('Telegram kirishini boshlashda xatolik. Qayta urinib ko‘ring.');
      }finally{starting=false;}
    },
    async acceptCode(code:string){
      if(deps.signedIn()||exchanging||starting||code===lastCompletedCode||!format.test(code))return;
      exchanging=true;
      try{
        try{await restore();}catch{deps.onError('Telegram tasdiqlash sessiyasini tiklab bo‘lmadi. Telegram orqali qayta kiring.');return;}
        if(deps.signedIn())return;
        const exchange=handoff.claim();
        if(!exchange){deps.onError('Telegram tasdiqlash sessiyasi tugagan. Telegram orqali qayta kiring.');return;}
        let data:Choice;
        try{
          const response=await deps.request('/api/v2/auth/telegram/android/exchange',{method:'POST',body:JSON.stringify({code,verifier:exchange.verifier})});
          if(!response.ok)throw Error('exchange');
          ({data}=await response.json());
          if(typeof data?.flowId!=='string'||!/^[\da-f]{8}-(?:[\da-f]{4}-){3}[\da-f]{12}$/i.test(data.flowId)||!Array.isArray(data.accounts))throw Error('response');
        }catch{
          if(handoff.finish(exchange,false))deps.onError('Telegram tasdig‘i yakunlanmadi. Brauzerdagi tasdiqni yoki yangi kirishni sinab ko‘ring.');
          return;
        }
        const accepted=handoff.finish(exchange,true);
        lastCompletedCode=code;
        if(accepted)try{await deps.pendingStore?.clear();}catch{
          deps.onError('Telegram tasdiqlash sessiyasini yakunlab bo‘lmadi. Qayta kiring.');return;
        }
        if(!accepted&&!deps.signedIn()){deps.onError('Telegram tasdiqlash sessiyasi tugagan. Telegram orqali qayta kiring.');return;}
        if(accepted&&!deps.signedIn()){
          try{await deps.choose(data);}
          catch{deps.onError('Telegram hisobini tanlashda xatolik. Qayta kiring.');}
        }
      }finally{exchanging=false;}
    }
  };
}

const endpoint = '/api/v2/auth/telegram/';
const uuid = /^[0-9a-f]{8}-(?:[0-9a-f]{4}-){3}[0-9a-f]{12}$/;
const attemptTtl = 300_000;
type Attempt = SavedHandoff & {attempt:string};
export type AttemptStatus = 'WAITING'|'CHECKING'|'OFFLINE'|'EXPIRED'|'CANCELED'|'RESTART'|'ERROR'|'READY'|'THROTTLED'|'IDLE';
interface AttemptDependencies {
  pendingStore: {load:()=>Promise<Attempt|null>; save:(value:Attempt)=>Promise<void>; clear:()=>Promise<void>};
  open:(url:string)=>Promise<void>;
  request:(path:string,options:RequestInit)=>Promise<Response>;
  choose:(choice:Choice)=>void|Promise<void>;
  signedIn:()=>boolean;
  available:()=>boolean;
  onStatus:(status:AttemptStatus)=>void;
}

class TelegramRateLimit extends Error {}

export function createTelegramAttemptFlow(deps:AttemptDependencies, now=Date.now) {
  let operation:Promise<void>|undefined;
  let timer:ReturnType<typeof setTimeout>|undefined;
  let generation=0, nextCheck=0, blockedUntil=0, allowance=0;
  let visible=false, hasAttempt=false, waitingForNetwork=false;
  let cancellation:Promise<void>|undefined;

  async function post(action:string, body:object) {
    const response = await deps.request(endpoint+'android/'+action, {
      method:'POST', headers:{'Content-Type':'application/json'}, body:JSON.stringify(body)
    });
    if (!response.ok) {
      if (response.status===429) {
        const seconds=Number(response.headers.get('Retry-After'));
        blockedUntil=Math.max(blockedUntil,now()+(seconds>0&&seconds<=300?seconds:60)*1000);
        nextCheck=Math.max(nextCheck,blockedUntil);
        throw new TelegramRateLimit();
      }
      throw Error('Telegram request failed');
    }
    return (await response.json()).data;
  }

  function exclusive(run:(epoch:number)=>Promise<void>) {
    if (cancellation) return cancellation;
    if (operation) return operation;
    const epoch=generation;
    const current=run(epoch).catch(error=>{
      if(epoch===generation&&!deps.signedIn()){
        deps.onStatus(error instanceof TelegramRateLimit?'THROTTLED':deps.available()?'ERROR':'OFFLINE');
      }
    }).finally(()=>{if(operation===current)operation=undefined;});
    operation=current;
    return current;
  }

  function stopTimer() {
    clearTimeout(timer);
    timer=undefined;
  }

  function schedule() {
    if (timer!==undefined || !visible || !deps.available() || !hasAttempt || allowance<=0 || deps.signedIn()) return;
    timer=setTimeout(()=>{
      timer=undefined;
      if (!visible || !deps.available()) return;
      allowance--;
      void check().finally(schedule);
    },Math.max(0,nextCheck-now()));
  }

  async function finish(status:AttemptStatus) {
    hasAttempt=false;
    allowance=0;
    stopTimer();
    await deps.pendingStore.clear();
    deps.onStatus(status);
  }

  function check() {
    return exclusive(async epoch=>{
      if (deps.signedIn()) return;
      const pending=await deps.pendingStore.load();
      if (epoch!==generation || deps.signedIn()) return;
      if (!pending) {
        if (hasAttempt) await finish('EXPIRED');
        else if (waitingForNetwork && deps.available()) {
          waitingForNetwork=false;
          deps.onStatus('READY');
        }
        return;
      }
      hasAttempt=true;
      if (pending.expires<=now()) {
        await finish('EXPIRED');
        return;
      }
      if (!deps.available()) {deps.onStatus('OFFLINE'); return;}
      if (now()<blockedUntil) {deps.onStatus('THROTTLED'); return;}
      if (now()<nextCheck) {deps.onStatus('WAITING'); return;}
      deps.onStatus('CHECKING');
      nextCheck=now()+5000;
      const {attempt,verifier}=pending;
      const result=await post('redeem',{attempt,verifier});
      if (epoch!==generation || deps.signedIn()) return;
      if (result?.status==='PENDING') {
        deps.onStatus('WAITING');
        if (allowance<2) nextCheck=Math.max(nextCheck,now()+10000);
        return;
      }
      if (result?.status==='VERIFIED' && uuid.test(result.choice?.flowId) && Array.isArray(result.choice?.accounts)) {
        // Password or Gmail sign-in and logout also clear the native slot.
        const current=await deps.pendingStore.load();
        if (epoch!==generation || deps.signedIn() || current?.attempt!==attempt) return;
        await finish('IDLE');
        if (epoch===generation&&!deps.signedIn()) await deps.choose(result.choice);
        return;
      }
      if (result?.status==='EXPIRED') await finish('EXPIRED');
      else if (result?.status==='CANCELED') await finish('CANCELED');
      else if (['CONSUMED','INVALID','FAILED'].includes(result?.status)) await finish('RESTART');
      else throw Error('Invalid Telegram status');
    });
  }

  return {
    async retry() {
      if (cancellation) return cancellation;
      const epoch=generation;
      try {
        const pending=await deps.pendingStore.load();
        if (epoch!==generation || deps.signedIn()) return;
        if (pending) await check();
        else await this.start();
      } catch {
        if(epoch===generation&&!deps.signedIn())deps.onStatus('ERROR');
      }
    },
    start() {
      return exclusive(async epoch=>{
        if (deps.signedIn()) return;
        const saved=await deps.pendingStore.load();
        if (epoch!==generation || deps.signedIn()) return;
        if (saved) {
          hasAttempt=true;
          deps.onStatus(deps.available()?'WAITING':'OFFLINE');
          return;
        }
        if (!deps.available()) {
          waitingForNetwork=true;
          deps.onStatus('OFFLINE');
          return;
        }
        waitingForNetwork=false;
        if (now()<blockedUntil) {deps.onStatus('THROTTLED'); return;}
        deps.onStatus('CHECKING');
        const verifier=url64(crypto.getRandomValues(new Uint8Array(32)));
        const digest=await crypto.subtle.digest('SHA-256',new TextEncoder().encode(verifier));
        const {attempt}=await post('attempts',{challenge:url64(new Uint8Array(digest))});
        if (!uuid.test(attempt)) throw Error('Invalid Telegram attempt');
        if (epoch!==generation || deps.signedIn()) return;
        await deps.pendingStore.save({attempt,verifier,expires:now()+attemptTtl});
        if (epoch!==generation || deps.signedIn()) return;
        hasAttempt=true;
        nextCheck=blockedUntil;
        deps.onStatus('WAITING');
        try {
          await deps.open(ORIGIN+endpoint+'authorize?android_attempt='+attempt);
        } catch {
          if (epoch===generation) await finish('ERROR');
        }
      });
    },
    check,
    async foreground(awake:boolean) {
      if (visible===awake) return;
      visible=awake;
      stopTimer();
      if (!awake) return;
      allowance=3;
      await check();
      schedule();
    },
    cancel() {
      if (cancellation) return cancellation;
      generation++;
      stopTimer();
      allowance=0;
      waitingForNetwork=false;
      const cancelLocally=async()=>{
        try {
          const pending=await deps.pendingStore.load();
          await finish('CANCELED');
          if (pending && deps.available()) {
            // Local cancellation does not wait for the network or a previous redemption.
            void post('cancel',{attempt:pending.attempt,verifier:pending.verifier}).catch(()=>{});
          }
        } catch {
          if (!deps.signedIn()) deps.onStatus('ERROR');
        }
      };
      const current=cancelLocally().finally(()=>{if(cancellation===current)cancellation=undefined;});
      cancellation=current;
      return current;
    }
  };
}
