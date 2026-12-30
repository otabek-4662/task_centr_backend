import {registerPlugin,type PluginListenerHandle} from '@capacitor/core';
import {withFileSession} from './file-session.ts';
import {apiPath} from './policy.ts';
import {chatFileReceipt} from './chat-file.ts';
type Reply={status:number;receiptJson?:string;name?:string};
interface Progress {id:number;phase:string;bytes:number;total:number}
interface TransferDriver {
  downloadFile(options:{id:number;path:string;authorization:string;name:string}):Promise<Reply>;
  uploadFile(options:{id:number;path:string;authorization:string}):Promise<Reply>;
  cancelFileTransfer(options:{id:number}):Promise<void>;
  interruptedFileTransfer():Promise<{interrupted:boolean}>;
  addListener(name:'fileProgress',listener:(progress:Progress)=>void):Promise<PluginListenerHandle>;
}
const driver=registerPlugin<TransferDriver>('Transport');
let id=0,busy=false;
type Context=[()=>string|null,()=>Promise<unknown>,()=>boolean];
function error(status:number):Error{
  if(status===413)return Error('Fayl 10 MB dan katta.');
  if(status===403)return Error('Faylga ruxsat yo‘q.');
  if(status===404)return Error('Fayl topilmadi.');
  return Error('Fayl uzatilmadi (HTTP '+status+'). Qayta urinib ko‘ring.');
}
async function transfer(path:string,name:string|undefined,context:Context){
  if(busy)throw Error('Boshqa fayl uzatilmoqda.');
  const route=apiPath(path),[access,refresh,current]=context;
  const transferId=++id;
  busy=true;
  let cancelled=false, handle:PluginListenerHandle|undefined, scopeCheck:ReturnType<typeof setInterval>|undefined;
  const panel=document.createElement('div');
  panel.setAttribute('role','group');
  panel.setAttribute('aria-label','Fayl uzatish');
  panel.style.cssText='position:fixed;z-index:99999;bottom:max(16px,env(safe-area-inset-bottom));left:12px;right:12px;background:var(--surface,#fff);color:var(--text,#152332);border:1px solid var(--line,#aaa);border-radius:12px;box-shadow:0 4px 24px #0004;padding:12px;display:flex;gap:8px;align-items:center;justify-content:space-between';
  const label=document.createElement('span');
  label.setAttribute('role','status');label.setAttribute('aria-live','polite');
  label.textContent=name?'Tayyorlanmoqda…':'Fayl tanlanmoqda…';
  const cancel=document.createElement('button');cancel.type='button';cancel.className='btn-action btn-soft';
  cancel.textContent='Bekor qilish';cancel.style.minHeight='48px';
  cancel.onclick=()=>{
    cancelled=true;cancel.disabled=true;label.textContent='Bekor qilinmoqda…';
    void driver.cancelFileTransfer({id:transferId}).catch(()=>{});
  };
  panel.append(label,cancel);document.body.append(panel);
  try{
    handle=await driver.addListener('fileProgress',p=>{
      if(p.id!==transferId||cancelled)return;
      const phases:Record<string,string>={saving:'Saqlanmoqda',downloading:'Yuklab olinmoqda',uploading:'Yuborilmoqda',preparing:'Tayyorlanmoqda'};
      const phase=phases[p.phase]||'Fayl uzatilmoqda';
      label.textContent=phase+(p.total>0?' · '+Math.min(100,Math.floor(p.bytes*100/p.total))+'%':' · '+Math.floor(p.bytes/1024)+' KB');
    });
    const alive=()=>!cancelled&&current();
    scopeCheck=setInterval(()=>{if(!current()&&!cancelled){cancelled=true;void driver.cancelFileTransfer({id:transferId}).catch(()=>{});}},150);
    const run=async(token:string)=>{
      const options={id:transferId,path:route,authorization:'Bearer '+token};
      const result=name===undefined?await driver.uploadFile(options):await driver.downloadFile({...options,name});
      if(name===undefined && result.status===401 && alive()){
        // A POST is never automatically replayed. Refresh only for the next explicit upload.
        if(access()===token)await refresh();
        throw Error('Sessiya yangilandi. Faylni qayta tanlab yuboring.');
      }
      return result;
    };
    let result:Reply;
    try{result=await withFileSession(access,refresh,alive,run,name!==undefined)}
    catch(e){if(cancelled&&(e as {code?:string})?.code!=='FILE_TRANSFER_FAILED')throw Object.assign(Error('Bekor qilindi.'),{code:'CANCELLED'});throw e}
    if(result.status<200 || result.status>=300)throw error(result.status);
    return result;
  }finally{
    if(scopeCheck!==undefined)clearInterval(scopeCheck);
    await handle?.remove().catch(()=>{});
    panel.remove();busy=false;
  }
}
export const nativeFiles={
  download:(path:string,name:string,...context:Context)=>transfer(path,name,context),
  upload:(path:string,...context:Context)=>transfer(path,undefined,context),
  async uploadChat(...context:Context){const result=await transfer('/api/files/upload',undefined,context);return chatFileReceipt(result.receiptJson,result.name);},
};
export async function recoverTransfer(){
  const result=await driver.interruptedFileTransfer();
  return result.interrupted;
}
