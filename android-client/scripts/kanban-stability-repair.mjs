// Pinned 1.0.7 application fixes, applied after task/chat/metadata transformations.
// Every expected anchor must exist. Generated from tested paired web/Android source edit.
const rules = [
  [
    "async function loadBoard(wsId) {",
    "\nlet boardWorkspaceGeneration=0,activeBoardRead=null,boardSnapshot=null;\nwindow.profileBoardKnown=()=>!!(boardSnapshot&&boardSnapshot.epoch===sessionEpoch&&boardSnapshot.ws===currentWsId&&boardSnapshot.generation===boardWorkspaceGeneration);\nfunction boardScope(){\n  const epoch=sessionEpoch,ws=currentWsId,generation=boardWorkspaceGeneration;\n  return ()=>epoch===sessionEpoch&&ws===currentWsId&&generation===boardWorkspaceGeneration;\n}\nfunction beginBoardRead(ws){\n  const read={ws,current:boardScope(),events:new Map()};\n  activeBoardRead=read;\n  return read;\n}\nfunction rememberBoardChange(type,data,ws=currentWsId){\n  const read=activeBoardRead;\n  if(!read||read.ws!==ws||!read.current())return;\n  const id=type==='TASK_DELETED'?(data?.taskId||data?.id||(typeof data==='string'?data:null)):data?.id;\n  if(!id)return;\n  const old=read.events.get(id);\n  read.events.set(id,{type,data:type==='TASK_DELETED'?data:{...(old?.type!=='TASK_DELETED'?old?.data:{}),...data}});\n}\nfunction readBoardSnapshot(columns,read){\n  const rows=new Map(columns.flatMap(c=>c.tasks||[]).map(t=>[t.id,t]));\n  for(const [id,event] of read.events){\n    if(event.type==='TASK_DELETED')rows.delete(id);\n    else rows.set(id,{...rows.get(id),...event.data});\n  }\n  return [...rows.values()];\n}\nfunction finishBoardRead(read){\n  if(activeBoardRead!==read)return;\n  activeBoardRead=null;\n  if(pendingBoardSync===currentWsId&&!draggingWorkspace)queueBoardSync(false);\n}\nfunction boardTaskUpsert(task){\n  if(!task?.id||(task.workspaceId&&task.workspaceId!==currentWsId))return;\n  const i=tasksData.findIndex(t=>t.id===task.id);\n  const merged={...(i<0?{}:tasksData[i]),...task};\n  if(i<0)tasksData.push(merged);else tasksData[i]=merged;\n  rememberBoardChange('TASK_UPDATED',merged);\n}\nfunction selectedSprintAllowed(id,previous=null){\n  return !id||id===previous||workspaceSprints.some(s=>s.id===id&&s.status!=='COMPLETED');\n}\nfunction boardHasFilter(){\n  return (currentFilter&&currentFilter!=='all')||!!searchQuery||!!selectedSprintFilter||!!selectedDirectionFilter||!!selectedLabelFilter;\n}\nfunction appendRank(columnId,taskId){\n  return tasksData.filter(t=>t.id!==taskId&&t.columnId===columnId&&!t.isArchived&&t.lexoRank).map(t=>t.lexoRank).sort().at(-1)||null;\n}\nfunction openBoardTask(task,mode='view'){\n  const epoch=sessionEpoch;\n  if(task?.workspaceId&&task.workspaceId!==currentWsId){\n    return Promise.resolve(selectWorkspace(task.workspaceId)).then(()=>{\n      if(epoch===sessionEpoch&&currentWsId===task.workspaceId)return openSheet(mode,task.id);\n    });\n  }\n  return openSheet(mode,task.id);\n}\nasync function loadBoard(wsId,options={}) {"
  ],
  [
    "  const version = ++boardLoadVersion;\n  const previous = currentWsId;",
    "  const previous=currentWsId;\n  const reuseMetadata=options.reuseMetadata&&previous===wsId&&boardMetadataState?.epoch===sessionEpoch&&boardMetadataState?.wsId===wsId&&boardMetadataState.status==='ready';\n  const version=++boardLoadVersion;\n  if(previous!==wsId)boardWorkspaceGeneration++;"
  ],
  [
    "  beginMobileBoardMetadata(wsId,version);",
    "  if(reuseMetadata)boardMetadataState={...boardMetadataState,version};else beginMobileBoardMetadata(wsId,version);"
  ],
  [
    "  try {\n    const colsRes = await api(endpoints.columns(wsId));",
    "  const read=beginBoardRead(wsId);\n  try {\n    const colsRes = await api(endpoints.columns(wsId));"
  ],
  [
    "    tasksData = columns.flatMap(c => c.tasks || []);",
    "    tasksData=readBoardSnapshot(columns,read);\n    boardSnapshot={epoch:sessionEpoch,ws:wsId,generation:boardWorkspaceGeneration};"
  ],
  [
    "    void loadMobileBoardMetadata(wsId,version);",
    "    if(!reuseMetadata)void loadMobileBoardMetadata(wsId,version);"
  ],
  [
    "    hideLoader();\n  }\n}\n\nfunction populateBoardToolbarSelects(forceForm=false)",
    "    hideLoader();\n  } finally {finishBoardRead(read);}\n}\n\nfunction populateBoardToolbarSelects(forceForm=false)"
  ],
  [
    "function clearBoardData() {",
    "function clearBoardData() {\n  boardSnapshot=null;"
  ],
  [
    "  tasksData = [];\n  workspaceMembers = [];",
    "  tasksData = [];\n  window.updateProfileKpis?.();\n  workspaceMembers = [];"
  ],
  [
    "  applyFilters();\n}\n\nfunction reconcileBoardChildren",
    "  applyFilters();\n  window.updateProfileKpis?.();\n}\n\nfunction reconcileBoardChildren"
  ],
  [
    "    body.querySelector('#modal-col-save').onclick = async () => {",
    "    const workspaceId=currentWsId,current=boardScope(),revision=sheetRevision;\n    const button=body.querySelector('#modal-col-save');\n    button.onclick=guardAction(button,async()=>{\n      if(!current()||revision!==sheetRevision)return;"
  ],
  [
    "const res = await api(endpoints.columns(currentWsId), {",
    "const res = await api(endpoints.columns(workspaceId), {"
  ],
  [
    "        colsData.push(res.data);\n        closeSheet();\n        renderBoard();\n        populateBoardToolbarSelects();\n        showToast(\"Ustun qo'shildi\");\n      } catch (e) {}\n    };",
    "        if(!current())return;\n        if(res?.data&&!colsData.some(c=>c.id===res.data.id))colsData.push(res.data);\n        if(revision===sheetRevision)closeSheet();\n        renderBoard();\n        populateBoardToolbarSelects();\n        showToast(\"Ustun qo'shildi\");\n      } catch (e) {}\n    });"
  ],
  [
    "    body.querySelector('#modal-col-edit-save').onclick = async () => {",
    "    const workspaceId=currentWsId,current=boardScope(),revision=sheetRevision;\n    const button=body.querySelector('#modal-col-edit-save');\n    button.onclick=guardAction(button,async()=>{\n      if(!current()||revision!==sheetRevision)return;"
  ],
  [
    "const res = await api(`/api/workspaces/${currentWsId}/columns/${col.id}`, {",
    "const res = await api(`/api/workspaces/${workspaceId}/columns/${col.id}`, {"
  ],
  [
    "        Object.assign(col, res.data);\n        closeSheet();\n        renderBoard();\n        showToast(\"Ustun yangilandi\");\n      } catch (e) {}\n    };",
    "        if(!current())return;\n        const target=colsData.find(c=>c.id===col.id);\n        if(target&&res?.data){const {tasks,...metadata}=res.data;Object.assign(target,metadata);}\n        if(revision===sheetRevision)closeSheet();\n        renderBoard();populateBoardToolbarSelects();\n        showToast(\"Ustun yangilandi\");\n      } catch (e) {}\n    });"
  ],
  [
    "      openSheet('view', t.id);\n    }",
    "      openBoardTask(t,'view');\n    }"
  ],
  [
    "      openSheet('quick', t.id);\n    }, 600);",
    "      openBoardTask(t,'quick');\n    }, 600);"
  ],
  [
    "    openSheet('quick', t.id);\n  };\n  card.onclick = () => openSheet('view', t.id);",
    "    openBoardTask(t,'quick');\n  };\n  card.onclick = () => openBoardTask(t,'view');"
  ],
  [
    "  card.ontouchend = card.ontouchcancel = () => {",
    "  card.ontouchend = card.ontouchcancel = card.ontouchmove = () => {"
  ],
  [
    "      task = res?.data || res;\n      if (task && task.id) {",
    "      task = res?.data || res;\n      if(task?.workspaceId&&task.workspaceId!==workspaceId)return null;\n      if (task && task.id) {"
  ],
  [
    "    onStart: () => {\n      draggingWorkspace = currentWsId;\n      haptic('impact', 'medium');\n    },\n    onEnd: async (ev) => {\n      const taskId = ev.item.dataset.id;\n      const newColId = ev.to.dataset.col;\n      if (taskId && newColId) {\n        const cards = Array.from(ev.to.querySelectorAll('.card'));\n        const idx = cards.indexOf(ev.item);\n        const prevTask = idx > 0 ? tasksData.find(t => t.id === cards[idx - 1].dataset.id) : null;\n        const nextTask = idx < cards.length - 1 ? tasksData.find(t => t.id === cards[idx + 1].dataset.id) : null;\n        const targetCol = colsData.find(c => c.id === newColId);\n        if (targetCol?.isDone) {\n          haptic('notification', 'success');\n        } else {\n          haptic('impact', 'medium');\n        }\n        if (draggingWorkspace === currentWsId) {\n          await moveTask(taskId, newColId, prevTask?.lexoRank || null, nextTask?.lexoRank || null);\n        }\n      }\n      draggingWorkspace = null;\n      if (pendingBoardSync === currentWsId && currentWsId) queueBoardSync();\n      else pendingBoardSync = null;\n    }\n",
    "    onStart:()=>{\n      draggingWorkspace=currentWsId;\n      haptic('impact','medium');\n    },\n    onEnd:async ev=>{\n      const taskId=ev.item.dataset.id,target=ev.to.dataset.col,source=ev.from?.dataset.col||target;\n      const task=tasksData.find(t=>t.id===taskId);\n      const restricted=boardHasFilter()||(sortPrefs[target]||'manual')!=='manual'||(sortPrefs[source]||'manual')!=='manual'||ev.to.querySelector('.board-more');\n      try {\n        if(!task||!target||draggingWorkspace!==currentWsId||task.isArchived){renderBoard();return;}\n        if(restricted){\n          if(source===target||task.columnId===target){renderBoard();return;}\n          await moveTask(taskId,target,appendRank(target,taskId),null);return;\n        }\n        const cards=Array.from(ev.to.querySelectorAll('.card[data-id]')).filter(c=>c.style.display!=='none');\n        const idx=cards.indexOf(ev.item);\n        if(idx<0){renderBoard();return;}\n        const prev=idx>0?tasksData.find(t=>t.id===cards[idx-1].dataset.id)?.lexoRank:null;\n        const next=idx<cards.length-1?tasksData.find(t=>t.id===cards[idx+1].dataset.id)?.lexoRank:null;\n        if(prev&&next&&prev>=next){renderBoard();showToast('Tartib o‘zgargan. Qayta urinib ko‘ring.');queueBoardSync(false);return;}\n        await moveTask(taskId,target,prev||null,next||null);\n      } finally {\n        draggingWorkspace=null;\n        if(pendingBoardSync===currentWsId&&currentWsId)queueBoardSync(false);\n        else pendingBoardSync=null;\n      }\n    }\n"
  ],
  [
    "  const workspaceId = currentWsId;\n  try {\n    const res = await api(endpoints.taskMove",
    "  const workspaceId=currentWsId,current=boardScope();\n  if(task.columnId!==targetColId&&!prevRank&&!nextRank)prevRank=appendRank(targetColId,taskId);\n  try {\n    const res = await api(endpoints.taskMove"
  ],
  [
    "    if (workspaceId !== currentWsId) return;\n    const currentTask = tasksData.find(t => t.id === taskId);\n    if (currentTask && res?.data) Object.assign(currentTask, res.data);",
    "    if(!current())return;\n    if(res?.data)boardTaskUpsert(res.data);"
  ],
  [
    "    if (workspaceId === currentWsId) renderBoard();\n  }\n}\n\nfunction celebrate()",
    "    if(current())renderBoard();\n  }\n}\n\nfunction celebrate()"
  ],
  [
    "  inputEl.disabled = true;\n  const workspaceId = currentWsId;\n  const sprintId = selectedSprintFilter || null;",
    "  const workspaceId=currentWsId,current=boardScope(),sprintId=selectedSprintFilter||null;\n  if(!selectedSprintAllowed(sprintId)){showToast('Yopilgan yoki topilmagan sprintga vazifa yaratib bo‘lmaydi.');return;}\n  inputEl.disabled=true;"
  ],
  [
    "    if (workspaceId !== currentWsId) return;\n    if (res?.data) {\n      if (!tasksData.some(task => task.id === res.data.id)) tasksData.push(res.data);\n    }",
    "    if(!current())return;\n    if(res?.data)boardTaskUpsert(res.data);\n    if(!sprintSaved){const picker=document.getElementById('board-sprint-select');if(picker)picker.value='';selectedSprintFilter='';applyFilters();}"
  ],
  [
    "function taskScopeGuard(taskId = currentTaskId) {",
    "let boardTaskEdit=null;\nfunction taskFormValues(){\n  const val=id=>document.getElementById(id)?.value||'';\n  const ids=selector=>[...document.querySelectorAll(selector)].map(el=>el.dataset.id).sort();\n  const hours=val('f-est-hours');\n  return {title:val('f-title').trim(),description:val('f-desc').trim(),priority:val('f-priority'),\n    dueDate:val('f-date')||null,estimatedHours:hours!==''?Number(hours):null,\n    recurrenceRule:val('f-recurrence')||'NONE',parentId:val('f-parent-task')||null,columnId:val('f-col'),\n    assigneeIds:ids('#f-assignee-picker .member-avatar.active'),directionIds:ids('#f-direction-picker .tag-choice.active'),\n    labelIds:ids('#f-label-picker .tag-choice.active'),sprintId:val('f-sprint')||null};\n}\nfunction canonicalTaskValues(task){\n  const ids=list=>(list||[]).map(o=>String(o.id)).sort();\n  return {title:(task.title||'').trim(),description:(task.description||'').trim(),priority:task.priority||'MEDIUM',\n    dueDate:task.dueDate||null,estimatedHours:task.estimatedHours??null,\n    recurrenceRule:task.recurrenceRule||'NONE',parentId:task.parentId||null,columnId:task.columnId||'',\n    assigneeIds:ids(task.assignees),directionIds:ids(task.directions),labelIds:ids(task.labels),sprintId:task.sprintId||null};\n}\nfunction equalTaskField(a,b){return JSON.stringify(a)===JSON.stringify(b);}\nfunction restoreBoardRelationChoices(pickerId,items,klass){\n  const picker=document.getElementById(pickerId);if(!picker)return;\n  for(const item of items||[]){\n    if([...picker.querySelectorAll('[data-id]')].some(el=>el.dataset.id===String(item.id)))continue;\n    const btn=document.createElement('button');btn.type='button';btn.className=klass+' active';\n    btn.dataset.id=String(item.id);\n    btn.title=(item.fullName||item.name||item.id)+' (mavjud tanlov)';\n    btn.textContent=item.fullName||item.name||item.id;\n    btn.setAttribute('aria-label',btn.title);btn.setAttribute('aria-pressed','true');\n    btn.onclick=()=>{btn.classList.toggle('active');btn.setAttribute('aria-pressed',String(btn.classList.contains('active')));};\n    picker.append(btn);\n  }\n}\nfunction rememberEditTask(task){\n  boardTaskEdit={id:task.id,current:taskScopeGuard(task.id),form:taskFormValues(),original:canonicalTaskValues(task)};\n}\nfunction taskScopeGuard(taskId = currentTaskId) {"
  ],
  [
    "function hideAllSheetViews() {",
    "function hideAllSheetViews() {\n  boardTaskEdit=null;"
  ],
  [
    "    const assignedIds = new Set((task.assignees || []).map(a => a.id));",
    "    restoreBoardRelationChoices('f-assignee-picker',task.assignees,'member-avatar');\n    restoreBoardRelationChoices('f-direction-picker',task.directions,'tag-choice');\n    restoreBoardRelationChoices('f-label-picker',task.labels,'tag-choice');\n    if(task.parentId){const p=document.getElementById('f-parent-task');if(p&&!Array.from(p.options).some(o=>o.value===String(task.parentId)))p.appendChild(new Option('Joriy ota vazifa',task.parentId));if(p)p.value=task.parentId;}\n    const assignedIds = new Set((task.assignees || []).map(a => a.id));"
  ],
  [
    "    document.querySelectorAll('#f-label-picker .tag-choice').forEach(el => {\n      el.classList.toggle('active', lblIds.has(el.dataset.id));\n    });",
    "    document.querySelectorAll('#f-label-picker .tag-choice').forEach(el => {\n      el.classList.toggle('active', lblIds.has(el.dataset.id));\n    });\n    rememberEditTask(task);"
  ],
  [
    "  const workspaceId = currentWsId;\n  const id = document.getElementById('f-id').value;\n  let colId = document.getElementById('f-col').value;\n  if (!colId && colsData.length > 0) colId = colsData[0].id;\n  const title = document.getElementById('f-title').value.trim();\n  const desc = document.getElementById('f-desc').value.trim();\n  const priority = document.getElementById('f-priority').value;\n  const dueDate = document.getElementById('f-date').value || null;\n  const sprintId = document.getElementById('f-sprint').value || null;\n\n  const assigneeIds = Array.from(document.querySelectorAll('#f-assignee-picker .member-avatar.active')).map(el => el.dataset.id);\n  const directionIds = Array.from(document.querySelectorAll('#f-direction-picker .tag-choice.active')).map(el => el.dataset.id);\n  const labelIds = Array.from(document.querySelectorAll('#f-label-picker .tag-choice.active')).map(el => el.dataset.id);\n\n  if (!title) {\n    return tgAlert(\"Vazifa sarlavhasini kiriting!\");\n  }\n\n  savingTask = true;\n  if (isTma && tg.MainButton) tg.MainButton.showProgress();\n  try {\n    const estRaw = document.getElementById('f-est-hours')?.value || '';\n    const estimatedHours = estRaw !== '' ? parseFloat(estRaw) : null;\n    const parentId = document.getElementById('f-parent-task')?.value || null;\n    const recurrenceRule = document.getElementById('f-recurrence')?.value || 'NONE';\n    const payload = {\n      title,\n      description: desc,\n      priority,\n      dueDate,\n      estimatedHours,\n      recurrenceRule,\n      parentId,\n      columnId: colId,\n      assigneeIds,\n      directionIds,\n      labelIds\n    };\n\n    const path = id ? endpoints.taskDetails(workspaceId, id) : endpoints.tasks(workspaceId);\n    const { data: saved } = await api(path, {\n      method: id ? 'PATCH' : 'POST', body: JSON.stringify(payload)\n    });\n    const sprintSaved = await syncTaskSprint(workspaceId, saved, sprintId);\n    if (workspaceId !== currentWsId) return;\n    const existing = tasksData.findIndex(t => t.id === saved.id);\n    if (existing < 0) tasksData.push(saved);\n    else tasksData[existing] = saved;\n    if (sprintSaved) {\n      haptic('notification', 'success');\n      showToast(\"Muvaffaqiyatli saqlandi\");\n    }\n    closeSheet();\n    renderBoard();\n    if (currentTab === 'sprints') loadSprintsTab();\n    if (currentTab === 'mytasks') loadMyTasks();\n  } catch (e) {\n  } finally {\n    savingTask = false;\n    if (isTma && tg.MainButton) tg.MainButton.hideProgress();\n  }\n",
    "  const workspaceId=currentWsId,current=boardScope();\n  const id=document.getElementById('f-id').value,sheetCurrent=taskScopeGuard(currentTaskId);\n  const values=taskFormValues();\n  if(!values.columnId&&colsData.length>0)values.columnId=colsData[0].id;\n  if(!values.title)return tgAlert('Vazifa sarlavhasini kiriting!');\n  const sprintId=values.sprintId;delete values.sprintId;\n  let payload=values,sprintChanged=true;\n  const edit=id?boardTaskEdit:null;\n  const live=id?tasksData.find(t=>t.id===id):null;\n  if(id){\n    if(!edit||edit.id!==id||!edit.current()||!live)return showErrorNotification('Vazifa oynasi eskirgan. Qayta oching.');\n    payload=Object.fromEntries(Object.entries(values).filter(([key,val])=>!equalTaskField(val,edit.form[key])));\n    sprintChanged=!equalTaskField(sprintId,edit.form.sprintId);\n    const latest=canonicalTaskValues(live);\n    const conflicts=Object.keys(payload).filter(key=>!equalTaskField(latest[key],edit.original[key])&&!equalTaskField(latest[key],payload[key]));\n    if(sprintChanged&&!equalTaskField(latest.sprintId,edit.original.sprintId)&&!equalTaskField(latest.sprintId,sprintId))conflicts.push('sprint');\n    if(conflicts.length)return showErrorNotification('Vazifa boshqa joyda yangilangan. O‘zgarishlarni tekshirish uchun qayta oching.');\n  }\n  if(sprintChanged&&!selectedSprintAllowed(sprintId,edit?.original.sprintId))return showErrorNotification('Sprint yopilgan yoki mavjud emas.');\n  savingTask=true;\n  if(isTma&&tg.MainButton)tg.MainButton.showProgress();\n  try{\n    let saved=live?{...live}:null;\n    if(!id||Object.keys(payload).length){\n      const path=id?endpoints.taskDetails(workspaceId,id):endpoints.tasks(workspaceId);\n      const result=await api(path,{method:id?'PATCH':'POST',body:JSON.stringify(payload)});\n      if(!result?.data?.id)throw Error('Vazifa saqlanganini tasdiqlab bo‘lmadi');\n      saved=result.data;\n    }\n    const sprintSaved=sprintChanged?await syncTaskSprint(workspaceId,saved,sprintId):true;\n    if(!current())return;\n    boardTaskUpsert(saved);\n    if(!sprintSaved){const filter=document.getElementById('board-sprint-select');if(filter)filter.value='';selectedSprintFilter='';}\n    if(sprintSaved){haptic('notification','success');showToast('Muvaffaqiyatli saqlandi');}\n    if(sheetCurrent())closeSheet();\n    renderBoard();\n    if(currentTab==='sprints')loadSprintsTab();\n    if(currentTab==='mytasks')loadMyTasks();\n  }catch(e){if(!e.isHandled&&current())showErrorNotification(e.message);}\n  finally{savingTask=false;if(isTma&&tg.MainButton)tg.MainButton.hideProgress();}\n"
  ],
  [
    "      tasksData = tasksData.filter(t => t.id !== taskId);\n      haptic",
    "      tasksData = tasksData.filter(t => t.id !== taskId);\n      rememberBoardChange('TASK_DELETED',{taskId});\n      haptic"
  ],
  [
    "    switchDetailSubtab('checklists');\n    loadChecklists(task.id);\n    loadSubtasks(task.id);\n    loadDependencies(task.id);\n    loadWorklogs(task.id);\n    loadComments(task.id);\n    loadAttachments(task.id);\n    loadActivities(task.id);",
    "    const count=document.getElementById('comments-count');if(count)count.textContent='—';\n    switchDetailSubtab('checklists');"
  ],
  [
    "    if (panel) panel.style.display = name === subtab ? 'block' : 'none';\n  });\n};",
    "    if (panel) panel.style.display = name === subtab ? 'block' : 'none';\n  });\n  if(!currentTaskId||document.getElementById('task-detail-view')?.style.display!=='block')return;\n  const id=currentTaskId;\n  if(subtab==='checklists')void loadChecklists(id);\n  if(subtab==='subtasks'){void loadSubtasks(id);void loadDependencies(id);}\n  if(subtab==='worklogs')void loadWorklogs(id);\n  if(subtab==='comments')void loadComments(id);\n  if(subtab==='attachments')void loadAttachments(id);\n  if(subtab==='activities')void loadActivities(id);\n};"
  ],
  [
    "function queueBoardSync() {\n  if (!token || !currentWsId) return;\n  pendingBoardSync = currentWsId;\n  clearTimeout(syncTimer);\n  syncTimer = setTimeout(() => {\n    if (draggingWorkspace || !pendingBoardSync) return;\n    const id = pendingBoardSync;\n    pendingBoardSync = null;\n    if (token && currentWsId === id) loadBoard(id);\n  }, 100);\n}\n\n",
    "let pendingBoardMetadata=false;\nfunction queueBoardSync(metadata=true){\n  if(!token||!currentWsId)return;\n  if(pendingBoardSync!==currentWsId)pendingBoardMetadata=false;\n  pendingBoardSync=currentWsId;pendingBoardMetadata=pendingBoardMetadata||metadata;\n  clearTimeout(syncTimer);\n  syncTimer=setTimeout(()=>{\n    if(draggingWorkspace||!pendingBoardSync)return;\n    const id=pendingBoardSync;\n    if(activeBoardRead?.ws===id&&activeBoardRead.current())return;\n    const refreshMetadata=pendingBoardMetadata;\n    pendingBoardSync=null;pendingBoardMetadata=false;\n    if(token&&currentWsId===id)void loadBoard(id,{reuseMetadata:!refreshMetadata});\n  },120);\n}\n\n"
  ],
  [
    "  if (draggingWorkspace || document.querySelector('.sortable-ghost')) return queueBoardSync();\n\n  const type = ev.type;\n  const data = ev.data;",
    "  const type=ev.type,data=ev.data;\n  if(['TASK_CREATED','TASK_UPDATED','TASK_MOVED','TASK_DELETED'].includes(type))rememberBoardChange(type,data,ev.workspaceId||currentWsId);\n  if(draggingWorkspace||document.querySelector('.sortable-ghost'))return queueBoardSync(!/^(TASK_|CHECKLIST_|COMMENT_|WORKLOG_|ATTACHMENT_|DEPENDENCY_)/.test(type));"
  ],
  [
    "      if (currentWsId) loadBoard(currentWsId);\n      break;\n  }\n}\n\n// ===== Interactive 3D Hero",
    "      if(currentWsId)queueBoardSync(!/^(CHECKLIST_|COMMENT_|WORKLOG_|ATTACHMENT_|DEPENDENCY_|COLUMN_)/.test(type));\n      break;\n  }\n}\n\n// ===== Interactive 3D Hero"
  ],
  [
    "    if (c.wipLimit && c.wipLimit > 0) {countEl.dataset.wip=c.wipLimit;\n      countEl.dataset.wip=c.wipLimit;\n      countEl.textContent = `${colTasks.length}/${c.wipLimit}`;\n      if (colTasks.length > c.wipLimit) {",
    "    const activeCount=colTasks.filter(task=>!task.isArchived).length;\n    countEl.dataset.activeCount=String(activeCount);\n    if(c.wipLimit&&c.wipLimit>0){\n      countEl.dataset.wip=c.wipLimit;\n      countEl.textContent=`${activeCount}/${c.wipLimit}`;\n      if(activeCount>c.wipLimit){"
  ],
  [
    "      if (countBadge) countBadge.textContent=countBadge.dataset.wip ? count+'/'+countBadge.dataset.wip : count;",
    "      if(countBadge){\n        const active=Number(countBadge.dataset.activeCount||0);\n        countBadge.textContent=countBadge.dataset.wip?active+'/'+countBadge.dataset.wip:count;\n        countBadge.setAttribute('aria-label',count+' ta ko‘rinmoqda, '+active+' ta faol');\n      }"
  ],
  [
    "    let match = true;\n\n    // Archive filter\n    if (currentFilter === 'archived') {\n      if (!task.isArchived) match = false;\n    } else {\n      if (task.isArchived) match = false;\n    }\n\n    if (match && searchQuery) {\n      const hay = `${task.title || ''} ${task.publicId || ''} ${task.description || ''}`.toLowerCase();\n      if (!hay.includes(searchQuery)) match = false;\n    }\n\n    if (match && selectedSprintFilter) {\n      if (task.sprintId !== selectedSprintFilter) match = false;\n    }\n\n    if (match && selectedDirectionFilter) {\n      if (!task.directions || !task.directions.some(d => d.id === selectedDirectionFilter)) match = false;\n    }\n\n    if (match && selectedLabelFilter) {\n      if (!task.labels || !task.labels.some(l => l.id === selectedLabelFilter)) match = false;\n    }\n\n    if (match) {\n      if (currentFilter === 'mine') {\n        if (!currentUserId || !task.assignees || !task.assignees.some(a => a.id === currentUserId)) match = false;\n      } else if (currentFilter === 'frontend') {\n        const feHay = `${task.title || ''} ${task.description || ''} ${(task.directions || []).map(d => d.name).join(' ')} ${(task.labels || []).map(l => l.name).join(' ')} ${(task.assignees || []).map(a => a.name || a.fullName || '').join(' ')}`.toLowerCase();\n        const isFe = ['frontend', 'ui', 'css', 'xusan'].some(k => feHay.includes(k));\n        if (!isFe) match = false;\n      } else if (currentFilter === 'backend') {\n        const beHay = `${task.title || ''} ${task.description || ''} ${(task.directions || []).map(d => d.name).join(' ')} ${(task.labels || []).map(l => l.name).join(' ')} ${(task.assignees || []).map(a => a.name || a.fullName || '').join(' ')}`.toLowerCase();\n        const isBe = ['backend', 'api', 'db', 'sql', 'server'].some(k => beHay.includes(k));\n        if (!isBe) match = false;\n      } else if (currentFilter === 'today') {\n        const now = new Date();\n        const todayStr = `${now.getFullYear()}-${String(now.getMonth() + 1).padStart(2, '0')}-${String(now.getDate()).padStart(2, '0')}`;\n        const taskDate = task.dueDate ? task.dueDate.slice(0, 10) : '';\n        if (taskDate !== todayStr) match = false;\n      } else if (currentFilter === 'overdue') {\n        if (!task.isOverdue) match = false;\n      } else if (currentFilter === 'high') {\n        if (task.priority !== 'HIGH' && task.priority !== 'URGENT') match = false;\n      }\n    }\n\n",
    "    const match=boardTaskMatches(task);\n"
  ],
  [
    "function renderBoard() {\n  updateHeroLiveStats();",
    "const BOARD_PAGE_SIZE=100;\nconst boardColumnPages=new Map();\nlet boardFilterPageScope='';\nfunction boardFilterInputs(){\n  searchQuery=(document.getElementById('search-input')?.value||'').toLowerCase().trim();\n  selectedSprintFilter=document.getElementById('board-sprint-select')?.value||'';\n  selectedDirectionFilter=document.getElementById('filter-direction')?.value||'';\n  selectedLabelFilter=document.getElementById('filter-label')?.value||'';\n  const key=JSON.stringify([sessionEpoch,currentWsId,currentFilter,searchQuery,selectedSprintFilter,selectedDirectionFilter,selectedLabelFilter]);\n  if(key!==boardFilterPageScope){boardFilterPageScope=key;boardColumnPages.clear();}\n}\nfunction boardTaskMatches(task){\n    let match = true;\n\n    // Archive filter\n    if (currentFilter === 'archived') {\n      if (!task.isArchived) match = false;\n    } else {\n      if (task.isArchived) match = false;\n    }\n\n    if (match && searchQuery) {\n      const hay = `${task.title || ''} ${task.publicId || ''} ${task.description || ''}`.toLowerCase();\n      if (!hay.includes(searchQuery)) match = false;\n    }\n\n    if (match && selectedSprintFilter) {\n      if (task.sprintId !== selectedSprintFilter) match = false;\n    }\n\n    if (match && selectedDirectionFilter) {\n      if (!task.directions || !task.directions.some(d => d.id === selectedDirectionFilter)) match = false;\n    }\n\n    if (match && selectedLabelFilter) {\n      if (!task.labels || !task.labels.some(l => l.id === selectedLabelFilter)) match = false;\n    }\n\n    if (match) {\n      if (currentFilter === 'mine') {\n        if (!currentUserId || !task.assignees || !task.assignees.some(a => a.id === currentUserId)) match = false;\n      } else if (currentFilter === 'frontend') {\n        const feHay = `${task.title || ''} ${task.description || ''} ${(task.directions || []).map(d => d.name).join(' ')} ${(task.labels || []).map(l => l.name).join(' ')} ${(task.assignees || []).map(a => a.name || a.fullName || '').join(' ')}`.toLowerCase();\n        const isFe = ['frontend', 'ui', 'css', 'xusan'].some(k => feHay.includes(k));\n        if (!isFe) match = false;\n      } else if (currentFilter === 'backend') {\n        const beHay = `${task.title || ''} ${task.description || ''} ${(task.directions || []).map(d => d.name).join(' ')} ${(task.labels || []).map(l => l.name).join(' ')} ${(task.assignees || []).map(a => a.name || a.fullName || '').join(' ')}`.toLowerCase();\n        const isBe = ['backend', 'api', 'db', 'sql', 'server'].some(k => beHay.includes(k));\n        if (!isBe) match = false;\n      } else if (currentFilter === 'today') {\n        const now = new Date();\n        const todayStr = `${now.getFullYear()}-${String(now.getMonth() + 1).padStart(2, '0')}-${String(now.getDate()).padStart(2, '0')}`;\n        const taskDate = task.dueDate ? task.dueDate.slice(0, 10) : '';\n        if (taskDate !== todayStr) match = false;\n      } else if (currentFilter === 'overdue') {\n        if (!task.isOverdue) match = false;\n      } else if (currentFilter === 'high') {\n        if (task.priority !== 'HIGH' && task.priority !== 'URGENT') match = false;\n      }\n    }\n\n  return match;\n}\nfunction renderBoard() {\n  boardFilterInputs();\n  updateHeroLiveStats();"
  ],
  [
    "    const listEl=colEl.querySelector('.list'),desiredCards=[];\n    for(const task of colTasks){",
    "    const listEl=colEl.querySelector('.list'),desiredCards=[];\n    const bounded=colTasks.length>BOARD_PAGE_SIZE;\n    const matching=bounded?colTasks.filter(boardTaskMatches):colTasks;\n    const lastPage=Math.max(0,Math.ceil(matching.length/BOARD_PAGE_SIZE)-1);\n    const page=bounded?Math.min(boardColumnPages.get(c.id)||0,lastPage):0;\n    listEl.dataset.paged=String(bounded);\n    if(bounded)boardColumnPages.set(c.id,page);\n    const pageTasks=bounded?matching.slice(page*BOARD_PAGE_SIZE,(page+1)*BOARD_PAGE_SIZE):colTasks;\n    for(const task of pageTasks){"
  ],
  [
    "      placeholder.className='empty-placeholder';placeholder.textContent='Hozircha vazifa yo‘q';desiredCards.push(placeholder);\n    }\n    reconcileBoardChildren(listEl,desiredCards);",
    "      placeholder.className='empty-placeholder';placeholder.textContent=bounded?'Filtrga mos vazifa yo‘q':'Hozircha vazifa yo‘q';desiredCards.push(placeholder);\n    }\n    if(bounded&&lastPage>0){\n      const nav=document.createElement('nav');nav.className='board-more detail-actions';nav.setAttribute('aria-label','Ustun vazifalari sahifalari');\n      const status=document.createElement('span');status.textContent=(page*BOARD_PAGE_SIZE+1)+'–'+Math.min((page+1)*BOARD_PAGE_SIZE,matching.length)+' / '+matching.length;\n      for(const step of [-1,1]){\n        const button=document.createElement('button');button.type='button';button.className='btn-chip-action';\n        button.textContent=step<0?'Oldingi':'Keyingi';button.disabled=page+step<0||page+step>lastPage;\n        button.onclick=()=>{boardColumnPages.set(c.id,page+step);renderBoard();listEl.scrollTop=0;};\n        if(step===1)nav.append(status);\n        nav.append(button);\n      }\n      desiredCards.push(nav);\n    }\n    countEl.dataset.matchedCount=String(bounded?matching.length:pageTasks.filter(boardTaskMatches).length);\n    reconcileBoardChildren(listEl,desiredCards);"
  ],
  [
    "  applyFilters();\n  window.updateProfileKpis?.();\n}\n\nfunction reconcileBoardChildren",
    "  applyFilters(true);\n  window.updateProfileKpis?.();\n}\n\nfunction reconcileBoardChildren"
  ],
  [
    "window.applyFilters = function () {\n  searchQuery = (document.getElementById('search-input')?.value || '').toLowerCase().trim();\n  selectedSprintFilter = document.getElementById('board-sprint-select')?.value || '';\n  selectedDirectionFilter = document.getElementById('filter-direction')?.value || '';\n  selectedLabelFilter = document.getElementById('filter-label')?.value || '';\n\n",
    "window.applyFilters = function (fromRender=false) {\n  boardFilterInputs();\n  if(!fromRender){\n    const counts=new Map();\n    let bounded=false;\n    for(const task of tasksData){\n      const n=(counts.get(task.columnId)||0)+1;counts.set(task.columnId,n);\n      if(n>BOARD_PAGE_SIZE){bounded=true;break;}\n    }\n    if(bounded){renderBoard();return;}\n  }\n\n"
  ],
  [
    "        countBadge.textContent=countBadge.dataset.wip?active+'/'+countBadge.dataset.wip:count;",
    "        countBadge.textContent=countBadge.dataset.wip?active+'/'+countBadge.dataset.wip:(list.dataset.paged==='true'?countBadge.dataset.matchedCount:count);"
  ],
  [
    "      const restricted=boardHasFilter()||(sortPrefs[target]||'manual')!=='manual'||(sortPrefs[source]||'manual')!=='manual'||ev.to.querySelector('.board-more');",
    "      const restricted=boardHasFilter()||(sortPrefs[target]||'manual')!=='manual'||(sortPrefs[source]||'manual')!=='manual'||ev.to.dataset.paged==='true'||ev.from?.dataset.paged==='true';"
  ],
  [
    "  sortPrefs[colId] = next;\n  storageSet",
    "  sortPrefs[colId] = next;\n  boardColumnPages.delete(colId);\n  storageSet"
  ],
  [
    "  if (fParent) {\n    fParent.innerHTML",
    "  if (fParent && forceForm) {\n    fParent.innerHTML"
  ],
  [
    "  if(!mobileTaskFormCurrent?.()){showErrorNotification('Vazifa oynasi eskirgan. Qayta oching.');return;}",
    "  if(!mobileTaskFormCurrent?.()){showErrorNotification('Vazifa oynasi eskirgan. Qayta oching.');return;}\n  if(!canOpenMobileTaskForm())return;"
  ],
  [
    "      const d = document.createElement('div');\n      d.className = 'member-avatar';",
    "      const d = document.createElement('button');\n      d.type='button';d.className='member-avatar';"
  ],
  [
    "      d.onclick = () => d.classList.toggle('active');\n      picker.appendChild(d);",
    "      d.setAttribute('aria-label',d.title);d.setAttribute('aria-pressed','false');\n      d.onclick=()=>{d.classList.toggle('active');d.setAttribute('aria-pressed',String(d.classList.contains('active')));};\n      picker.appendChild(d);"
  ],
  [
    "      const pill = document.createElement('span');\n      pill.className = 'tag-choice';\n      pill.dataset.id = dir.id;",
    "      const pill=document.createElement('button');pill.type='button';\n      pill.className='tag-choice';\n      pill.dataset.id=dir.id;"
  ],
  [
    "      pill.onclick = () => pill.classList.toggle('active');",
    "      pill.setAttribute('aria-pressed','false');pill.onclick=()=>{pill.classList.toggle('active');pill.setAttribute('aria-pressed',String(pill.classList.contains('active')));};"
  ],
  [
    "      const pill = document.createElement('span');\n      pill.className = 'tag-choice';\n      pill.dataset.id = lbl.id;",
    "      const pill=document.createElement('button');pill.type='button';\n      pill.className='tag-choice';\n      pill.dataset.id=lbl.id;"
  ],
  [
    "      pill.onclick = () => pill.classList.toggle('active');",
    "      pill.setAttribute('aria-pressed','false');pill.onclick=()=>{pill.classList.toggle('active');pill.setAttribute('aria-pressed',String(pill.classList.contains('active')));};"
  ],
  [
    "    document.querySelectorAll('#f-assignee-picker .member-avatar').forEach(a => a.classList.remove('active'));",
    "    document.querySelectorAll('#f-assignee-picker .member-avatar').forEach(a=>{a.classList.remove('active');a.setAttribute('aria-pressed','false');});"
  ],
  [
    "    document.querySelectorAll('#f-direction-picker .tag-choice').forEach(a => a.classList.remove('active'));",
    "    document.querySelectorAll('#f-direction-picker .tag-choice').forEach(a=>{a.classList.remove('active');a.setAttribute('aria-pressed','false');});"
  ],
  [
    "    document.querySelectorAll('#f-label-picker .tag-choice').forEach(a => a.classList.remove('active'));",
    "    document.querySelectorAll('#f-label-picker .tag-choice').forEach(a=>{a.classList.remove('active');a.setAttribute('aria-pressed','false');});"
  ],
  [
    "      a.classList.toggle('active', assignedIds.has(a.dataset.id));",
    "      a.classList.toggle('active',assignedIds.has(a.dataset.id));a.setAttribute('aria-pressed',String(a.classList.contains('active')));"
  ],
  [
    "      el.classList.toggle('active', dirIds.has(el.dataset.id));",
    "      el.classList.toggle('active',dirIds.has(el.dataset.id));el.setAttribute('aria-pressed',String(el.classList.contains('active')));"
  ],
  [
    "      el.classList.toggle('active', lblIds.has(el.dataset.id));",
    "      el.classList.toggle('active',lblIds.has(el.dataset.id));el.setAttribute('aria-pressed',String(el.classList.contains('active')));"
  ],
  [
    "    colEl.querySelector('.col-title-text').textContent = c.title;",
    "    colEl.querySelector('.col-title-text').textContent = c.title;\n    colEl.querySelector('.col-header-left').setAttribute('aria-label','Ustun: '+c.title+' — sozlash');"
  ]
];
export function repairKanbanStability(source){
  for(const [before,after] of rules){
    if(!source.includes(before))throw Error('Kanban repair anchor missing: '+before.slice(0,100));
    source=source.replace(before,()=>after);
  }
  return source;
}
