export const ORIGIN = 'https://task-centr-backend.onrender.com';
const uuid=/^[\da-f]{8}-(?:[\da-f]{4}-){3}[\da-f]{12}$/i;
const secret=/^[\w-]{43}$/;
export function route(input:string) {
  if (!input || input.length>1024 || /[\\\s]/.test(input)) return null;
  let u:URL;
  try { u=new URL(input) } catch { return null }
  if(u.username || u.password || u.port) return null;
  if(u.protocol==='choylashamiz:' && !u.hash){
    if(u.host==='task' && !u.search && uuid.test(u.pathname.slice(1))) return {task:u.pathname.slice(1)};
    if(u.host==='telegram' && !u.pathname && /^\?code=[\w-]{43}$/.test(u.search)) return {code:u.search.slice(6)};
  }
  if(u.origin!==ORIGIN || u.protocol!=='https:') return null;
  if(u.pathname==='/app/' && !u.hash && /^\?task=/.test(u.search) && uuid.test(u.search.slice(6))) return {task:u.search.slice(6)};
  if(u.pathname==='/app/' && !u.hash && /^\?profile=/.test(u.search) && uuid.test(u.search.slice(9))) return {profile:u.search.slice(9)};
  if(input===ORIGIN+'/auth/telegram-android')return {telegram:true};
  if(u.pathname==='/auth/verify' && !u.search){
    const p=new URLSearchParams(u.hash.slice(1));
    if([...p].length===3 && uuid.test(p.get('flow')||'') && secret.test(p.get('proof')||'') &&
       /^(LOGIN|RESET_PASSWORD|REGISTER|LINK|CHANGE_GMAIL|SET_PASSWORD|VERIFY_DEVICE)$/.test(p.get('purpose')||''))return {proof:p};
  }
  return null;
}
export function apiPath(input:string){
  const path=input.startsWith(ORIGIN)?input.slice(ORIGIN.length):input;
  const raw=path.split('?')[0];
  const chat=/^\/api\/files\/(?:chat-attachments\/)?([a-zA-Z0-9_.~%-]+)$/.exec(raw);
  if(chat&&raw.includes('%')){
    let name:string;
    try{name=decodeURIComponent(chat[1]);}catch{throw new TypeError('Noto‘g‘ri fayl manzili');}
    if(!name||name==='.'||name==='..'||/[\\/%?#\x00-\x1f\x7f]/.test(name)||name.length>255||path!==raw)throw new TypeError('Noto‘g‘ri fayl manzili');
    return path;
  }
  if(!/^\/api\/[a-zA-Z0-9_./~-]+$/.test(raw) || /[\s#\\]/.test(path) || raw.includes('//') ||
    new URL(path,ORIGIN).pathname!==raw || path.length>8192) throw new TypeError('Noto‘g‘ri API manzili');
  return path;
}
export function allowExternal(input:string){
  try {
    const u=new URL(input);
    return u.protocol==='https:' && !u.username && !u.password && !u.port &&
       (['t.me','calendar.google.com'].includes(u.hostname) ||
         (u.origin===ORIGIN && u.pathname==='/api/v2/auth/telegram/authorize' && !u.hash &&
          (!u.search || /^\?android_challenge=[\w-]{43}$/.test(u.search) ||
            (u.search.startsWith('?android_attempt=') && uuid.test(u.search.slice(17))))));
  } catch {return false}
}
export function discardDuplicates<T>(){
  const pending=new Map<string,Promise<T>>();
  return (key:string,start:()=>Promise<T>)=>{
    const active=pending.get(key);
    if(active) return active;
    const result=start().finally(()=>pending.delete(key));
    pending.set(key,result);
    return result;
  };
}
export interface Vault {
  refresh():Promise<{token:string}>;
  logout():Promise<void>;
}
export function makeSession(ready:boolean, vault:Vault, purge:()=>void){
  let version=0, pending:Promise<string>|undefined;
  const resume=()=>{
    if(!ready) return Promise.reject(new Error('AUTH'));
    if(pending) return pending;
    const start=version;
    const operation=vault.refresh().then(r=>{
      if(start!==version || !r.token) throw Error('AUTH');
      return r.token;
    }).catch(e=>{
      if(start===version && e.code==='SESSION_EXPIRED'){ ready=false;purge() }
      throw e;
    }).finally(()=>{if (pending===operation) pending=undefined});
    pending=operation;
    return operation;
  };
  return {
    available:()=>ready, resume, purge,
    async save(session:{token:string,refreshToken:string}){
      if(!session.token || session.refreshToken!=='stored')throw Error('AUTH');
      version++; pending=undefined; purge(); ready=true;
      return session.token;
    },
    async logout(){
      version++; pending=undefined; ready=false; purge();
      await vault.logout();
    }
  };
}
