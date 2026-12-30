// Compiled only for the isolated Playwright server. No account material is stored.
export const fixture={
  async hasSession(){return {available:sessionStorage.getItem('qa-session')==='1'}},
  async refresh(){
    const result=await fetch('/api/auth/refresh',{method:'POST'});
    if(!result.ok)throw Object.assign(Error('expired'),{code:'SESSION_EXPIRED'});
    return {token:(await result.json()).data.accessToken};
  },
  async logout(){await fetch('/api/auth/logout',{method:'POST'})}
};
