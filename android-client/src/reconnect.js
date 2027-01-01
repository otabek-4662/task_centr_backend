// Subscribe before taking the HTTP snapshot. A failed handshake must not block the board.
let reconnectTicket;
function cancelReconnectTicket() {
  clearTimeout(reconnectTicket?.timer);
  reconnectTicket = null;
}
function refreshAfterConnect() {
  if (!token || !Mobile.awake) return;
  if (currentWsId) queueBoardSync();
  else void openWorkspaceBoard();
  chatBlockEpoch = -1;
  if (currentTab === 'chat') void loadChatTab();
  void refreshNotificationsBadge();
}
function resumeAndroidData() {
  if (!token || !Mobile.awake) return;
  cancelReconnectTicket();
  if (focusTimerLoadedOnce) void loadActiveFocusTimer();
  if (stompReady && ws?.readyState === WebSocket.OPEN) return refreshAfterConnect();
  const ticket = reconnectTicket = {epoch:sessionEpoch,workspace:currentWsId};
  ticket.timer = setTimeout(()=>{
    if (ticket !== reconnectTicket || ticket.epoch !== sessionEpoch) return;
    cancelReconnectTicket();
    if (ticket.workspace === currentWsId) refreshAfterConnect();
  },1500);
  initWebSocket();
}
function connectedAndroidData(reconnecting) {
  const ticket = reconnectTicket;
  cancelReconnectTicket();
  if (!ticket && !reconnecting) return;
  if (ticket && (ticket.epoch !== sessionEpoch || ticket.workspace !== currentWsId)) return;
  // A late subscription must catch up even if the HTTP fallback ran.
  refreshAfterConnect();
}
