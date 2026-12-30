// V2 uses canonical shared board metadata and chat state.
function closeMobileMore(){const menu=document.getElementById('mobile-more-menu');if(menu?.open)menu.close();}
function initMobileMore(){
  const menu=document.getElementById('mobile-more-menu'),button=document.getElementById('mobile-more-button');
  if(!menu||!button)return;
  button.addEventListener('click',()=>{if(!menu.open){menu.showModal();button.setAttribute('aria-expanded','true');}});
  document.getElementById('mobile-more-close')?.addEventListener('click',closeMobileMore);
  menu.addEventListener('close',()=>button.setAttribute('aria-expanded','false'));
  menu.addEventListener('click',event=>{if(event.target===menu){const r=menu.getBoundingClientRect();if(event.clientX<r.left||event.clientX>r.right||event.clientY<r.top||event.clientY>r.bottom)closeMobileMore();}});
}
async function startMobile(){
  initMobileMore();
  await init();
  await Mobile.attach({
    back(){
      if (authFlow.open()) {authFlow.action('close'); return true}
      if (homeMethods.open) {homeMethods.close(); return true}
      if (document.getElementById('mobile-more-menu')?.open) {closeMobileMore();return true}
      if (document.querySelector('#bottom-sheet.active')) {closeSheet(); return true}
      if (history.state?.tcEntry && !token) {history.back(); return true}
      if (!token && home.hidden && !loginBusy) {showHome(); return true}
      if (token && currentTab==='chat' && chatMedia.matches && chatRoomOpen) {window.chatBack();return true}
      if (token && currentTab!=='board') {switchTab('board');return true}
      return false;
    },
    signedIn:()=>Boolean(token),
    message:showErrorNotification,
    notice:showToast,
    telegramError(text){
      if(token)return;
      if(authFlow.open()){authFlow.reportError(text);return;}
      if(homeMethods.open)homeMethods.close();
      openHomeAuth('login');
      loginError.textContent=text;
    },
    suspend(){
      disconnectWebSocket();
      sakuraStageController?.pause();
      clearInterval(focusTimerInterval);
      focusTimerInterval=null;
    },
    async reconnect(offline){
      if(!token){
        if(offline && browserSession.available() && !loginBusy && !authFlow.open() && !loginName.value) location.reload();
        return;
      }
      if(isTokenExpiredOrNear(token)){
        try { await refreshAuthToken(); }
        catch { if(!browserSession.available())location.replace('/#login'); else scheduleWsReconnect(true); return; }
      }
      if(!Mobile.awake || !token)return;
      initWebSocket();
      syncSakuraSeason();
      if(offline && currentWsId) void loadBoard(currentWsId);
      if(offline && currentTab==='chat') void loadChatTab();
      if(focusTimerLoadedOnce) loadActiveFocusTimer();
    },
    task(id){
      initialTaskId=id;
      if(!token){if(!home.hidden)openHomeAuth('login');return}
      if(document.querySelector('#bottom-sheet.active'))closeSheet();
      switchTab('board');
      loadWorkspacesList().catch(()=>showErrorNotification('Vazifani ochib bo‘lmadi.'));
    },
    profile(id){
      initialProfileId=id;
      if(!token){if(!home.hidden)openHomeAuth('login');return}
      initialProfileId=null;
      if(document.querySelector('#bottom-sheet.active'))closeSheet();
      switchTab('profile');
      if(String(id)!==String(currentUserId))window.ChoySocialProfile?.openVisitor(socialProfileBridge(),id);
    },
    proof(params){if(authFlow.open())authFlow.openLink(params);else showToast('Gmail tasdig‘ini boshlagan oynaga qayting.')},
    select(data){if(homeMethods.open)homeMethods.close();openHomeAuth('login');return authFlow.accept(data)}
  });
}
startMobile().catch(window.cupLoader.fail);

function showWorkspaceLoadState(message,retry){
  const box=document.createElement('section');
  box.className='workspace-load-state';
  const label=document.createElement('p');
  label.role='status';
  label.textContent=message;
  box.append(label);
  if(retry){
    const button=document.createElement('button');
    button.id='workspace-load-retry';
    button.type='button';
    button.className='btn-action';
    button.textContent='Qayta urinish';
    button.onclick=()=>{button.disabled=true; void retry()};
    box.append(button);
  }
  document.getElementById('board-container').replaceChildren(box);
}
async function openMobileWorkspaces(){
  const epoch=sessionEpoch;
  showWorkspaceLoadState('Ish maydoni yuklanmoqda…');
  try {
    await loadWorkspacesList();
    if(epoch===sessionEpoch && !currentWsId)showWorkspaceLoadState('Ish maydoni yo‘q.',()=>openWorkspaceModal());
  } catch {
    if(epoch===sessionEpoch)showWorkspaceLoadState('Ish maydonlari yuklanmadi. Ulanishni tekshiring.',openMobileWorkspaces);
  }
}
