/** Shared by attachment/export downloads; the UI supplies its existing session refresh coordinator. */
export async function withFileSession<T extends {status:number}>(access:()=>string|null,refresh:()=>Promise<unknown>,current:()=>boolean,run:(token:string)=>Promise<T>,retry=true):Promise<T>{
  const token=access();
  if(!token||!current())throw Error('AUTH');
  let response=await run(token);
  if(!current())throw Error('AUTH');
  if(response.status===401 && retry){
    if(access()===token)await refresh();
    const next=access();
    if(!current()||!next)throw Error('AUTH');
    response=await run(next);
    if(!current())throw Error('AUTH');
  }
  if(response.status===401)throw Error('AUTH');
  return response;
}
