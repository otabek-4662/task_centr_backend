// Keep authentication recovery separate from the login UI and the current board.
let androidSessionRecovery = null;
let androidWorkspaceOpening = null;

function clearAndroidSessionRecovery() {
  if (!androidSessionRecovery) return;
  clearTimeout(androidSessionRecovery.timer);
  androidSessionRecovery.notice?.remove();
  androidSessionRecovery = null;
}

function sessionRetryNotice(state, text, label, action) {
  if (state.workspace) {
    window.cupLoader.sessionRetry(text, label, action);
    return;
  }
  if (!state.notice) {
    state.notice = document.createElement('section');
    state.notice.id = 'session-retry';
    const status = document.createElement('span');
    status.setAttribute('role', 'status');
    const button = document.createElement('button');
    button.type = 'button';
    state.notice.append(status, button);
    document.body.append(state.notice);
  }
  state.notice.firstElementChild.textContent = text;
  const button = state.notice.lastElementChild;
  button.textContent = label;
  button.onclick = action;
}

function showAndroidSessionRecovery(error, workspace) {
  const state = androidSessionRecovery ??= {workspace, epoch:sessionEpoch, delay:2000};
  if (state.lastError === error) return;
  state.lastError = error;
  clearTimeout(state.timer);
  state.required = error?.code === 'SESSION_RECOVERY_REQUIRED';
  const rateLimit = error?.code === 'SESSION_RATE_LIMITED' ? Number(error.data?.retryAfterSeconds || 5) * 1000 : 0;
  state.retryAfter = rateLimit ? Date.now() + rateLimit : 0;

  if (state.required) {
    sessionRetryNotice(state, 'Avvalgi sessiyani avtomatik tiklab bo‘lmadi.', 'Qayta kirish', () => {
      if (state === androidSessionRecovery) void window.logout();
    });
    return;
  }

  sessionRetryNotice(state, 'Sessiya tiklanmoqda. Ulanish tiklanganda avtomatik davom etadi.',
    'Qayta urinish', () => void retryAndroidSession());
  scheduleSessionRetry(state, Math.max(state.delay, rateLimit));
  state.delay = Math.min(state.delay * 2, 30000);
}

function requireAndroidLogin() {
  clearAndroidSessionRecovery();
  ++sessionEpoch;
  token = null;
  disconnectWebSocket();
  if (currentUserId) {
    document.getElementById('app-shell').hidden = true;
    history.replaceState(null, '', '/#sessionExpired');
    location.reload();
    return;
  }
  showAuthScreen();
  loginError.textContent = 'Sessiya tugagan. Qayta kiring.';
}

function handleAndroidRefreshError(error) {
  if (error?.code === 'SESSION_EXPIRED') {
    requireAndroidLogin();
  } else if (currentUserId && browserSession.available() && !androidSessionRecovery?.workspace) {
    showAndroidSessionRecovery(error, false);
  }
}

function completeAndroidRefreshRecovery() {
  if (androidSessionRecovery && !androidSessionRecovery.workspace) {
    clearAndroidSessionRecovery();
    resumeAndroidData();
  }
}

function openAndroidWorkspace() {
  if (androidWorkspaceOpening) return androidWorkspaceOpening;
  const epoch = sessionEpoch;
  androidWorkspaceOpening = initCore().then(() => {
    if (epoch === sessionEpoch) clearAndroidSessionRecovery();
  }).catch(error => {
    if (epoch !== sessionEpoch) return;
    if (!browserSession.available() || error?.code === 'SESSION_EXPIRED') throw error;
    showAndroidSessionRecovery(error, true);
  }).finally(() => { androidWorkspaceOpening = null; });
  return androidWorkspaceOpening;
}

function scheduleSessionRetry(state, delay) {
  clearTimeout(state.timer);
  if (!Mobile.awake) return;
  state.timer = setTimeout(() => {
    if (state === androidSessionRecovery) void retryAndroidSession();
  }, Math.min(delay, 2147483647));
}

async function retryAndroidSession() {
  const state = androidSessionRecovery;
  if (!state || state.required || state.busy || state.epoch !== sessionEpoch || !Mobile.awake) return;
  const remaining = state.retryAfter - Date.now();
  if (remaining > 0) return scheduleSessionRetry(state, remaining);
  state.busy = true;
  clearTimeout(state.timer);
  try {
    if (state.workspace) await openAndroidWorkspace();
    else await refreshAuthToken();
  } catch (error) {
    if (state === androidSessionRecovery && !browserSession.available()) requireAndroidLogin();
  } finally { state.busy = false; }
}
