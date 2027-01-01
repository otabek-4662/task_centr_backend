import {readFileSync} from 'node:fs';

// Keep the pinned web / Telegram source intact. Every anchor is checked at build time.
export function adaptDataSafety(source, replace) {
  const swap = (anchor, value) => {source = replace(source, anchor, value)};
  const after = (anchor, value) => swap(anchor,anchor+'\n    '+value);
  const before = (anchor, value) => swap(anchor,value+'\n    '+anchor);
  before('const meRes = await api(\'/api/me\', {silent:true,timeoutMs:interactiveReadTimeout});','const draftEpoch = sessionEpoch;');
  before('currentUser = meRes?.data || meRes;', 'if (draftEpoch !== sessionEpoch) return;');
  after('currentUserId = currentUser?.id;', 'await loadDrafts(currentUserId,draftEpoch); if(draftEpoch !== sessionEpoch)return;');
  before('const epoch = ++sessionEpoch;', 'forgetDrafts();');
  after('window.closeSheet = function (fromPopState = false) {', 'window.cancelAttachmentDelete?.();');
  before('clearAndroidSessionRecovery();\n  ++sessionEpoch;', 'forgetDrafts();');
  swap('"Haqiqatan ham hisobingizdan chiqmoqchimisiz?"',
    '(draftCount() ? draftCount()+" ta qoralama o‘chadi. " : "")+"Haqiqatan ham hisobingizdan chiqmoqchimisiz?"');

  before("detailView.style.display = 'block';", 'bindDetail(taskId);');
  after('const res = await api(`/api/tasks/${taskId}/checklists`);\n    if(!current()) return;', "restoreDetail('checklist-input',taskId);");
  after("const res = await api(endpoints.comments(taskId) + '?size=50');\n    if(!current()) return;", "restoreDetail('comment-input',taskId);");
  swap('if (!text || !currentTaskId) return;\n  const taskId=currentTaskId, scoped=taskScopeGuard(taskId);',
    'if (input.disabled || !text || !currentTaskId) return;\n  const taskId=currentTaskId, scoped=taskScopeGuard(taskId);');
  for (const path of ['`/api/tasks/${currentTaskId}/checklists`','endpoints.comments(currentTaskId)']) {
    const call = 'try {\n    await api('+path;
    swap('input.disabled = true;\n  '+call,'const done = beginDetail(input,taskId);\n  '+call);
  }
  swap("if (scoped()) {\n      input.value = '';\n      loadChecklists(taskId);\n    }\n  } catch (e) {}\n  input.disabled = false;",
    'done(true);\n    if (scoped()) loadChecklists(taskId);\n  } catch (e) { done(false); }');
  swap("if(!scoped()) return;\n    input.value = '';\n    loadComments(currentTaskId);\n  } catch (e) {} finally { input.disabled = false; }",
    'done(true);\n    if(scoped()) loadComments(taskId);\n  } catch (e) { done(false); }');

  before('if (isTma && tg.MainButton) {\n      tg.MainButton.text = "SAQLASH";',"restoreForm('');");
  after('rememberEditTask(task);','restoreForm(task.id);');
  before('savingTask=true;', 'const pending = pendingForm();');
  swap('if(!current())return;\n    boardTaskUpsert(saved);',
    `if (!current()) { finishForm(pending,saved,sprintSaved,sheetCurrent); return; }
    const latest = tasksData.find(task=>task.id===saved.id);
    if (latest !== (live || undefined) && !equalTaskField(latest,saved)) {
      // A newer board event arrived while HTTP was pending. Reconcile with the server.
      queueBoardSync(false);
    } else boardTaskUpsert(saved);`);
  swap("if(sprintSaved){haptic('notification','success');showToast('Muvaffaqiyatli saqlandi');}\n    if(sheetCurrent())closeSheet();",
    'finishForm(pending,saved,sprintSaved,sheetCurrent);');

  after("const qInp = colEl.querySelector('.composer-input');",
    "if(qInp)qInp.value=draftBook?.entries.get(draftKey('quick',c.id))||'';");
  before('inputEl.disabled=true;\n  try {\n    const res = await api(endpoints.tasks(workspaceId)',"const quickKey=draftKey('quick',colId), quickRaw=inputEl.value, quickBook=draftBook;");
  after('const sprintSaved = await syncTaskSprint(workspaceId, res.data, sprintId);',
    'if (res?.data?.id) completeText(quickKey,quickRaw,quickBook);');
  after('if(!page){chatAccessDenied=false;syncChatComposer();scheduleChatRead();}',
    'if(!page){readableChat=chatTextKey();restoreChatText();}');
  before('if(prior!==JSON.stringify(chatRoomAccess))refreshChatBubbles();','restoreChatText();');
  after('function revokeChatRoom(){','readableChat=null;chatDrafts.delete(chatDraftKey());');
  after('if(changed){setChatQuickStatus(false);saveChatDraft();','readableChat=null;');
  before("const inp=document.getElementById('chat-msg-input'),raw=inp.value,content=raw.trim()", 'const textKey=chatTextKey(), textBook=draftBook;');
  before('const saved=chatDrafts.get(draftKey);','completeText(textKey,raw,textBook);');

  swap('<button type="button" class="icon-btn sm del-btn" style="color:var(--danger);border:none;">×</button>',
    '<button type="button" class="icon-btn del-btn">🗑</button>');
  swap(/row\.querySelector\('\.del-btn'\)\.onclick = async \(\) => \{\s*if\(!current\(\)\) return;\s*await api\(`\/api\/attachments\/[\s\S]*?\n      \};/,
    `const del = row.querySelector('.del-btn'), name = f.fileName || 'fayl';
      del.setAttribute('aria-label',name+' faylini o‘chirish');
      del.onclick = async () => {
        if (!current() || del.disabled || window.cancelAttachmentDelete) return;
        del.disabled = true;
        try {
          if (!await confirmAttachmentDelete(name) || !current()) return;
          await api('/api/attachments/'+encodeURIComponent(f.id), {method:'DELETE'});
          if (current()) { showToast('Fayl o‘chirildi'); await loadAttachments(taskId); }
        } catch (e) {
          if(current() && !e.isHandled) showErrorNotification('Fayl o‘chirilmadi.');
        } finally { del.disabled = false; }
      };`);
  after("if(qInp)qInp.value=draftBook?.entries.get(draftKey('quick',c.id))||'';",
    "if(qInp)bindWriteSlot(qInp,draftKey('quick',c.id));");
  swap(/const res = await api\(endpoints.tasks\(workspaceId\), \{\s*method: 'POST',[\s\S]*?\n    \}\);/,
    "const res = await createOnce(inputEl,quickKey,endpoints.tasks(workspaceId),{title,columnId:colId,priority:'MEDIUM'});");
  swap("const result=await api(path,{method:id?'PATCH':'POST',body:JSON.stringify(payload)});",
    "const result=id ? await api(path,{method:'PATCH',body:JSON.stringify(payload)}) : await createOnce(document.querySelector('[data-action=save-task]'),pending.key,path,payload);");
  before('const subtasks = res?.data || [];',"restoreDetail('subtask-input',taskId);");
  swap("if (!title || !currentTaskId || !currentWsId) return;\n  const parentTask", "if (inp.disabled || !title || !currentTaskId || !currentWsId) return;\n  const parentTask");
  swap(/inp.disabled = true;\s*try \{\s*const res = await api\(endpoints.tasks\(currentWsId\),[\s\S]*?if\(!scoped\(\)\) return;/,
    `const done=beginDetail(inp,taskId);
  try {
    const res=await createOnce(inp,draftKey(inp.id,taskId),endpoints.tasks(currentWsId),{title,columnId:colId,parentId:taskId,priority:'MEDIUM'});
    done(true);
    if(!scoped()) return;`);
  swap("loadSubtasks(currentTaskId);\n    renderBoard();\n  } catch (e) {} finally { inp.disabled = false; }",
    "loadSubtasks(currentTaskId);\n    renderBoard();\n  } catch (e) { done(false); }");
  swap(/await api\(endpoints.comments\(currentTaskId\), \{\s*method: 'POST',[\s\S]*?\n    \}\);/,
    "await createOnce(input,draftKey(input.id,taskId),endpoints.comments(taskId),{content:text});");
  const setup = ['data-safety','write-operations'].map(name=>
    readFileSync(new URL('../src/'+name+'.js',import.meta.url),'utf8')).join('\n');
  return replace(source,'init().catch(window.cupLoader.fail);',setup+'\ninit().catch(window.cupLoader.fail);');
}
