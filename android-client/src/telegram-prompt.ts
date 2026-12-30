import type {AttemptStatus} from './telegram-handoff.ts';

const copy:Record<Exclude<AttemptStatus,'IDLE'>,string> = {
  WAITING: 'Telegramda tasdiqlang, so‘ng ilovaga qayting.',
  CHECKING: 'Server bilan bog‘lanyapmiz…',
  OFFLINE: 'Internet yo‘q. Ulanish tiklangach tasdiq yana tekshiriladi.',
  EXPIRED: 'Tasdiqlash muddati tugadi. Telegram orqali qayta kiring.',
  CANCELED: 'Telegram orqali kirish bekor qilindi.',
  RESTART: 'Tasdiqni davom ettirib bo‘lmadi. Telegram orqali qayta kiring.',
  THROTTLED: 'So‘rovlar ko‘paydi. Biroz kutib, qayta urinib ko‘ring.',
  READY: 'Internet tiklandi. Telegram orqali kirishni boshlang.',
  ERROR: 'Telegram tasdig‘ini tekshirib bo‘lmadi. Qayta urinib ko‘ring.'
};

export function telegramPrompt(actions:{check:()=>unknown; cancel:()=>unknown; start:()=>unknown}) {
  const dialog=document.createElement('dialog');
  dialog.id='telegram-attempt';
  dialog.setAttribute('aria-labelledby','telegram-attempt-title');
  dialog.setAttribute('aria-describedby','telegram-attempt-status');
  dialog.innerHTML='<header><button type="button" class="telegram-back" aria-label="Orqaga">‹</button>Telegram orqali kirish</header>'+
    '<div class="telegram-attempt-body"><span class="telegram-logo" aria-hidden="true"></span>'+
    '<h2 id="telegram-attempt-title"></h2><p id="telegram-attempt-status" role="status" aria-live="polite"></p>'+
    '<p class="telegram-return-hint">Qaytganingizda avtomatik tekshiramiz</p>'+
    '<button type="button" class="telegram-check"></button><button type="button" class="telegram-cancel"></button></div>';
  const logoSlot=dialog.querySelector('.telegram-logo')!;
  const title=dialog.querySelector('h2')!;
  const status=dialog.querySelector('p')!;
  const hint=dialog.querySelector<HTMLElement>('.telegram-return-hint')!;
  const check=dialog.querySelector<HTMLButtonElement>('.telegram-check')!;
  const cancel=dialog.querySelector<HTMLButtonElement>('.telegram-cancel')!;
  let current:AttemptStatus='IDLE';
  function terminal(){return ['CANCELED','EXPIRED','RESTART','READY'].includes(current);}
  check.addEventListener('click',()=>{if(terminal()||current==='ERROR'||current==='THROTTLED')actions.start();else actions.check();});
  cancel.addEventListener('click',()=>{if(terminal())dialog.close();else actions.cancel();});
  dialog.querySelector('.telegram-back')!.addEventListener('click',()=>cancel.click());
  dialog.addEventListener('cancel',event=>{
    event.preventDefault();
    if(terminal())dialog.close();else actions.cancel();
  });
  return {
    update(value:AttemptStatus){
      current=value;
      if(value==='IDLE'){if(dialog.open)dialog.close();return;}
      title.textContent=terminal()?'Telegram orqali kirish':'Tasdiqni kutyapmiz';
      status.textContent=copy[value];
      hint.hidden=value!=='WAITING';
      check.textContent=terminal()||(value==='ERROR'||value==='THROTTLED')?'Qayta urinish':'Tasdiqni tekshirish';
      cancel.textContent=terminal()?'Yopish':'Bekor qilish';
      check.disabled=value==='CHECKING'||value==='OFFLINE';
      if(!dialog.isConnected){
        const logo=document.querySelector('#telegram-web-login svg');
        if(logo)logoSlot.append(logo.cloneNode(true));
        document.body.append(dialog);
      }
      if(!dialog.open)dialog.showModal();
    },
    back(){
      if(!dialog.open)return false;
      cancel.click();
      return true;
    }
  };
}
