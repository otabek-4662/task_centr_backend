// Compiled only for the isolated Playwright server. No account material is stored.
export const fixture={
  async hasSession(){return {available:sessionStorage.getItem('qa-session')==='1'}},
  async refresh(){
    const result=await fetch('/api/auth/refresh',{method:'POST'});
    if(!result.ok){
      const error=await result.json().catch(()=>({}));
      const code=result.status===503 ? 'SESSION_UNAVAILABLE'
        : error.errorCode || (result.status===429 ? 'SESSION_RATE_LIMITED' : 'NETWORK_ERROR');
      throw Object.assign(Error('Synthetic refresh failure'),{code,data:{retryAfterSeconds:Number(result.headers.get('Retry-After')||5)}});
    }
    return {token:(await result.json()).data.accessToken};
  },
  async logout(){await fetch('/api/auth/logout',{method:'POST'})}
};
