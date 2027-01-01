// Only the server starts or stops a focus session. This clock is display-only.
let focusRevision = 0, focusChanging = false, focusRetry, focusAnchor = 0;
let focusApproximate = false, focusDelay = 2500;

function pauseFocusDisplay() {
  ++focusRevision;
  clearTimeout(focusRetry);
  clearInterval(focusTimerInterval);
  focusTimerInterval = null;
  focusApproximate = true;
  if (activeFocusTimer) renderActiveFocusTimerBanner();
}

function setConfirmedFocus(timer) {
  clearTimeout(focusRetry);
  focusDelay = 2500;
  activeFocusTimer = timer;
  focusAnchor = performance.now();
  focusApproximate = false;
  renderActiveFocusTimerBanner();
}

function retryFocusRead() {
  focusApproximate = true;
  renderActiveFocusTimerBanner();
  clearTimeout(focusRetry);
  const epoch = sessionEpoch, revision = focusRevision;
  if (!Mobile.awake || !token) return;
  focusRetry = setTimeout(()=>{
    if (epoch === sessionEpoch && revision === focusRevision) void loadActiveFocusTimer();
  },focusDelay);
  focusDelay = Math.min(30000,focusDelay*2);
}

async function loadActiveFocusTimer() {
  if (focusChanging || !token || !Mobile.awake) return;
  const epoch = sessionEpoch, revision = ++focusRevision, owner = currentUserId;
  const current = ()=>epoch===sessionEpoch && owner===currentUserId && revision===focusRevision;
  clearTimeout(focusRetry);
  if (activeFocusTimer && !focusTimerInterval) renderActiveFocusTimerBanner();
  try {
    const res = await api('/api/timers/active',{silent:true,timeoutMs:interactiveReadTimeout});
    if (current()) setConfirmedFocus(res?.data || null);
  } catch {
    if (current()) retryFocusRead();
  }
}

async function changeFocus(action,taskId) {
  if (focusChanging || !Mobile.awake || !token || (action==='start' && !taskId)) return;
  const epoch = sessionEpoch;
  ++focusRevision;
  focusChanging = true;
  clearTimeout(focusRetry);
  try {
    const options = {method:'POST'};
    if (action==='start') options.body = JSON.stringify({taskId,targetMinutes:25});
    const res = await api('/api/timers/'+action,options);
    if (epoch !== sessionEpoch) return;
    setConfirmedFocus(action==='start' ? (res?.data || null) : null);
    haptic('notification','success');
    if (action==='start') showToast('🍅 25 daqiqalik Fokus taymeri boshlandi!');
    else {
      showToast('⏱ Taymer to‘xtatildi (+'+(res?.data?.loggedHoursAdded || 0)+' soat yozildi)');
      if (currentWsId) loadBoard(currentWsId);
      if (currentTaskId) loadWorklogs(currentTaskId);
    }
  } catch {
    // Reconcile a lost response by GET. Never replay a stop or grant XP here.
    if (epoch === sessionEpoch) retryFocusRead();
  } finally { focusChanging = false; }
}
window.startFocusTimerForCurrentTask = ()=>changeFocus('start',currentTaskId);
window.stopActiveFocusTimer = ()=>changeFocus('stop');
