import {repairProgressiveStats,repairIncrementalBoard} from './stats-kanban-repair.mjs';
function replaceOne(src, anchor, value) {
 const next=src.replace(anchor,()=>value);
 if(next===src)throw Error('Shared UI repair anchor not found: '+anchor);
 return next;
}
function editBlock(src,start,end,edit) {
 const a=src.indexOf(start),b=src.indexOf(end,a+start.length);
 if(a<0||b<0)throw Error('Shared UI repair block not found: '+start);
 return src.slice(0,a)+edit(src.slice(a,b))+src.slice(b);
}
export function repairKeyboardBinder(source){
 return replaceOne(source,"  document.addEventListener('keydown', function (e) {",
   "  document.addEventListener('keydown', function (e) {\n    if(e.isComposing || e.keyCode===229) return;");
}
export function repairMobileMetadataSafety(source){
 let s=source;
 const r=(a,b)=>{s=replaceOne(s,a,b)};
 s=editBlock(s,'async function loadBoard(wsId) {','function populateBoardToolbarSelects(',b=>{
  b=replaceOne(b,'  currentWsId = wsId;','  currentWsId = wsId;\n  beginMobileBoardMetadata(wsId,version);');
  return replaceOne(b,'  } catch (e) {\n    if (version !== boardLoadVersion || wsId !== currentWsId) return;',
    '  } catch (e) {\n    if (version !== boardLoadVersion || wsId !== currentWsId) return;\n    finishMobileBoardMetadata(wsId,version,false);');
 });
 r('function populateBoardToolbarSelects() {','function populateBoardToolbarSelects(forceForm=false) {');
 r('  // Form selects (Column & Sprint)','  if(window._tcSheetOpen&&!forceForm)return;\n  // Form selects (Column & Sprint)');
 r('function renderFormPickers() {','function renderFormPickers(forceForm=false) {\n  if(window._tcSheetOpen&&!forceForm)return;');
 r('  if (wsId !== currentWsId && currentTaskId) closeSheet();',
   '  if (wsId !== currentWsId && (currentTaskId||window._tcSheetOpen)) closeSheet();');
 r('function hideAllSheetViews() {\n  ++sheetRevision;','function hideAllSheetViews() {\n  mobileTaskFormCurrent=null;\n  ++sheetRevision;');
 r('window.closeSheet = function (fromPopState = false) {\n  ++sheetRevision;','window.closeSheet = function (fromPopState = false) {\n  mobileTaskFormCurrent=null;\n  ++sheetRevision;');
 s=editBlock(s,'window.openSheet =','window.switchDetailSubtab =',b=>{
   b=replaceOne(b,"  haptic('impact', 'light');",`  const editing=mode==='create'||mode==='edit';
  if(editing&&!canOpenMobileTaskForm())return;
  haptic('impact', 'light');`);
   b=replaceOne(b,'  const sheetCurrent = taskScopeGuard(taskId);',`  const sheetCurrent = taskScopeGuard(taskId);
  if(editing){populateBoardToolbarSelects(true);renderFormPickers(true);}`);
   b=replaceOne(b,"    document.getElementById('f-sprint').value = task.sprintId || '';",`    const sprintSelect=document.getElementById('f-sprint');
    // Completed (or otherwise unavailable) existing sprint stays selected in its own edit.
    if(task.sprintId&&!Array.from(sprintSelect.options).some(o=>o.value===String(task.sprintId))){
      const existingSprint=workspaceSprints.find(s=>String(s.id)===String(task.sprintId));
      const opt=document.createElement('option');
      opt.value=String(task.sprintId);
      opt.textContent=existingSprint?\`\${existingSprint.name} (\${existingSprint.status})\`:'Joriy sprint (saqlanadi)';
      sprintSelect.appendChild(opt);
    }
    sprintSelect.value=task.sprintId||'';`);
   // Set save capability only after the particular form has been populated.
   const marker='    if (isTma && tg.MainButton) {';
   const first=b.indexOf(marker),second=b.indexOf(marker,first+marker.length);
   if(first<0||second<0)throw Error('Task form completion anchors');
   b=b.slice(0,second)+'    mobileTaskFormCurrent=sheetCurrent;\n'+b.slice(second);
   b=b.slice(0,first)+'    mobileTaskFormCurrent=sheetCurrent;\n'+b.slice(first);
   return b;
 });
 r('window.saveTask = async function () {\n  if (savingTask) return;',
   "window.saveTask = async function () {\n  if (savingTask) return;\n  if(!mobileTaskFormCurrent?.()){showErrorNotification('Vazifa oynasi eskirgan. Qayta oching.');return;}");
 // The inline quick-add handler runs before the delegated keyboard listener.
 r("if (e.key === 'Enter') quickAddTask(qInp, c.id);","if (e.key === 'Enter'&&!e.isComposing&&e.keyCode!==229) quickAddTask(qInp, c.id);");
 return s;
}
export function repairTaskUI(source){
 let s=source;
 const r=(a,b)=>{s=replaceOne(s,a,b)};
 r('let currentTaskId = null;','let currentTaskId = null;\nlet sheetRevision = 0;');
 r('function hideAllSheetViews() {',`function taskScopeGuard(taskId = currentTaskId) {
  const epoch=sessionEpoch, wsId=currentWsId, revision=sheetRevision;
  return ()=>epoch===sessionEpoch && wsId===currentWsId && revision===sheetRevision && taskId===currentTaskId;
}
const pendingTaskUploads=new Set();
function hideAllSheetViews() {
  ++sheetRevision;`);
 r('window.closeSheet = function (fromPopState = false) {','window.closeSheet = function (fromPopState = false) {\n  ++sheetRevision;\n  currentTaskId=null;');
 r('  currentTaskId = taskId;\n  if (isTma','  currentTaskId = taskId;\n  const sheetCurrent = taskScopeGuard(taskId);\n  if (isTma');
 s=editBlock(s,'async function getOrFetchTask(','window.openSheet =',b=>{
   b=replaceOne(b,'  if (!taskId) return null;','  if (!taskId) return null;\n  const epoch=sessionEpoch, workspaceId=currentWsId;');
   return replaceOne(b,'      task = res?.data || res;','      if(epoch!==sessionEpoch || workspaceId!==currentWsId) return null;\n      task = res?.data || res;');
 });
 s=editBlock(s,'window.openSheet =','window.switchDetailSubtab =',b=>{
   const target='    const task = await getOrFetchTask(taskId);\n    if (!task) return closeSheet();';
   if(b.split(target).length-1!==3)throw Error('openSheet anchor count');
   return b.replaceAll(target,'    const task = await getOrFetchTask(taskId);\n    if (!sheetCurrent()) return;\n    if (!task) return closeSheet();');
 });
 for(const [name,next] of [
   ['loadChecklists','window.addChecklist ='],['loadSubtasks','window.addSubtask ='],
   ['loadWorklogs','window.addWorklog ='],['loadComments','window.addComment ='],
   ['loadAttachments','async function downloadTaskAttachment('],['loadActivities','// ===== Tab Navigation'],
   ['loadDependencies','window.addTaskDependency =']
 ]){
  s=editBlock(s,`async function ${name}(taskId) {`,next,b=>{
   b=replaceOne(b,`async function ${name}(taskId) {`,`async function ${name}(taskId) {
  const scoped=taskScopeGuard(taskId), newest=latestRead('${name}');
  const current=()=>scoped() && newest();
  if(!current()) return;`);
   const req=b.match(/(    const res = await api\([^\n]+\);\n)/)[0];
   b=replaceOne(b,req,req+'    if(!current()) return;\n');
   b=replaceOne(b,'  } catch (e) {','  } catch (e) {\n    if(!current()) return;');
   b=b.replaceAll('onclick = async () => {\n','onclick = async () => {\n        if(!current()) return;\n');
   b=b.replace('onchange = (e) => toggleChecklist(c.id, e.target.checked);','onchange = (e) => {if(current()) toggleChecklist(c.id, e.target.checked);};');
   b=b.replace("onclick = () => deleteChecklist(c.id);","onclick = () => {if(current()) deleteChecklist(c.id);};");
   b=b.replace("onclick = () => openSheet('view', st.id);","onclick = () => {if(current()) openSheet('view', st.id);};");
   b=b.replace("onclick = () => downloadTaskAttachment(f.id, f.fileName || 'fayl');","onclick = () => {if(current()) downloadTaskAttachment(f.id, f.fileName || 'fayl');};");
   return b;
  });
 }
 s=editBlock(s,'window.deleteTask =','window.toggleWatchTask =',b=>{
   b=replaceOne(b,'  if (!currentTaskId) return;','  const taskId=currentTaskId, wsId=currentWsId, epoch=sessionEpoch, current=taskScopeGuard(taskId);\n  if (!taskId || !wsId) return;');
   b=replaceOne(b,'    if (!ok) return;','    if (!ok || !current()) return;');
   b=replaceOne(b,'endpoints.taskDetails(currentWsId, currentTaskId)','endpoints.taskDetails(wsId, taskId)');
   b=replaceOne(b,'      tasksData = tasksData.filter(t => t.id !== currentTaskId);','      if(epoch!==sessionEpoch || wsId!==currentWsId) return;\n      tasksData = tasksData.filter(t => t.id !== taskId);');
   return replaceOne(b,'      closeSheet();','      if(current()) closeSheet();');
 });
 s=editBlock(s,'function promptDeleteColumn(','async function moveTask(',b=>{
   b=replaceOne(b,'  const colTasks =','  const wsId=currentWsId, epoch=sessionEpoch;\n  if(!wsId) return;\n  const colTasks =');
   b=replaceOne(b,'    if (!ok) return;','    if (!ok || epoch!==sessionEpoch || wsId!==currentWsId) return;');
   b=replaceOne(b,'/api/workspaces/${currentWsId}/columns/','/api/workspaces/${wsId}/columns/');
   return replaceOne(b,'      .then(() => {','      .then(() => {\n        if(epoch!==sessionEpoch || wsId!==currentWsId) return;');
 });
 s=editBlock(s,'window.uploadTaskAttachment =','async function loadActivities(',b=>{
   b=replaceOne(b,'  const fd = new FormData();',`  const taskId=currentTaskId, current=taskScopeGuard(taskId);
  const uploadKey=sessionEpoch+':'+currentWsId+':'+taskId+':'+sheetRevision;
  const file=fileInp.files[0];
  if(pendingTaskUploads.has(uploadKey)) return;
  if(file.size>10*1024*1024) return tgAlert("Fayl 10 MB dan katta.");
  const fd = new FormData();`);
   b=replaceOne(b,"  fd.append('file', fileInp.files[0]);","  fd.append('file', file);\n  pendingTaskUploads.add(uploadKey);");
   b=replaceOne(b,'/api/tasks/${currentTaskId}/attachments','/api/tasks/${taskId}/attachments');
   b=replaceOne(b,"    fileInp.value = '';","    if(!current()) return;\n    if(fileInp.files[0]===file) fileInp.value = '';");
   b=replaceOne(b,'    loadAttachments(currentTaskId);','    loadAttachments(taskId);');
   return replaceOne(b,'  } catch (e) {}','  } catch (e) {} finally { pendingTaskUploads.delete(uploadKey); }');
 });
 for(const [name,next,anchor,after] of [
  ['window.addChecklist =','async function toggleChecklist(','  const taskId = currentTaskId;','    if (currentTaskId === taskId) {'],
  ['async function toggleChecklist(','async function deleteChecklist(','  try {','    loadChecklists(currentTaskId);'],
  ['async function deleteChecklist(','async function loadSubtasks(','  try {','    loadChecklists(currentTaskId);'],
  ['window.addSubtask =','async function loadWorklogs(','  inp.disabled = true;','    if (res?.data &&'],
  ['window.addWorklog =','async function loadComments(','  hrsInp.disabled = true;',"    hrsInp.value = '';"],
  ['window.addComment =','async function loadAttachments(','  input.disabled = true;',"    input.value = '';"],
  ['window.addTaskDependency =','window.exportWorkspacePdf =','  inp.disabled = true;',"    inp.value = '';"]
 ]){
   s=editBlock(s,name,next,b=>{
     if(name==='window.addChecklist ='){
       b=replaceOne(b,anchor,anchor+'\n  const scoped=taskScopeGuard(taskId);');
       return replaceOne(b,after,'    if (scoped()) {');
     }
     b=replaceOne(b,anchor,'  const taskId=currentTaskId, scoped=taskScopeGuard(taskId);\n'+anchor);
     b=replaceOne(b,after,(name.includes('Checklist(')?'    if(scoped()) loadChecklists(taskId);':'    if(!scoped()) return;\n'+after));
     for(const inp of ['inp','hrsInp','input']){
       if(b.includes('  '+inp+'.disabled = false;')){
         b=replaceOne(b,'  } catch (e) {}\n  '+inp+'.disabled = false;','  } catch (e) {} finally { '+inp+'.disabled = false; }');
       }
     }
     if(name==='async function toggleChecklist(')b=b.replace('    loadChecklists(currentTaskId);','    if(scoped()) loadChecklists(taskId);');
     return b;
   });
 }
 s=editBlock(s,'window.toggleArchiveTask =','window.moveTaskFromSelect =',b=>{
   b=replaceOne(b,'  const task = tasksData.find','  const taskId=currentTaskId, wsId=currentWsId, epoch=sessionEpoch, current=taskScopeGuard(taskId);\n  const task = tasksData.find');
   b=replaceOne(b,'/api/workspaces/${currentWsId}/tasks/${currentTaskId}/','/api/workspaces/${wsId}/tasks/${taskId}/');
   b=replaceOne(b,'    if (res?.data) {','    if(epoch!==sessionEpoch || wsId!==currentWsId) return;\n    if (res?.data) {');
   b=replaceOne(b,'t.id === currentTaskId ? res.data','t.id === taskId ? res.data');
   return replaceOne(b,'    closeSheet();','    if(current()) closeSheet();');
 });
 return s;
}
export function repairChatUI(source){
 let s=source;
 const r=(a,b)=>{s=replaceOne(s,a,b)};
 r('function chatScope() {',`const chatDrafts=new Map(), chatSending=new Set();
function chatDraftKey(){return sessionEpoch+':'+currentUserId+':'+chatScope();}
function saveChatDraft(){
  const input=document.getElementById('chat-msg-input');
  if(!input)return;
  const draft={raw:input.value,reply:chatReplyToId,text:document.getElementById('chat-reply-text')?.textContent||''};
  if(draft.raw||draft.reply)chatDrafts.set(chatDraftKey(),draft); else chatDrafts.delete(chatDraftKey());
}
function restoreChatDraft(){
  const draft=chatDrafts.get(chatDraftKey());
  const input=document.getElementById('chat-msg-input');
  if(input){input.value=draft?.raw||'';input.disabled=chatSending.has(chatDraftKey());}
  chatReplyToId=draft?.reply||null;
  const banner=document.getElementById('chat-reply-banner');
  if(banner)banner.style.display=chatReplyToId?'flex':'none';
  const text=document.getElementById('chat-reply-text');
  if(text)text.textContent=draft?.text||'';
}
function chatScope() {`);
 r("  document.getElementById('chat-messages-box')?.replaceChildren();","  const box=document.getElementById('chat-messages-box');\n  if(box){box.replaceChildren();delete box.dataset.nextOlderPage;}");
 r('  if (channel !== chatChannel) resetChat();','  const changed=channel!==chatChannel;\n  if(changed){saveChatDraft();resetChat();}');
 r("  loadChatTab();\n};\n\nwindow.openAddContactModal","  if(changed)restoreChatDraft();\n  loadChatTab();\n};\n\nwindow.openAddContactModal");
 s=editBlock(s,'window.loadChatTab =','function formatChatMessageContent',b=>{
  b=replaceOne(b,'async function () {','async function (loadMessages=true) {');
  b=replaceOne(b,"  if (!usersListEl || !msgBox) return;","  if (!usersListEl || !msgBox) return;\n  const sidebar=usersListEl.closest('.chat-sidebar');if(sidebar)sidebar.dataset.channel=chatChannel;");
  b=b.replaceAll('await loadChatMessages();','if(loadMessages) await loadChatMessages();');
  b=b.replaceAll('.catch(() => ({ data: [] }))','');
  b=replaceOne(b,'    const unreadMap = {};',`    const contactIds=new Set(contacts.map(u=>u.id)), users=new Map(contacts.map(u=>[u.id,u]));
    convs.forEach(c=>{if(c.user?.id&&!users.has(c.user.id))users.set(c.user.id,c.user)});
    const chatUsers=[...users.values()];
    const unreadMap = {};`);
  b=replaceOne(b,'if (!contacts.length)','if (!chatUsers.length)');
  b=replaceOne(b,'contacts.forEach(u => {','chatUsers.forEach(u => {');
  b=replaceOne(b,"      item.querySelector('.del-contact-btn').onclick = (e) => {","      if(!contactIds.has(u.id))item.querySelector('.del-contact-btn').remove();\n      else item.querySelector('.del-contact-btn').onclick = (e) => {");
  b=replaceOne(b,'        if (activeChatPartner?.id !== u.id) resetChat();','        const changed=activeChatPartner?.id!==u.id;\n        if(changed){saveChatDraft();resetChat();}');
  b=replaceOne(b,"        chatChannel = 'direct';","        chatChannel = 'direct';\n        if(changed)restoreChatDraft();");
  return replaceOne(b,'  } catch (e) {}','  } catch (e) {\n    if(!current()||chatChannel!==\'direct\')return;\n    usersListEl.innerHTML=\'<div class="hint" role="alert">Suhbatlar ro‘yxatini yuklashda xatolik.</div>\';\n    const retry=document.createElement(\'button\');retry.className=\'btn-chip-action\';retry.textContent=\'Qayta urinish\';retry.onclick=()=>loadChatTab();usersListEl.append(retry);\n    if(loadMessages&&activeChatPartner)await loadChatMessages();\n  }');
 });
 s=editBlock(s,'async function loadChatMessages(','window.cancelChatReply',b=>{
  b=replaceOne(b,'    const height = msgBox.scrollHeight;',`    const height=msgBox.scrollHeight, beforeTop=msgBox.scrollTop, atBottom=height-beforeTop-msgBox.clientHeight<=72;
    const previous=[...msgBox.querySelectorAll('[data-message-id]')], top=msgBox.getBoundingClientRect().top;
    const anchor=previous.find(n=>n.getBoundingClientRect().bottom>top), anchorId=anchor?.dataset.messageId, anchorOffset=anchor?anchor.getBoundingClientRect().top-top:0;
    const nextPage=page?page+1:Math.max(1,Number(msgBox.dataset.nextOlderPage)||1);
    msgBox.dataset.nextOlderPage=String(nextPage);`);
  b=replaceOne(b,'    if (!page) msgBox.replaceChildren();',`    if(!page){
      const ids=new Set(messages.map(m=>String(m.id)));
      const overlap=previous.findIndex(n=>ids.has(n.dataset.messageId));
      const retained=messages.length?previous.slice(0,overlap<0?previous.length:overlap):[];
      msgBox.replaceChildren(...retained);
    }`);
  b=replaceOne(b,'if (page + 1 < res.data?.totalPages)','if (nextPage < res.data?.totalPages)');
  b=replaceOne(b,'loadChatMessages(page + 1)','loadChatMessages(nextPage)');
  b=replaceOne(b,'    msgBox.prepend(older);\n    msgBox.scrollTop = page ? msgBox.scrollHeight - height : msgBox.scrollHeight;',`    if(page)msgBox.prepend(older);else msgBox.append(older);
    const more=msgBox.querySelector('[data-older]');if(more)msgBox.prepend(more);
    if(!page&&(atBottom||!previous.length))msgBox.scrollTop=msgBox.scrollHeight;
    else {
      const nextAnchor=anchorId&&msgBox.querySelector('[data-message-id="'+CSS.escape(anchorId)+'"]');
      msgBox.scrollTop=nextAnchor?msgBox.scrollTop+nextAnchor.getBoundingClientRect().top-msgBox.getBoundingClientRect().top-anchorOffset:beforeTop+(page?msgBox.scrollHeight-height:0);
    }`);
  b=replaceOne(b,"          await api(\x60/api/chat/messages/${m.id}\x60, { method: 'DELETE' });\n          loadChatMessages();","          await api(\x60/api/chat/messages/${m.id}\x60, { method: 'DELETE' });\n          if(scope===chatScope()){bubble.remove();loadChatMessages();}");
  return b;
 });
 s=editBlock(s,'window.sendChatMessage =','// ===== TAB 5:',b=>{
  b=replaceOne(b,'  const content = inp.value.trim();','  const raw=inp.value, content=raw.trim(), replyToId=chatReplyToId, epoch=sessionEpoch, draftKey=chatDraftKey();');
  b=replaceOne(b,'  inp.disabled = true;','  inp.disabled = true;chatSending.add(draftKey);');
  b=b.replaceAll('replyToId: chatReplyToId','replyToId');
  b=replaceOne(b,"    if (scope !== chatScope()) return;\n    inp.value = '';\n    cancelChatReply();",`    if(epoch!==sessionEpoch)return;
    const saved=chatDrafts.get(draftKey);if(saved?.raw===raw&&saved.reply===replyToId)chatDrafts.delete(draftKey);
    if(scope!==chatScope())return;
    if(inp.value===raw&&chatReplyToId===replyToId){inp.value='';cancelChatReply();}`);
  return replaceOne(b,"    inp.disabled = false;\n    if (scope === chatScope() && currentTab === 'chat') inp.focus();","    chatSending.delete(draftKey);\n    if(epoch===sessionEpoch&&scope===chatScope()){inp.disabled=false;if(currentTab==='chat')inp.focus();}");
 });
 r("  ++sessionEpoch;","  ++sessionEpoch;\n  chatDrafts.clear();chatSending.clear();");
 r("        ws.send(`SUBSCRIBE\\nid:sub-user-chat\\ndestination:/user/queue/private-chat\\n\\n\\0`);","        ws.send(`SUBSCRIBE\\nid:sub-user-chat\\ndestination:/user/queue/private-chat\\n\\n\\0`);\n        ws.send(`SUBSCRIBE\\nid:sub-user-chat-events\\ndestination:/user/queue/chat-events\\n\\n\\0`);");
 r("  if (rawFrame.includes('/topic/public-chat') || rawFrame.includes('/queue/private-chat')) {\n    if (currentTab === 'chat') loadChatMessages();\n    return;\n  }",`  const destination=rawFrame.split(/\\r?\\n\\r?\\n/,1)[0].match(/^destination:([^\\r\\n]+)$/m)?.[1]||'';
  const isPublic=['/topic/public-chat','/topic/public-chat-events'].includes(destination);
  const isPrivate=/^\\/(?:user\\/)?queue\\/(?:private-chat|chat-events)(?:-user[^/]*)?$/.test(destination);
  if(isPublic||isPrivate){
    if(currentTab!=='chat')return;
    const d=ev?.data||ev||{}, partner=activeChatPartner?.id;
    const node=d.messageId&&document.querySelector('[data-message-id="'+CSS.escape(d.messageId)+'"]');
    const direct=partner&&(d.senderId===currentUserId&&d.recipientId===partner||d.senderId===partner&&d.recipientId===currentUserId||node||d.readBy===partner&&d.conversationWith===currentUserId);
    const matches=isPublic?chatChannel==='public':chatChannel==='direct'&&direct;
    if(matches){if(ev?.type==='MESSAGE_DELETED'&&node)node.remove();loadChatMessages();}
    if(isPrivate&&chatChannel==='direct')loadChatTab(false);
    return;
  }`);
 r("      } catch (err) {\n        return;\n      }\n    }\n    if (token && !wsIntentionallyClosed) initWebSocket();","      } catch (err) {\n        if(token&&!wsIntentionallyClosed)scheduleWsReconnect(true);\n        return;\n      }\n    }\n    if (token && !wsIntentionallyClosed) initWebSocket();");
 return s;
}
export const chatLayoutRepair=`
.chat-main{min-height:0;overflow:hidden}
.chat-messages-box{flex:1 1 0;min-height:0;overflow-y:auto;overflow-anchor:none}
.chat-bubble{flex:none}
.chat-sidebar,.chat-room-header,.chat-composer,.chat-reply-banner{flex-shrink:0}
@media(max-width:760px) and (max-height:620px){.chat-sidebar[data-channel="public"] .chat-users-list{display:none}.chat-sidebar-header{padding:6px 10px}.chat-sidebar{max-height:110px}}
`;
export function repairAndroidReleaseUI(source){
 let s=source;
 s=editBlock(s,'async function loadWorkspacesList(','function selectWorkspace(',b=>{
   b=replaceOne(b,'    await loadBoard(targetWsId);','    await loadBoard(targetWsId);\n    if(current()&&currentTab===\'stats\')void loadStats();');
   return b;
 });
 s=repairProgressiveStats(s);
 s=repairIncrementalBoard(s);
 s=editBlock(s,'window.uploadTaskAttachment =','async function loadActivities(',b=>{
  b=replaceOne(b,'  pendingTaskUploads.add(uploadKey);',`  const button=document.querySelector('[data-action="upload-attachment"]');
  if(button?.disabled)return;
  const previousLabel=button?.textContent;
  if(button){button.disabled=true;button.textContent='Yuklanmoqda…';}
  pendingTaskUploads.add(uploadKey);`);
  return replaceOne(b,'  } catch (e) {} finally { pendingTaskUploads.delete(uploadKey); }',`  } catch(e){if(current()&&!e.isHandled)showErrorNotification(e.message||'Faylni yuborib bo‘lmadi.');}
  finally{pendingTaskUploads.delete(uploadKey);if(button){button.disabled=false;button.textContent=previousLabel;}}`);
 });
 s=editBlock(s,'async function loadAttachments(','async function downloadTaskAttachment(',b=>{
  return replaceOne(b,"      row.querySelector('.dl-btn').onclick = () => {if(current()) downloadTaskAttachment(f.id, f.fileName || 'fayl');};",`      const downloadButton=row.querySelector('.dl-btn');
      downloadButton.onclick=guardAction(downloadButton,async()=>{
        if(!current())return;
        downloadButton.textContent='Yuklanmoqda…';
        try{await downloadTaskAttachment(f.id,f.fileName||'fayl');}
        finally{downloadButton.textContent='Yuklab olish';}
      });`);
 });
 s=editBlock(s,'async function downloadTaskAttachment(','window.uploadTaskAttachment =',b=>{
  b=replaceOne(b,'  try {',`  const current=taskScopeGuard();
  try {`);
  b=replaceOne(b,"    const blob = await res.blob();",`    const blob = await res.blob();
    if(!current())return;
    if(blob.size>10*1024*1024)throw Error('Fayl 10 MB dan katta.');`);
  if(b.includes("    await Mobile.save(blob,fileName||'attachment');")){
   b=replaceOne(b,"    await Mobile.save(blob,fileName||'attachment');","    await Mobile.save(blob,fileName||'attachment');\n    if(current())showToast('Fayl saqlandi');");
  }
  return replaceOne(b,"    tgAlert(e.message || 'Faylni yuklab olishda xatolik');","    if(current()&&e.code!=='CANCELLED')tgAlert(e.message || 'Faylni yuklab olishda xatolik');");
 });
 return s;
}
