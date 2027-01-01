// The shell only sees metadata and opaque game IDs. It never executes a game.
window.ChoyGames = (() => {
  const root=document.getElementById('games-container');
  let epoch=0, active=null, prompt=null;
  const size=n=>n>=1000000 ? (n/1000000).toFixed(2)+' MB' : Math.ceil(n/1000)+' KB';
  function node(tag,text,cls) {
    const el=document.createElement(tag);
    if(cls)el.className=cls;
    if(text)el.textContent=text;
    return el;
  }
  function button(text,id,action){
    const btn=node('button',text,'btn-chip-action');
    btn.type='button';
    if(id)btn.id=id;
    btn.addEventListener('click',action);
    return btn;
  }
  function confirmAction(message,accept){
    const dialog=node('dialog',null,'app-nav-menu arcade-question');
    prompt=dialog;
    const close=value=>dialog.close(value);
    dialog.append(node('p',message),button('Bekor qilish','arcade-decline',()=>close('no')),
      button(accept,'arcade-accept',()=>close('yes')));
    document.body.append(dialog);
    return new Promise(resolve=>{
      dialog.onclose=()=>{
        if(prompt===dialog)prompt=null;
        dialog.remove();
        resolve(dialog.returnValue==='yes');
      };
      dialog.showModal();
    });
  }
  const status=node('p','','arcade-status');
  status.setAttribute('role','status');
  const progress=node('progress');
  progress.max=100;
  progress.setAttribute('aria-label','Yuklash');
  function cancel(){
    if(active){
      active.cancelled=true;
      void Mobile.arcade.cancel({op:active.op}).catch(()=>{});
    }
  }
  const stop=button('Bekor qilish','arcade-cancel',cancel);
  const panel=node('div',null,'arcade-panel');
  const list=node('div',null,'arcade-list');
  const clear=button('Kesh','arcade-clear',()=>run(null));
  panel.append(status,progress,stop,clear);
  function busy(job){
    active=job;
    stop.hidden=progress.hidden=!job?.download;
    progress.value=0;
    clear.disabled=!!job || clear.dataset.empty==='true';
    for(const btn of list.querySelectorAll('button'))btn.disabled=!!job;
  }
  async function refresh(version,message=''){
    const {games,used}=await Mobile.arcade.catalog();
    if(version!==epoch)return;
    status.textContent=message || games.length+' ta o‘yin';
    clear.textContent='Keshni tozalash · '+size(used);
    clear.dataset.empty=String(!used);
    clear.disabled=!used || !!active;
    const y=list.scrollTop;
    list.replaceChildren(...games.map(game=>{
      const row=node('div',null,'arcade-row');
      const info=node('div');
      info.append(node('strong',game.icon+' '+game.title),node('small',game.tag+' · '+
        (game.missing?size(game.missing):'Tayyor')));
      if(game.id==='g2048' && game.missing)info.append(node('small','12 ta klassik o‘yin bitta faylda'));
      if(game.tag.startsWith('3D'))info.append(node('small','Kuchli qurilma tavsiya etiladi'));
      if(game.id==='tidewater'||game.id==='island')info.append(node('small',game.desc));
      if(game.id==='sprite-garden'){
        const source=node('details');
        source.append(node('summary','Manba kodi · AGPL-3.0'),
          node('code',Mobile.origin+'/app/arcade/collection/sprite-garden/source.zip'));
        info.append(source);
      }
      const action=game.missing?'Yuklash':'O‘ynash';
      const btn=button(action,'',()=>run(game));
      btn.dataset.arcadeId=game.id;
      btn.disabled=!!active;
      btn.setAttribute('aria-label',action+' — '+game.title);
      btn.classList.toggle('primary',!game.missing);
      row.append(info,btn);
      return row;
    }));
    list.scrollTop=y;
  }
  async function run(game){
    if(active)return;
    const version=epoch;
    const job={op:Array.from(crypto.getRandomValues(new Uint32Array(4))).join('-'),download:!!game?.missing};
    const current=()=>version===epoch && active===job;
    busy(job);
    let listener,message='';
    try{
      if(game?.missing && !navigator.onLine){
        message='Internet yo‘q. Tayyor o‘yinlardan birini tanlang.';
        return;
      }
      if(game?.id==='tidewater'){
        const adapter=await navigator.gpu?.requestAdapter().catch(()=>null);
        if(!current()||job.cancelled)return;
        if(!adapter){message='Tidewater uchun WebGPU kerak. Bu qurilmada mavjud emas.';return;}
      }
      if(!game){
        if(await confirmAction('Barcha yuklangan o‘yinlar o‘chirilsinmi?','Tozalash') && current()){
          await Mobile.arcade.clear();
          message='Kesh tozalandi';
        }
      }else if(!game.missing){
        status.textContent='Tekshirilmoqda…';
        await Mobile.arcade.play({id:game.id,op:job.op});
      }else{
        status.textContent=game.title+' · '+size(game.missing);
        if(game.missing>=10000000){
          if(!await confirmAction(game.title+' · '+size(game.missing)+
              '. Katta o‘yin. Wi-Fi orqali yuklash tavsiya etiladi.','Davom etish')||!current())return;
        }
        listener=await Mobile.arcade.addListener('progress',e=>{
          if(!current()||e.op!==job.op)return;
          progress.value=Math.floor(100*e.done/e.total);
          status.textContent=game.title+' · '+progress.value+'% · '+size(e.done)+' / '+size(e.total);
        });
        const download=metered=>{
          if(job.cancelled)throw {code:'CANCELLED'};
          return Mobile.arcade.download({id:game.id,op:job.op,metered,limit:game.missing});
        };
        if(!current())return;
        try{await download(false)}
        catch(e){
          if(!current())return;
          if(job.cancelled)throw {code:'CANCELLED'};
          if(e.code!=='METERED')throw e;
          if(!await confirmAction('Mobil yoki cheklangan internet orqali '+size(game.missing)+' gacha yuklansinmi?','Yuklash')||!current())return;
          await download(true);
        }
        message=game.title+' tayyor';
      }
    }catch(e){
      message=({CANCELLED:'Yuklash bekor qilindi',SPACE:'Qurilmada joy yetarli emas',
        CHANGED:'Fayl mos kelmadi. Ilovani yangilang.',MISSING:'Kesh to‘liq emas. Qayta yuklang.'})[e.code]
        ||'Ulanishni tekshiring va qayta urinib ko‘ring.';
    }finally{
      if(listener)void Promise.resolve(listener.remove()).catch(()=>{});
      if(current()){
        active=null;
        try{await refresh(version,message)}catch{if(version===epoch)status.textContent='Katalogni qayta oching.'}
        if(version===epoch)busy(null);
      }
    }
  }
  function destroyCurrent(){
    if(!root.hasChildNodes() && !active)return;
    epoch++;
    prompt?.close('no');
    cancel();
    busy(null);
    root.replaceChildren();
  }
  return {
    destroyCurrent,
    closePrompt(){if(!prompt?.open)return false;prompt.close('no');return true},
    async init(){
      destroyCurrent();
      const version=epoch;
      busy(null);
      list.replaceChildren();
      clear.disabled=true;
      root.append(panel,list);
      status.textContent='Katalog ochilmoqda…';
      try{await refresh(version)}catch{if(version===epoch)status.textContent='Katalogni qayta oching.'}
    }
  };
})();
