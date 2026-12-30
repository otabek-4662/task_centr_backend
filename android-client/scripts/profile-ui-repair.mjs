import {readFileSync} from 'node:fs';
const fragment=name=>readFileSync(new URL('./'+name,import.meta.url),'utf8');
function range(s,start,end,value){
  const a=s.indexOf(start), b=s.indexOf(end,a+start.length);
  if(a<0||b<0)throw new Error('Profile repair marker missing: '+start);
  return s.slice(0,a)+value+s.slice(b);
}
function once(s,a,b){
  if(!s.includes(a))throw new Error('Profile repair marker missing: '+a);
  return s.replace(a,()=>b);
}
export function repairProfileUI(s){
  s=range(s,'// ===== TAB 7: DEDICATED PROFILE & DEVELOPER HUB =====','window.copyCodeSnippet =',fragment('profile-app-fragment.txt'));
  s=range(s,'    // 4. User Profile, Password','    // 5. Calendar Sync',fragment('profile-team-fragment.txt'));
  s=range(s,'window.openChangePasswordModal =','window.logout = async function',fragment('profile-password-fragment.txt'));
  s=once(s,"if (currentTab === 'profile') renderProfileTab();","if (currentTab === 'profile') redrawProfilePreferences();");
  s=once(s,'const [meRes, myInvitesRes,','const [myInvitesRes,');
  s=once(s,"      api('/api/me'),\n      api('/api/invitations/me')","      api('/api/invitations/me')");
  s=once(s,'    currentUser = meRes?.data || currentUser;\n    updateSidebarUser();\n','');
  s=once(s,'window.logout = async function () {','window.logout = async function (reason) {');
  s=once(s,"let next = '#login';","let next = reason==='passwordChanged'?'#passwordChanged':'#login';");
  s=once(s,"catch { next = '#logoutFailed'; }","catch { if(reason!=='passwordChanged')next = '#logoutFailed'; }");
  s=once(s,"  if (location.hash === '#logoutFailed') {",`  if(location.hash==='#passwordChanged'){
    history.replaceState(null,'',location.pathname);
    showAuthScreen();
    loginError.textContent='Parol muvaffaqiyatli yangilandi. Barcha sessiyalar tugatildi. Yangi parol bilan qayta kiring.';
    return;
  }
  if (location.hash === '#logoutFailed') {`);
  return s;
}
export function repairProfileBinder(s){
  return once(s,"      case 'save-profile':",`      case 'retry-profile':
        call('renderProfileTab');
        break;
      case 'profile-board-mine':
        call('openProfileMineBoard');
        break;
      case 'save-profile':`);
}
export function repairProfileAuthFlow(s){
  return once(s,`        await request('/api/users/me',{name},'PATCH',true);
        currentUser.name = name;
        document.getElementById('prof-name-input').value = name;`,`        const epoch=sessionEpoch;
        const updated=await request('/api/users/me',{name},'PATCH',true);
        if(!window.applyProfileUsernameChange(updated,epoch))throw {status:409};`);
}
export const profileLayoutRepair='\n'+fragment('profile-layout.css');
