// Executed in the same scope as the pinned app.js. No off-device scripts.
// A form can send relationship IDs only after metadata for its own board is valid.
let boardMetadataState=null, mobileTaskFormCurrent=null;
function beginMobileBoardMetadata(wsId,version){
  boardMetadataState={wsId,version,epoch:sessionEpoch,status:'pending'};
}
function currentMobileBoardMetadata(wsId,version){
  const state=boardMetadataState;
  return state&&state.wsId===wsId&&state.version===version&&state.epoch===sessionEpoch&&
    currentWsId===wsId&&boardLoadVersion===version;
}
function finishMobileBoardMetadata(wsId,version,ready){
  if(currentMobileBoardMetadata(wsId,version))boardMetadataState.status=ready?'ready':'failed';
}
function canOpenMobileTaskForm(){
  if(currentWsId&&colsData.length&&currentMobileBoardMetadata(currentWsId,boardLoadVersion)){
    if(boardMetadataState.status==='ready')return true;
    if(boardMetadataState.status==='pending'){
      showToast('Vazifa ma’lumotlari yuklanmoqda. Birozdan keyin qayta oching.');
      return false;
    }
  }
  showToast('Vazifa ma’lumotlari yuklanmadi. Doska qayta yuklanmoqda.');
  if(currentWsId)void loadBoard(currentWsId);
  return false;
}
async function startMobile(){
  await init();
  await Mobile.attach({
    back(){
      if (authFlow.open()) {authFlow.action('close'); return true}
      if (homeMethods.open) {homeMethods.close(); return true}
      if (document.querySelector('#bottom-sheet.active')) {closeSheet(); return true}
      if (history.state?.tcEntry && !token) {history.back(); return true}
      if (!token && home.hidden && !loginBusy) {showHome(); return true}
      if (token && currentTab!=='board') {switchTab('board');return true}
      return false;
    },
    signedIn:()=>Boolean(token),
    message:showErrorNotification,
    telegramError(text){
      if(token)return;
      if(authFlow.open()){authFlow.reportError(text);return;}
      if(homeMethods.open)homeMethods.close();
      openHomeAuth('login');
      loginError.textContent=text;
    },
    suspend(){
      disconnectWebSocket();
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
      if(offline && currentWsId) loadBoard(currentWsId);
      if(focusTimerLoadedOnce) loadActiveFocusTimer();
    },
    task(id){
      initialTaskId=id;
      if(!token){if(!home.hidden)openHomeAuth('login');return}
      if(document.querySelector('#bottom-sheet.active'))closeSheet();
      switchTab('board');
      loadWorkspacesList().catch(()=>showErrorNotification('Vazifani ochib bo‘lmadi.'));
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
async function loadMobileBoardMetadata(wsId,version){
  const optional=path=>api(path,{silent:true}).then(r=>r?.data).catch(()=>null);
  const [members,labels,directions,sprints]=await Promise.all([
    optional(endpoints.members(wsId)),optional(endpoints.labels(wsId)),
    optional(endpoints.directions(wsId)),optional(endpoints.sprints(wsId))
  ]);
  if(!currentMobileBoardMetadata(wsId,version)||!token)return;
  finishMobileBoardMetadata(wsId,version,[members,labels,directions,sprints].every(Array.isArray));
  if(Array.isArray(members)) workspaceMembers=members.filter(m=>m.name!=='Taklif etilgan');
  if(Array.isArray(labels)) workspaceLabels=labels;
  if(Array.isArray(directions)) workspaceDirections=directions;
  if(Array.isArray(sprints)) workspaceSprints=sprints;
  // Do not reset inputs in a sheet the user opened while metadata was pending.
  if(!window._tcSheetOpen)renderFormPickers();
  populateBoardToolbarSelects();
  applyFilters();
}
