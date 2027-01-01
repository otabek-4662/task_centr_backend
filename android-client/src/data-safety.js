// Installed only in the Android adapter. One writer, at most one newer snapshot queued.
let draftBook, readableChat;
const draftField = id => document.getElementById(id);
function draftKey(kind, id, workspace = currentWsId) {
  return JSON.stringify([String(currentUserId), workspace, kind, id]);
}
function forgetDrafts() {
  draftBook = null;
  readableChat = null;
  window.cancelAttachmentDelete?.();
  for (const id of ['comment-input','checklist-input','subtask-input','chat-msg-input','f-title','f-desc']) {
    const input = draftField(id);
    if (input) input.value = '';
  }
}
async function loadDrafts(owner, epoch) {
  owner = String(owner);
  if (draftBook?.owner === owner && draftBook.epoch === epoch) return;
  forgetDrafts();
  const book = {owner, epoch, entries:new Map(), sending:new Set(), supported:currentUser?.writeOperations===true};
  try {
    const data = await Mobile.drafts.load(owner);
    if (data) book.entries = new Map(JSON.parse(data));
  } catch {
    book.unavailable = true;
  }
  if (epoch === sessionEpoch && owner === String(currentUserId)) draftBook = book;
}
function flushDrafts(book) {
  if (!book || book !== draftBook || book.epoch !== sessionEpoch) return;
  if (!book.writing) book.writing = drainDrafts(book).finally(()=>{
    book.writing=null;
    if (book.dirty && !book.warned) return flushDrafts(book);
  });
  return book.writing;
}
async function drainDrafts(book) {
  try {
    while (book.dirty && book === draftBook && book.epoch === sessionEpoch) {
      book.dirty = false;
      if (book.unavailable) throw Error();
      await Mobile.drafts.save(book.owner, book.entries.size ? JSON.stringify([...book.entries]) : '');
      book.warned = false;
    }
  } catch {
    book.dirty = true;
    if (book === draftBook && !book.warned) {
      book.warned = true;
      showErrorNotification('Qoralama faqat xotirada. Ilovani yopishdan oldin matnni nusxalang.');
    }
  }
}
function writeDraft(key, value) {
  const book = draftBook;
  if (!book || book.epoch !== sessionEpoch || book.owner !== String(currentUserId)) return;
  if (value) book.entries.set(key, value);
  else if (!book.entries.delete(key)) return;
  book.dirty = true;
  void flushDrafts(book);
}
function completeText(key, raw, book) {
  if (book !== draftBook || !book) return;
  book.entries.delete(operationKey(key));
  if (book.entries.get(key) === raw) book.entries.delete(key);
  book.dirty = true;
  void flushDrafts(book);
}
const chatTextKey = () => draftKey('chat', chatScope(), null);
function restoreChatText() {
  const input = draftField('chat-msg-input');
  const key = chatTextKey();
  if (readableChat === key && chatCanSend() && !input.value) {
    input.value = draftBook?.entries.get(key) || '';
  }
}

// Never carry DOM values between sheets. Restore only after the scoped read succeeds.
const detailWrites = new Set();
function bindDetail(taskId) {
  for (const id of ['checklist-input','comment-input','subtask-input']) {
    const input = draftField(id);
    input.value = '';
    const key = draftKey(id,taskId);
    if (id !== 'checklist-input') bindWriteSlot(input,key);
    input.readOnly = !!draftBook?.entries.has(key);
    input.disabled = detailWrites.has(key);
  }
}
function restoreDetail(id, taskId) {
  const input = draftField(id);
  if (!input.value) input.value = draftBook?.entries.get(draftKey(id, taskId)) || '';
  input.readOnly = false;
}
function beginDetail(input, taskId) {
  const key = draftKey(input.id, taskId), raw = input.value, book = draftBook;
  detailWrites.add(key);
  input.disabled = true;
  return success => {
    if (success) completeText(key, raw, book);
    detailWrites.delete(key);
    if (book !== draftBook || key !== draftKey(input.id, currentTaskId)) return;
    if (success && input.value === raw) input.value = '';
    input.disabled = false;
  };
}

const formFields = {title:'f-title',description:'f-desc',priority:'f-priority',dueDate:'f-date',
  estimatedHours:'f-est-hours',recurrenceRule:'f-recurrence',parentId:'f-parent-task',columnId:'f-col',sprintId:'f-sprint'};
const formPickers = {assigneeIds:'f-assignee-picker',directionIds:'f-direction-picker',labelIds:'f-label-picker'};
function formSnapshot() {
  return {...taskFormValues(), title:draftField('f-title').value, description:draftField('f-desc').value};
}
function formChanges(values, base) {
  return Object.fromEntries(Object.entries(values).filter(([key,v])=>!equalTaskField(v,base[key])));
}
function restoreForm(id) {
  const key = draftKey('form', id), base = formSnapshot();
  Object.assign(taskFormScope, {key,base});
  bindWriteSlot(document.querySelector('[data-action=save-task]'),key);
  const saved = draftBook?.entries.get(key);
  if (!saved) return;
  for (const [name, field] of Object.entries(formFields)) {
    if (!Object.hasOwn(saved.changes,name)) continue;
    const input = draftField(field), value = String(saved.changes[name] ?? '');
    if (input && (!input.options || [...input.options].some(o=>o.value===value))) input.value = value;
  }
  for (const [name, picker] of Object.entries(formPickers)) {
    if (!saved.changes[name]) continue;
    for (const item of draftField(picker).querySelectorAll('[data-id]')) {
      const active = saved.changes[name].includes(item.dataset.id);
      item.classList.toggle('active',active);
      item.setAttribute('aria-pressed',String(active));
    }
  }
  // Preserve conflict detection against the last server values seen before editing.
  if (id && saved.original) Object.assign(boardTaskEdit.original,saved.original);
  showToast('Qoralama tiklandi');
}
function rememberForm() {
  if (!taskFormScope?.key || !taskFormVisible() || taskFormScope.workspaceId !== currentWsId ||
      taskFormScope.epoch !== sessionEpoch) return;
  const changes = formChanges(formSnapshot(),taskFormScope.base);
  const original = {};
  if (draftField('f-id').value) {
    for (const name of Object.keys(changes)) original[name] = boardTaskEdit.original[name];
  }
  writeDraft(taskFormScope.key, Object.keys(changes).length || savingTask ? {changes,original} : null);
}
function pendingForm() {
  const {key,base,workspaceId} = taskFormScope;
  return {book:draftBook,key,base,workspaceId,sent:formSnapshot()};
}
function finishForm(pending, saved, sprintSaved, sheetCurrent) {
  if (!pending.book || pending.book !== draftBook || pending.book.epoch !== sessionEpoch) return;
  const {key,base,sent,book} = pending;
  book.entries.delete(operationKey(key));
  book.dirty = true;
  const open = taskFormVisible() && taskFormScope?.key === key;
  const latest = open ? formSnapshot() : {...base,...book.entries.get(key)?.changes};
  const changes = formChanges(latest,sent);
  const original = canonicalTaskValues(saved);
  const form = {...sent,title:sent.title.trim(),description:sent.description.trim()};
  if (!sprintSaved) {
    changes.sprintId = latest.sprintId;
    form.sprintId = original.sprintId;
  }
  const nextKey = draftKey('form',saved.id,pending.workspaceId);
  const dirty = Object.keys(changes).length > 0;
  if (dirty && nextKey !== key) book.entries.delete(key);
  if (dirty) {
    writeDraft(nextKey,{changes,original:Object.fromEntries(Object.keys(changes).map(k=>[k,original[k]]))});
    if (open) {
      currentTaskId = saved.id;
      draftField('f-id').value = saved.id;
      sheetTitle.textContent = 'Vazifani tahrirlash';
      boardTaskEdit = {id:saved.id,current:taskScopeGuard(saved.id),form,original};
      Object.assign(taskFormScope,{key:nextKey,base:form});
      const slot=bindWriteSlot(document.querySelector('[data-action=save-task]'),nextKey);
      displayWrite(slot,'error','Oxirgi o‘zgarish hali saqlanmadi.');
    }
    if (currentWsId === pending.workspaceId) showToast(open
      ? 'Oxirgi o‘zgarish saqlanmadi. Tahrirni davom ettiring.'
      : 'Yangi tahrir kartada qoralama bo‘lib qoldi.');
  } else {
    writeDraft(key,null);
    void flushDrafts(book);
    if (sheetCurrent() || open) closeSheet();
    if (currentWsId === pending.workspaceId) {
      haptic('notification','success');
      showToast('Muvaffaqiyatli saqlandi');
    }
  }
}
function captureDraft({target}) {
  if (!draftBook) return;
  if (['comment-input','checklist-input','subtask-input'].includes(target.id)) {
    if (currentTaskId) writeDraft(draftKey(target.id,currentTaskId),target.value);
  } else if (target.id === 'chat-msg-input') writeDraft(chatTextKey(),target.value);
  else if (target.matches?.('.composer-input')) {
    const col = target.closest('.col')?.querySelector('.list')?.dataset.col;
    if (col) writeDraft(draftKey('quick',col),target.value);
  } else if (target.closest?.('#task-form-view')) rememberForm();
}
document.addEventListener('input',captureDraft);
document.addEventListener('change',captureDraft);
document.addEventListener('click',event=>{
  if (event.target.closest?.('#task-form-view [data-id]')) queueMicrotask(rememberForm);
});
document.addEventListener('visibilitychange',()=>{if(document.hidden)void flushDrafts(draftBook)});
window.addEventListener('pagehide',()=>void flushDrafts(draftBook));

function confirmAttachmentDelete(name) {
  return new Promise(resolve=>{
    const dialog = document.createElement('dialog');
    dialog.id = 'attachment-confirm';
    dialog.setAttribute('aria-labelledby','attachment-question');
    dialog.innerHTML = '<p id="attachment-question"></p><button type="button" value="cancel" autofocus>Bekor qilish</button> <button type="button" value="delete">O‘chirish</button>';
    dialog.firstChild.textContent = '«'+name+'» faylini o‘chirasizmi?';
    const finish = ok => {
      if (!dialog.open) return;
      window.cancelAttachmentDelete = null;
      dialog.close();
      dialog.remove();
      resolve(ok);
    };
    window.cancelAttachmentDelete = ()=>{finish(false);return true;};
    dialog.oncancel = e=>{e.preventDefault();finish(false);};
    dialog.onclick = e=>{if(e.target.matches('button'))finish(e.target.value==='delete');};
    document.body.append(dialog);
    dialog.showModal();
    dialog.querySelector('[value=cancel]').focus();
  });
}
