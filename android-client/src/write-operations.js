// One outstanding intent per scoped input. Equal titles alone never identify an operation.
const writeSlots = new WeakMap();
const operationKey = key => 'op:' + key;
function bindWriteSlot(input, key) {
  const anchor = input.parentElement;
  let status = writeSlots.get(input)?.status;
  if (!status) {
    status = document.createElement('div');
    status.className = 'write-state';
    status.setAttribute('role','status');
    if (input.matches('[data-action=save-task]')) anchor.before(status);
    else anchor.after(status);
  }
  const slot = {input,key,status,book:draftBook};
  writeSlots.set(input,slot);
  const operation = draftBook?.entries.get(operationKey(key));
  const state = draftBook?.sending.has(key) ? 'sending' : operation ? 'waiting' : '';
  displayWrite(slot,state,state==='waiting' && !operation.supported ? 'Tasdiq kutilmoqda. Natijani tekshiring.' : undefined);
  return slot;
}
function displayWrite(slot, state, message) {
  const {status,book} = slot;
  if (book !== draftBook) return;
  clearTimeout(status.timer);
  status.dataset.state = state;
  const send = slot.input.parentElement?.querySelector('[data-action=add-comment],[data-action=add-subtask]');
  if (send) {
    send.disabled = state === 'sending';
    send.setAttribute('aria-busy',String(send.disabled));
  }
  status.textContent = message || ({sending:'Saqlanmoqda…',waiting:'Tasdiq kutilmoqda. Qayta urinib ko‘ring.',
    saved:'✓ Saqlandi',error:'Saqlanmadi. Qoralama saqlandi.'})[state] || '';
  status.hidden = !state;
  if (state === 'saved') status.timer = setTimeout(()=>{status.hidden=true;},2400);
}

function newOperationId() {
  if (crypto.randomUUID) return crypto.randomUUID();
  const bytes = crypto.getRandomValues(new Uint8Array(16));
  bytes[6] = (bytes[6] & 15) | 64;
  bytes[8] = (bytes[8] & 63) | 128;
  return [...bytes].map((v,i)=>([4,6,8,10].includes(i)?'-':'')+v.toString(16).padStart(2,'0')).join('');
}

async function createOnce(input,key,path,body) {
  const book = draftBook;
  if (!book || book.epoch !== sessionEpoch || book.sending.has(key)) throw Error('Amal kutilmoqda');
  const opKey = operationKey(key);
  const payload = JSON.stringify(body);
  const previous = book.entries.get(opKey);
  const notify = (state,message) => {
    const slot = writeSlots.get(input);
    if (slot?.key !== key || slot.book !== book) return;
    displayWrite(slot,state,message);
    if (input.id === 'comment-input' && input.getClientRects().length) {
      slot.status.scrollIntoView({block:'nearest',inline:'nearest',behavior:'instant'});
    }
  };
  const fail = message => {notify('error',message);throw Object.assign(Error(message),{isHandled:true});};
  if (previous && previous.payload !== payload &&
      !window.confirm('Avvalgi amal tasdiqlanmadi. O‘zgargan matnni alohida yuborasizmi?')) {
    fail('Avvalgi amalni tekshiring. Matn saqlandi.');
  }
  const retry = previous?.payload === payload;
  if (retry && (!previous.supported || !book.supported)) {
    fail('Server qayta yuborishni himoyalamaydi. Avval natijani tekshiring.');
  }
  const op = retry ? previous : {id:newOperationId(), payload, supported:book.supported};
  book.sending.add(key);
  notify('sending');
  try {
    // Persist the operation before crossing the network, including when a draft write is in flight.
    writeDraft(opKey,op);
    await book.writing;
    if (book !== draftBook || book.epoch !== sessionEpoch) throw Error('AUTH');
    if (book.dirty || book.warned) {
      if (!retry) book.entries.delete(opKey);
      fail('Telefonga saqlanmadi. Matnni nusxalang va qayta urining.');
    }
    let response;
    try {
      const request = op.supported ? {...body,operationId:op.id} : body;
      response = await api(path,{method:'POST',body:JSON.stringify(request),silent:true});
      if (!response?.data?.id) throw Error('Tasdiq olinmadi');
    } catch (error) {
      if (book !== draftBook) throw error;
      if (error.status >= 400 && error.status < 500 && error.status !== 408) {
        if (!retry && error.status !== 409) writeDraft(opKey,null);
        notify('error',error.message);
      } else {
        notify('waiting',op.supported ? undefined : 'Tasdiq kutilmoqda. Natijani tekshiring.');
      }
      throw Object.assign(error,{isHandled:true});
    }
    if (book !== draftBook || book.epoch !== sessionEpoch) throw Error('AUTH');
    notify('saved');
    return response;
  } finally {book.sending.delete(key);}
}

function draftCount() {
  return new Set([...(draftBook?.entries.keys() || [])].map(key=>key.replace(/^op:/,''))).size;
}
