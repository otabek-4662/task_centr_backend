// Android-only source transform. Preserve checksum-pinned shared upstream and
// existing REST contracts. Split the old monolithic analytics renderer into
// independent render slots; keep only same-workspace Kanban nodes.
function replaceOne(source, anchor, replacement) {
  const result=source.replace(anchor,()=>replacement);
  if(result===source)throw Error('Stats/Kanban anchor missing: '+anchor);
  return result;
}
function between(source, start, end) {
  const a=source.indexOf(start),b=source.indexOf(end,a+start.length);
  if(a<0||b<0)throw Error('Stats/Kanban block missing: '+start);
  return source.slice(a,b);
}
export function repairProgressiveStats(source) {
  const original=between(source,'window.loadStats =','// ===== Live Pomodoro');
  const overview=between(original,'    container.innerHTML = `','    // 2. Priority')
    .replaceAll('container.','overviewSlot.')
    .replace('class="analytics-two-col" id="analytics-top-charts"','class="analytics-two-col" style="grid-template-columns:minmax(0,1fr)" id="analytics-top-charts"');
  const priority=between(original,'    // 2. Priority','    // 4. Sprint Velocity')
    .replace('    topCharts.appendChild(prioCard);','    detailSlot.appendChild(prioCard);')
    .replace('    container.appendChild(chartSection);','    detailSlot.appendChild(chartSection);');
  const velocity=between(original,'    // 4. Sprint Velocity','    // 5. Workload List')
    .replace('    container.appendChild(velSec);','    velocitySlot.appendChild(velSec);');
  const workload=between(original,'    // 5. Workload List','    // 6. Recent Workspace Activity')
    .replace('    container.appendChild(workloadSection);','    reportSlot.appendChild(workloadSection);')
    .replace('${getInitials(w.userFullName || w.userName)}','${escapeHtmlText(getInitials(w.userFullName || w.userName))}');
  const activities=between(original,'    // 6. Recent Workspace Activity','  } catch (e)')
    .replace('    container.appendChild(actSec);','    activitySlot.appendChild(actSec);')
    .replace('${getInitials(a.userFullName || a.userName || \'T\')}','${escapeHtmlText(getInitials(a.userFullName || a.userName || \'T\'))}');
  const replacement=`function statsWorkspaceId(){
  const selected=document.getElementById('stats-ws')?.value;
  return [selected,currentWsId].find(id=>id&&allWorkspaces.some(w=>w.id===id))||null;
}
function statsStatus(container,message,retry){
  container.replaceChildren();
  const label=document.createElement('div');label.className='hint';label.textContent=message;label.role='status';
  container.append(label);
  if(retry){const btn=document.createElement('button');btn.type='button';btn.className='btn-action btn-soft';btn.textContent='Qayta urinish';btn.onclick=guardAction(btn,retry);container.append(btn);}
}
window.loadStats = async function () {
  const latest=latestRead('stats'), wsId=statsWorkspaceId();
  const current=()=>latest()&&wsId===statsWorkspaceId()&&currentTab==='stats';
  const container=document.getElementById('stats-container');
  if(!container)return;
  if(!wsId){
    statsStatus(container,'Ish maydoni hali tanlanmagan yoki yuklanmagan.',async()=>{await openMobileWorkspaces();if(currentTab==='stats')await loadStats();});
    return;
  }
  container.replaceChildren();
  const makeSlot=()=>{const slot=document.createElement('div');slot.setAttribute('aria-live','polite');container.append(slot);return slot;};
  const overviewSlot=makeSlot(), reportSlot=makeSlot(), detailSlot=makeSlot(), velocitySlot=makeSlot(), activitySlot=makeSlot();
  const state={report:{pending:true},columns:{pending:true},velocity:{pending:true},activity:{pending:true}};
  const validNumber=n=>typeof n==='number'&&Number.isFinite(n)&&n>=0;
  const validReport=r=>!!r&&[r.totalTasks,r.doneTasks,r.todoTasks,r.inProgressTasks,r.completionPercentage].every(validNumber)&&Array.isArray(r.workload);
  function renderOverview(){
    if(!current())return;
    const rep=state.report.data, hasCols=Array.isArray(state.columns.data);
    if(!rep&&!hasCols){
      statsStatus(overviewSlot,state.report.pending||state.columns.pending?'Asosiy statistika yuklanmoqda…':'Qisman ma’lumot: asosiy statistika yuklanmadi.',state.report.pending||state.columns.pending?null:async()=>{await Promise.allSettled([loadReport(),loadColumns()])});
      return;
    }
    const cols=state.columns.data||[],allTasks=cols.flatMap(c=>(c.tasks||[]).filter(t=>!t.isArchived));
    const doneColIds=new Set(cols.filter(c=>c.isDone===true).map(c=>c.id));
    const firstColId=cols.find(c=>!c.isDone)?.id;
    const total=rep?rep.totalTasks:allTasks.length;
    const completed=rep?rep.doneTasks:allTasks.filter(t=>doneColIds.has(t.columnId)).length;
    const notStarted=rep?rep.todoTasks:allTasks.filter(t=>firstColId&&t.columnId===firstColId&&!doneColIds.has(t.columnId)).length;
    const inProgress=rep?rep.inProgressTasks:Math.max(0,total-completed-notStarted);
    const overdue=hasCols?allTasks.filter(t=>t.isOverdue&&!doneColIds.has(t.columnId)).length:'—';
    const pct=rep?Math.round(rep.completionPercentage):(total?Math.round(completed/total*100):0);
    const totalHours=hasCols?Math.round(allTasks.reduce((sum,t)=>sum+(t.loggedHours||0),0)*10)/10:'—';
${overview.replace('${totalHours} soat','${totalHours===\'—\'?totalHours:totalHours+\' soat\'}')}
    const stamp=document.createElement('div');stamp.className='hint';
    stamp.textContent='Ma’lumot olindi: '+new Date(rep?state.report.timestamp:state.columns.timestamp).toLocaleTimeString([], {hour:'2-digit',minute:'2-digit'});
    overviewSlot.prepend(stamp);
  }
  function renderReport(){
    if(!current())return;
    const rep=state.report.data;
    if(!rep){
      statsStatus(reportSlot,state.report.pending?'Jamoa hisoboti yuklanmoqda…':'Qisman ma’lumot: Jamoa hisoboti hozircha mavjud emas.',state.report.pending?null:loadReport);
      return;
    }
    reportSlot.replaceChildren();
${workload}
  }
  function renderColumns(){
    if(!current())return;
    if(!Array.isArray(state.columns.data)){
      statsStatus(detailSlot,state.columns.pending?'Ustunlar va ish vaqti yuklanmoqda…':'Qisman ma’lumot: ustunlar va ish vaqti yuklanmadi.',state.columns.pending?null:loadColumns);
      return;
    }
    detailSlot.replaceChildren();
    const cols=state.columns.data,allTasks=cols.flatMap(c=>(c.tasks||[]).filter(t=>!t.isArchived)),total=allTasks.length;
${priority}
  }
  function renderVelocity(){
    if(!current())return;
    const velocityRes=state.velocity.data;
    if(!velocityRes){statsStatus(velocitySlot,state.velocity.pending?'Sprint tezligi yuklanmoqda…':'Qisman ma’lumot: sprint tezligi yuklanmadi.',state.velocity.pending?null:loadVelocity);return;}
    velocitySlot.replaceChildren();
    if(!velocityRes.data.sprints.length){statsStatus(velocitySlot,'Sprint hisoboti hali bo‘sh.');return;}
${velocity}
  }
  function renderActivities(){
    if(!current())return;
    const activitiesRes=state.activity.data;
    if(!activitiesRes){statsStatus(activitySlot,state.activity.pending?'Harakatlar tarixi yuklanmoqda…':'Qisman ma’lumot: harakatlar tarixi yuklanmadi.',state.activity.pending?null:loadActivity);return;}
    activitySlot.replaceChildren();
    if(!(activitiesRes.data.content||activitiesRes.data).length){statsStatus(activitySlot,'Hozircha harakatlar tarixi bo‘sh.');return;}
${activities}
  }
  async function request(key,path,validate,render){
    if(!current())return;
    const pending={pending:true};state[key]=pending;render();
    let data;
    try{data=validate(await api(path,{silent:true}));}catch{}
    if(!current()||state[key]!==pending)return;
    state[key]={pending:false,data,timestamp:Date.now()};render();
  }
  const loadReport=()=>request('report','/api/workspaces/'+wsId+'/reports/summary',r=>validReport(r?.data)?r.data:null,()=>{renderOverview();renderReport();});
  const loadColumns=()=>request('columns',endpoints.columns(wsId),r=>Array.isArray(r?.data)?r.data:null,()=>{renderOverview();renderColumns();});
  const loadVelocity=()=>request('velocity','/api/workspaces/'+wsId+'/sprints/velocity',r=>Array.isArray(r?.data?.sprints)?r:null,renderVelocity);
  const loadActivity=()=>request('activity','/api/workspaces/'+wsId+'/activities?size=8',r=>Array.isArray(r?.data?.content||r?.data)?r:null,renderActivities);
  await Promise.allSettled([loadReport(),loadColumns(),loadVelocity(),loadActivity()]);
};\n\n`;
  // Template literals for the generated path strings must be inserted without
  // interpolating runtime workspace IDs during the build.
  return replaceOne(source,original,replacement);
}

export function repairIncrementalBoard(source) {
  let original=between(source,'function renderBoard()','let changingColumnOrder');
  const setup=between(original,'    const colColor =','    const countEl =');
  const oldCount=between(original,'    const countEl =','    const colAddBtn =');
  const binding=between(original,'    const colAddBtn =','    const listEl =');
  const composer=between(original,'    const qInp =','    container.appendChild(colEl);');
  const addButton=between(original,'  const addColCard =','  container.appendChild(addColCard);')
    .replace('  const addColCard = document.createElement(\'button\');','  addColCard = document.createElement(\'button\');');
  // c, sort and colTasks are local to the original column-render iteration.
  let patched=replaceOne(original,
    "  container.querySelectorAll('.list').forEach(list => window.Sortable?.get(list)?.destroy());\n  container.replaceChildren();",
    `  const cache=renderBoard.cache||(renderBoard.cache={scope:null,columns:new WeakMap(),cards:new WeakMap()});
  const scope=JSON.stringify([sessionEpoch,currentWsId]);
  if(cache.scope!==scope){
    container.querySelectorAll('.list').forEach(list=>window.Sortable?.get(list)?.destroy());
    container.replaceChildren();
    cache.scope=scope;
  }
  const oldCols=new Map(),oldCards=new Map(),desiredCols=[];
  for(const el of container.children){
    const list=el.querySelector('.list[data-col]');if(list)oldCols.set(list.dataset.col,el);
    for(const card of list?.querySelectorAll('.card[data-id]')||[])oldCards.set(card.dataset.id,card);
  }
  const taskIndex=new Map(tasksData.map(t=>[String(t.id),t]));`);
  const start=patched.indexOf('    const colColor ='), end=patched.indexOf('  });\n\n  const addColCard',start);
  if(start<0||end<0)throw Error('Column render block missing');
  const count=oldCount.replace("    if (c.wipLimit", "    countEl.style.background='';countEl.style.color='';countEl.title='';delete countEl.dataset.wip;\n    if (c.wipLimit")
    .replace("      countEl.textContent = `${colTasks.length}/${c.wipLimit}`;","      countEl.dataset.wip=c.wipLimit;\n      countEl.textContent = `${colTasks.length}/${c.wipLimit}`;");
  patched=patched.slice(0,start)+`    const columnKey=JSON.stringify([c,columnIndex===0,columnIndex===colsData.length-1]);
    let colEl=oldCols.get(String(c.id));
    let rebuilt=false;
    if(!colEl||cache.columns.get(colEl)!==columnKey){
      const draft=colEl?.querySelector('.composer-input')?.value;
      const oldList=colEl?.querySelector('.list');
      if(oldList)window.Sortable?.get(oldList)?.destroy();
${setup.replace('    const colEl =','    colEl =')}
${binding}
      colEl.querySelector('.list').dataset.col=c.id;
${composer}
      if(draft!=null&&qInp)qInp.value=draft;
      cache.columns.set(colEl,columnKey);
      rebuilt=true;
    }
${count}
    const listEl=colEl.querySelector('.list'),desiredCards=[];
    for(const task of colTasks){
      const key=boardCardSignature(task,taskIndex);
      let card=oldCards.get(String(task.id));
      if(!card||cache.cards.get(card)!==key){card=createCard(task,taskIndex);cache.cards.set(card,key);}
      desiredCards.push(card);
    }
    if(!desiredCards.length){
      const placeholder=listEl.querySelector('.empty-placeholder')||document.createElement('div');
      placeholder.className='empty-placeholder';placeholder.textContent='Hozircha vazifa yo‘q';desiredCards.push(placeholder);
    }
    reconcileBoardChildren(listEl,desiredCards);
    desiredCols.push(colEl);
    if(rebuilt)colEl.dataset.pendingDrag='true';
`+patched.slice(end);
  const oldAdd=between(patched,'  const addColCard =','  applyFilters();');
  patched=replaceOne(patched,oldAdd,`  let addColCard=container.querySelector('.add-column-card');
  if(!addColCard){
${addButton}
  }
  desiredCols.push(addColCard);
  const retainedCols=new Set(desiredCols);
  for(const col of container.children){
    if(!retainedCols.has(col)){
      const list=col.querySelector('.list');
      if(list)window.Sortable?.get(list)?.destroy();
    }
  }
  reconcileBoardChildren(container,desiredCols);
  for(const col of desiredCols){
    if(col.dataset.pendingDrag==='true'){delete col.dataset.pendingDrag;enableDragging(col.querySelector('.list'));}
  }
`);
  patched+=`function reconcileBoardChildren(parent,desired){
  const wanted=new Set(desired);
  for(const node of Array.from(parent.children))if(!wanted.has(node))node.remove();
  let next=parent.firstElementChild;
  for(const node of desired){
    if(node!==next)parent.insertBefore(node,next);
    next=node.nextElementSibling;
  }
}
function boardCardSignature(t,index){
  return JSON.stringify([t.publicId,t.title,t.priority,t.dueDate,t.isOverdue,t.totalChecklistItems,
    t.completedChecklistItems,t.loggedHours,t.estimatedHours,t.recurrenceRule,t.parentId,
    index.get(String(t.parentId))?.publicId,(t.directions||[]).map(d=>d.name),
    (t.labels||[]).map(l=>l.name),(t.assignees||[]).slice(0,3).map(a=>a.fullName||a.name)]);
}
\n`;
  source=replaceOne(source,original,patched);
  source=replaceOne(source,'function createCard(t) {','function createCard(t,taskIndex) {');
  source=replaceOne(source,'    const parentTask = tasksData.find(pt => pt.id === t.parentId);','    const parentTask = taskIndex?taskIndex.get(String(t.parentId)):tasksData.find(pt => pt.id === t.parentId);');
  source=replaceOne(source,"  document.getElementById('board-container')?.replaceChildren();","  const board=document.getElementById('board-container');\n  board?.querySelectorAll('.list').forEach(list=>window.Sortable?.get(list)?.destroy());\n  board?.replaceChildren();");
  source=replaceOne(source,'function attachDragging(listEl) {','function attachDragging(listEl) {\n  if(Sortable.get(listEl))return;');
  return source;
}
