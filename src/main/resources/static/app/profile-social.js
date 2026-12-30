// Social profiles are separate from the credential editor. Every render consumes
// a server-filtered DTO; visitor cards never merge /api/me or local account data.
(() => {
  'use strict';
  const BASE='/api/profiles';
  const audience=[['ALL','Barcha foydalanuvchilar'],['CONTACTS','Kontakt va do‘stlar'],['WORKSPACE','Umumiy ish maydoni a’zolari'],['SELF','Faqat men']];
  const privacyLabels={name:'Login',fullName:'Ism',avatarUrl:'Avatar',bio:'Bio',profession:'Kasb',city:'Shahar',links:'Havolalar',statusNickname:'Maqom',assigned:'Biriktirilgan vazifalar',done:'Bajarilgan vazifalar',focusSessions:'Fokus sessiyalari',online:'Onlayn holat',lastSeenAt:'Oxirgi faollik',focusActive:'Fokus holati',relations:'Aloqalar soni',achievements:'Yutuqlar',xp:'XP',activity:'Faollik tarixi'};
  let state=null, bridge=null;
  const el=(tag,cls,text)=>{const n=document.createElement(tag);if(cls)n.className=cls;if(text!=null)n.textContent=String(text);return n;};
  const btn=(label,run,cls='sp-button',disabled=false)=>{const b=el('button',cls,label);b.type='button';b.disabled=disabled;b.addEventListener('click',run);return b;};
  const add=(p,...children)=>{p.append(...children);return p;};
  const str=v=>typeof v==='string'?v:'';
  const number=v=>Number.isInteger(v)&&v>=0?String(v):null;
  const path=id=>BASE+'/'+encodeURIComponent(String(id));
  const same=s=>Boolean(s&&s===state&&s.bridge.current());
  const canRead=(s,read)=>same(s)&&s.read===read;
  const valid=(dto,id,owner)=>dto&&String(dto.id)===String(id)&&dto.owner===owner;
  const fmtDate=v=>{const date=new Date(v);return v&&Number.isFinite(date.getTime())?new Intl.DateTimeFormat('uz-UZ',{dateStyle:'medium',timeStyle:'short'}).format(date):'';};
  function label(parent,title,tag='input',value='',attrs={}){
    const l=el('label','sp-field');l.append(el('span','',title));const input=el(tag,'sp-input');Object.assign(input,attrs);input.value=value;input.setAttribute('aria-label',title);l.append(input);parent.append(l);return input;
  }
  function select(parent,title,options,value){const l=el('label','sp-field');l.append(el('span','',title));const s=el('select','sp-input');s.setAttribute('aria-label',title);for(const [key,text] of options){const o=el('option','',text);o.value=key;s.append(o);}s.value=value;l.append(s);parent.append(l);return s;}
  function errors(parent){const n=el('p','sp-message');n.setAttribute('role','status');n.setAttribute('aria-live','polite');parent.append(n);return n;}
  function errorText(e){return e?.status===404?'Profil topilmadi yoki sizga ko‘rinmaydi.':e?.status===403?'Bu amal uchun ruxsat yo‘q.':e?.status===409?'Holat o‘zgargan. Qayta yangilang.':e?.status===400?'Ma’lumotlarni tekshirib, qayta urinib ko‘ring.':'So‘rov bajarilmadi. Qayta urinib ko‘ring.';}
  const request=(b,url,method='GET',payload)=>b.api(url,{method,silent:true,...(payload===undefined?{}:{body:JSON.stringify(payload)})},method==='GET').then(r=>r.data);
  function link(v){try{const u=new URL(v);if(u.protocol!=='https:'||u.username||u.password)return null;const a=el('a','sp-link',u.hostname+u.pathname.slice(0,100));a.href=u.href;a.target='_blank';a.rel='noopener noreferrer';return a;}catch{return null;}}
  function stat(parent,value,title){if(number(value)===null)return;const cell=el('div','sp-stat');cell.append(el('strong','',number(value)),el('small','',title));parent.append(cell);}
  const hasStatus=value=>Boolean(value&&(str(value.emoji).trim()||str(value.text).trim()||value.busy===true));
  function hero(dto,owner,actions,decorations=[]){
    const identity=el('section','sp-card sp-identity');
    // Safe, finite local palette, not admin-provided CSS or executable asset URLs.
    const palette=['#e9bad8','#a7b8f6','#9ad9c7','#e8c393','#b7a1ef'];
    for(const item of decorations){
      const kind={AVATAR_FRAME:'frame',BANNER:'banner',THEME:'theme',ACCENT:'accent',EFFECT:'effect'}[item.type];
      if(!kind||typeof item.code!=='string')continue;
      const hash=Array.from(item.code).reduce((sum,c)=>(sum+c.charCodeAt(0))%palette.length,0);
      identity.classList.add('sp-equipped-'+kind);identity.style.setProperty('--sp-'+kind+'-color',palette[hash]);
    }
    const art=el('div','sp-banner');art.setAttribute('aria-hidden','true');
    add(art,el('span','sp-banner-moon'),el('span','sp-banner-mountains'),el('span','sp-banner-label','Sakura Dusk'));identity.append(art);
    const main=el('div','sp-identity-main'),identityRow=el('div','sp-id-row');
    const fullName=str(dto.fullName),login=str(dto.name),display=fullName||login||'Foydalanuvchi';
    const initials=(fullName||login).trim().split(/\s+/).slice(0,2).map(x=>Array.from(x)[0]).join('').toUpperCase()||'•';
    const av=el('div','sp-avatar',initials);av.setAttribute('aria-hidden','true');
    // Only authenticated app-origin artwork can be fetched automatically.
    try{if(dto.avatarUrl){const u=new URL(dto.avatarUrl,location.origin);if(u.origin===location.origin&&u.pathname.startsWith('/app/')){const img=el('img');img.src=u.href;img.alt='';img.referrerPolicy='no-referrer';img.addEventListener('error',()=>img.remove(),{once:true});av.append(img);}}}catch{}
    const name=el('div','sp-name');name.append(el('h2','',display));
    if(login)name.append(el('div','sp-muted','@'+login));
    const badges=el('div','sp-badges');
    if(str(dto.statusNickname))badges.append(el('span','sp-rank','✦ '+dto.statusNickname));
    if(typeof dto.online==='boolean')badges.append(el('span',dto.online?'sp-online':'sp-muted',dto.online?'● Onlayn':'Oflayn'));
    if(dto.focusActive===true)badges.append(el('span','sp-focus','Fokusda'));
    if(badges.childElementCount)name.append(badges);
    identityRow.append(av,name);main.append(identityRow);
    if(owner)main.append(actions);
    if(hasStatus(dto.status)){const status=el('p','sp-status',[str(dto.status.emoji).trim(),str(dto.status.text).trim()].filter(Boolean).join(' ')||'Band');if(dto.status.busy===true&&(str(dto.status.emoji).trim()||str(dto.status.text).trim()))status.append(el('small','sp-busy','Band'));if(fmtDate(dto.status.expiresAt))status.title='Tugash: '+fmtDate(dto.status.expiresAt);main.append(status);}
    if(str(dto.bio))main.append(el('p','sp-bio',dto.bio));
    const info=el('div','sp-meta');for(const v of [dto.profession,dto.city])if(str(v))info.append(el('span','',v));
    if(dto.lastSeenAt&&dto.online===false&&fmtDate(dto.lastSeenAt))info.append(el('span','','Oxirgi faollik: '+fmtDate(dto.lastSeenAt)));
    if(info.childElementCount)main.append(info);
    const links=el('div','sp-links');if(Array.isArray(dto.links))for(const v of dto.links){const a=link(v);if(a)links.append(a);}if(links.childElementCount)main.append(links);
    if(!owner)main.append(actions);
    const relations=el('div','sp-relations');for(const [key,label] of [['followers','Kuzatuvchi'],['followingCount','Kuzatilmoqda'],['friends','Do‘stlar']])if(number(dto.relations?.[key])!==null)relations.append(add(el('div',''),el('strong','',number(dto.relations[key])),el('small','',label)));
    if(relations.childElementCount)main.append(relations);identity.append(main);return identity;
  }
  function metrics(dto,owner,s){
    const wrap=el('div','sp-metrics'), card=el('section','sp-card sp-activity');
    card.append(el('h2','','Faoliyat'),el('p','sp-muted','Server tasdiqlagan ma’lumotlar'));
    const stats=el('div','sp-stat-grid');
    stat(stats,dto.stats?.assigned,'Biriktirilgan');stat(stats,dto.stats?.done,'Bajarilgan');stat(stats,dto.stats?.focusSessions,'Fokus sessiyalari');
    if(stats.childElementCount)card.append(stats);else card.append(el('p','sp-muted',owner?'Faoliyat ma’lumotlari mavjud emas.':'Faoliyat ma’lumotlari ochiq emas.'));
    wrap.append(card);
    if(owner)wrap.append(xpCard(s));
    return wrap;
  }
  function xpValid(data){
    return data&&typeof data.enabled==='boolean'&&['lifetimeXp','availableXp','adminBonusXp'].every(key=>Number.isSafeInteger(data[key])&&data[key]>=0)
      &&(data.level===null||Number.isSafeInteger(data.level)&&data.level>=0)&&Array.isArray(data.achievements)
      &&data.achievements.every(a=>a&&typeof a.code==='string'&&typeof a.name==='string'&&(a.pinnedPosition===null||Number.isInteger(a.pinnedPosition)&&a.pinnedPosition>=1&&a.pinnedPosition<=3));
  }
  async function loadXp(s){
    if(!same(s)||s.xpBusy||s.xpLoading)return;
    const read=++s.xpRead;s.xp=null;s.xpLoading=true;s.xpError='';ownerRender(s);
    try{const data=await request(s.bridge,'/api/xp/me');if(same(s)&&s.xpRead===read){if(!xpValid(data))throw Error('INVALID_RESPONSE');s.xp=data;}}
    catch(e){if(same(s)&&s.xpRead===read){s.xp=null;s.xpError=e?.status===404?'XP xizmati bu relizda yoqilmagan.':'XP ma’lumotlari tasdiqlanmadi.';}}
    finally{if(same(s)&&s.xpRead===read){s.xpLoading=false;ownerRender(s);}}
  }
  function xpCard(s){
    const card=el('section','sp-card sp-upcoming');
    card.append(el('h2','','Yutuqlar va XP'));
    if(!s||s.xpLoading){card.append(el('p','sp-muted','XP ma’lumotlari yuklanmoqda…'));return card;}
    if(!s.xp){card.append(el('p','sp-muted',s.xpError||'XP ma’lumotlari tasdiqlanmadi.'),btn('Qayta urinish',()=>loadXp(s),'sp-button sp-quiet'));return card;}
    const x=s.xp;
    if(!x.enabled)card.append(el('p','sp-muted','XP qoidalari hali admin tomonidan sozlanmagan.'));
    const xpGrid=el('div','sp-stat-grid');stat(xpGrid,x.lifetimeXp,'Topilgan XP');stat(xpGrid,x.availableXp,'Sarflash balansi');stat(xpGrid,x.adminBonusXp,'Admin bonusi');card.append(xpGrid);
    const level=el('p','sp-xp-level',x.level===null?'Daraja qoidasi sozlanmagan.':x.level+'-daraja');card.append(level);
    const pins=x.achievements.filter(a=>a.pinnedPosition!=null).sort((a,b)=>a.pinnedPosition-b.pinnedPosition).slice(0,3);
    if(pins.length){card.append(el('h3','sp-xp-subtitle','Qadalgan yutuqlar'));const grid=el('div','sp-pins');for(const a of pins)grid.append(add(el('div','sp-pin'),el('span','sp-pin-icon','✦'),el('strong','',a.name),el('small','',fmtDate(a.earnedAt))));card.append(grid);}
    else card.append(el('p','sp-muted',x.achievements.length?'Qadalgan yutuqlar yo‘q.':'Hozircha yutuq olinmagan.'));
    const actions=el('div','sp-actions');
    actions.append(btn('Yutuqlar va qadash',()=>showPins(s),'sp-button',s.xpBusy||!x.achievements.length),btn('XP tarixi',()=>showLedger(s),'sp-button',s.xpBusy),btn('XP do‘koni',()=>showShop(s),'sp-button',s.xpBusy));
    card.append(actions);return card;
  }
  function showPins(s){
    if(!same(s)||!s.xp||s.xpBusy)return;s.bridge.modal('Yutuqlar va qadash',(panel,current)=>{
      panel.classList.add('sp-form');const all=s.xp.achievements,selected=new Set(all.filter(a=>a.pinnedPosition!=null).sort((a,b)=>a.pinnedPosition-b.pinnedPosition).map(a=>a.code));
      panel.append(el('p','sp-muted','Olingan yutuqlarning eng ko‘pi 3 tasini profilga qadash mumkin.'));
      const notice=errors(panel);
      for(const a of all){const row=el('label','sp-check');const check=el('input');check.type='checkbox';check.checked=selected.has(a.code);check.setAttribute('aria-label',a.name);
        check.addEventListener('change',()=>{if(check.checked){if(selected.size>=3){check.checked=false;notice.textContent='Eng ko‘pi 3 ta yutuq qadaladi.';return;}selected.add(a.code);}else selected.delete(a.code);notice.textContent='';});
        const txt=el('div','sp-earned');txt.append(el('strong','',a.name));if(fmtDate(a.earnedAt))txt.append(el('small','sp-muted',fmtDate(a.earnedAt)));row.append(check,txt);panel.append(row);}
      const save=btn('Qadashni saqlash',async()=>{if(!same(s)||!current()||s.xpBusy||save.disabled)return;s.xpBusy=true;save.disabled=true;notice.textContent='Saqlanmoqda…';++s.xpRead;
        try{const data=await request(s.bridge,'/api/xp/me/pins','PUT',{codes:[...selected]});if(!same(s))return;if(!xpValid(data))throw Error('INVALID_RESPONSE');s.xp=data;if(current()){s.bridge.close();s.bridge.toast('Yutuqlar saqlandi.');}}
        catch(e){if(same(s)&&current())notice.textContent=errorText(e);}finally{if(same(s)){s.xpBusy=false;ownerRender(s);}if(current())save.disabled=false;}
      },'sp-button sp-primary');panel.append(save);
    });
  }
  async function loadCosmetics(s){
    if(!same(s)||s.cosmeticsLoading)return;
    s.cosmeticsLoading=true;const read=++s.cosmeticsRead;
    try{
      const data=await request(s.bridge,'/api/xp/me/shop');
      if(same(s)&&read===s.cosmeticsRead&&Array.isArray(data?.inventory)){
        s.cosmetics=data.inventory.filter(i=>i&&i.equipped===true&&typeof i.code==='string'&&typeof i.type==='string');
      }
    }catch{if(same(s)&&read===s.cosmeticsRead)s.cosmetics=[];}
    finally{if(same(s)&&read===s.cosmeticsRead){s.cosmeticsLoading=false;ownerRender(s);}}
  }
  function showShop(s){
    if(!same(s)||!s.xp)return;s.bridge.modal('XP do‘koni',(panel,current)=>{
      panel.classList.add('sp-form');panel.append(el('p','sp-muted','Faqat profil uchun kosmetik bezaklar. Real pul yoki XP o‘tkazish yo‘q.'));
      const notice=errors(panel),body=el('div','sp-shop-list');panel.append(body);
      let state=null,busy=false,seq=0;
      const validData=data=>data&&Number.isSafeInteger(data.availableXp)&&data.availableXp>=0&&Array.isArray(data.items)&&Array.isArray(data.inventory);
      const typeLabel=type=>({AVATAR_FRAME:'Ramka',BANNER:'Banner',THEME:'Mavzu',ACCENT:'Rang',EFFECT:'Effekt'}[type]||'Bezak');
      function render(){
        if(!current()||!state)return;body.replaceChildren();
        body.append(add(el('div','sp-shop-balance'),el('span','sp-muted','Sarflash balansi'),el('strong','',state.availableXp+' XP')));
        body.append(el('h3','sp-xp-subtitle','Bezaklar'));
        if(!state.items.length)body.append(el('p','sp-muted','Admin hali kosmetik bezaklarni joylamagan.'));
        for(const item of state.items){
          if(!item||typeof item.code!=='string'||typeof item.name!=='string'||!Number.isSafeInteger(item.priceXp)||item.priceXp<=0)continue;
          const row=el('div','sp-shop-row'),copy=el('div','sp-shop-copy');
          copy.append(el('strong','',item.name),el('small','sp-muted',typeLabel(item.type)+' · '+item.priceXp+' XP'));
          if(str(item.description))copy.append(el('p','sp-muted',item.description));
          if(item.owned)row.append(copy,el('span','sp-shop-owned','Olingan'));
          else {
            const available=item.active===true&&item.eligible===true&&state.availableXp>=item.priceXp;
            row.append(copy,btn(item.priceXp+' XP xarid',()=>mutate('POST','/api/xp/me/shop/purchase',{code:item.code}),'sp-button sp-primary',busy||!available));
          }body.append(row);
        }
        body.append(el('h3','sp-xp-subtitle','Inventar'));
        if(!state.inventory.length)body.append(el('p','sp-muted','Inventar bo‘sh.'));
        for(const item of state.inventory){if(typeof item.code!=='string'||typeof item.name!=='string'||typeof item.type!=='string')continue;
          const row=el('div','sp-shop-row'),copy=el('div','sp-shop-copy');
          copy.append(el('strong','',item.name),el('small','sp-muted',typeLabel(item.type)));
          if(item.equipped)copy.append(el('small','sp-shop-owned','Jihozlangan'));
          row.append(copy,btn(item.equipped?'Yechish':'Jihozlash',()=>mutate('PUT','/api/xp/me/shop/equip',{type:item.type,code:item.equipped?null:item.code}),'sp-button',busy));
          body.append(row);
        }
      }
      async function load(){const read=++seq;notice.textContent='Do‘kon yuklanmoqda…';try{
        const data=await request(s.bridge,'/api/xp/me/shop');if(!current()||read!==seq)return;
        if(!validData(data))throw Error('INVALID_RESPONSE');state=data;notice.textContent='';render();
      }catch(e){if(current()&&read===seq){notice.textContent=e?.status===404?'XP do‘koni bu relizda yoqilmagan.':errorText(e);body.replaceChildren(btn('Qayta urinish',load,'sp-button'));}}}
      async function mutate(method,url,payload){
        if(!current()||busy||!state)return;busy=true;++seq;++s.cosmeticsRead;s.cosmeticsLoading=false;notice.textContent='So‘rov bajarilmoqda…';render();
        try{const next=await request(s.bridge,url,method,payload);if(!same(s)||!current())return;if(!validData(next))throw Error('INVALID_RESPONSE');
          state=next;notice.textContent='Saqlandi.';s.cosmetics=next.inventory.filter(i=>i&&i.equipped===true&&typeof i.code==='string'&&typeof i.type==='string');ownerRender(s);if(method==='POST')void loadXp(s);
        }catch(e){if(current())notice.textContent=errorText(e);}
        finally{busy=false;if(current())render();}
      }
      load();
    });
  }
  function showLedger(s){
    if(!same(s)||!s.xp)return;s.bridge.modal('XP tarixi',(panel,current)=>{
      panel.classList.add('sp-form');const notice=errors(panel),rows=el('div','sp-ledger');panel.append(rows);let seq=0;
      async function loadPage(page=0){if(!current())return;const n=++seq;rows.replaceChildren();notice.textContent='Yuklanmoqda…';
        try{const data=await request(s.bridge,'/api/xp/me/ledger?page='+page+'&size=20');if(!current()||seq!==n)return;notice.textContent='';
          const list=Array.isArray(data?.content)?data.content:[];if(!list.length)notice.textContent='XP tarixi hozircha bo‘sh.';
          for(const item of list){if(!Number.isSafeInteger(item?.amount))continue;const row=el('div','sp-ledger-row'),copy=el('div','');copy.append(el('strong','',str(item.reason)||({TASK:'Vazifa',FOCUS:'Fokus',ADMIN_BONUS:'Admin bonusi',ACHIEVEMENT:'Yutuq',SEASON:'Mavsum'}[item.kind])||'XP yozuvi'),el('small','sp-muted',fmtDate(item.earnedAt)));row.append(copy,el('strong',item.amount<0?'sp-xp-negative':'sp-xp-positive',(item.amount>0?'+':'')+item.amount+' XP'));rows.append(row);}
          const nav=el('div','sp-actions');if(page>0)nav.append(btn('Oldingi',()=>loadPage(page-1)));if(Number(data?.totalPages)>page+1)nav.append(btn('Keyingi',()=>loadPage(page+1)));if(nav.childElementCount)rows.append(nav);
        }catch(e){if(current()&&seq===n)notice.textContent=errorText(e);}}
      loadPage();
    });
  }
  function ownerRender(s){
    if(!same(s)||!s.host?.isConnected)return;
    const root=s.host;root.replaceChildren();root.className='sp-root';
    const top=el('div','sp-toolbar');top.append(el('span','sp-eyebrow','SHAXSIY MAKON'),btn('Foydalanuvchini topish',()=>search(s.bridge),'sp-button sp-quiet',s.loading));root.append(top);
    if(s.loading){root.append(el('p','sp-state','Profil yuklanmoqda…'));return;}
    if(!s.dto){
      root.append(add(el('div','sp-state'),el('p','',s.error||'Ijtimoiy profil ma’lumotlari yuklanmadi.'),btn('Qayta urinish',()=>load(s),'sp-button')));return;}
    const dto=s.dto,actions=el('div','sp-actions');
    actions.append(btn('Profilni tahrirlash',()=>edit(s),'sp-button sp-primary',s.busy),btn('Status',()=>status(s),'sp-button',s.busy),btn('Havolani ulashish',()=>s.bridge.copyShare(dto.id),'sp-button sp-quiet'));
    const grid=el('div','sp-grid');grid.append(hero(dto,true,actions,s.cosmetics||[]),metrics(dto,true,s));root.append(grid);
  }
  function load(s){
    if(!same(s)||s.busy)return;
    if(s.loading)return s.pendingLoad;
    const read=++s.read;s.dto=null;s.loading=true;s.error='';ownerRender(s);
    s.pendingLoad=(async()=>{
      try{const data=await request(s.bridge,BASE+'/me');if(canRead(s,read)){if(!valid(data,s.id,true))throw Error('INVALID_RESPONSE');s.dto=data;}}
      catch(e){if(canRead(s,read)){s.error=errorText(e);s.dto=null;}}
      finally{if(canRead(s,read)){s.loading=false;ownerRender(s);}}
    })();
    return s.pendingLoad;
  }
  async function ownerMutation(s,current,notice,submit,method,url,payload,fullName){
    if(!same(s)||!current()||s.busy||submit.disabled)return;
    s.busy=true;submit.disabled=true;notice.textContent='Saqlanmoqda…';++s.read;
    let savedName=false;
    try{
      if(fullName!==undefined){
        const user=await s.bridge.saveDisplayName(fullName);
        if(!same(s))return;
        s.dto={...s.dto,fullName:user.fullName};
        savedName=true;
        if(!current())return;
      }
      if(method){
        const dto=await request(s.bridge,url,method,payload);
        if(!same(s))return;
        if(!valid(dto,s.id,true))throw Error('INVALID_RESPONSE');
        s.dto=dto;
      }
      if(current()){notice.textContent='Saqlandi.';s.bridge.close();s.bridge.toast('Profil yangilandi.');}
    }
    catch(e){if(same(s)&&current())notice.textContent=(savedName?'Ism saqlandi. Qolgan o‘zgarishlar saqlanmadi. ':'')+errorText(e);}
    finally{if(same(s)){s.busy=false;ownerRender(s);}if(current())submit.disabled=false;}
  }
  function edit(s){
    if(!same(s)||!s.dto||s.busy)return;s.bridge.modal('Profilni tahrirlash',(panel,current)=>{
      panel.classList.add('sp-form');const dto=s.dto;
      const name=label(panel,'To‘liq ism','input',str(dto.fullName),{maxLength:100,autocomplete:'name'});
      const bio=label(panel,'Bio','textarea',str(dto.bio),{maxLength:500,rows:3});
      const profession=label(panel,'Kasb','input',str(dto.profession),{maxLength:80});
      const city=label(panel,'Shahar','input',str(dto.city),{maxLength:80});
      const links=label(panel,'Havolalar (har biri yangi qatorda)','textarea',Array.isArray(dto.links)?dto.links.join('\n'):'',{rows:3,maxLength:2048});
      const notice=errors(panel),save=btn('Saqlash',()=>{
        const values=links.value.split(/\n/).map(x=>x.trim()).filter(Boolean);
        if(values.some(v=>!link(v))){notice.textContent='Faqat HTTPS havola kiriting.';return;}
        const payload={};
        for(const [key,value] of Object.entries({bio:bio.value,profession:profession.value,city:city.value}))if(value!==str(dto[key]))payload[key]=value;
        if(JSON.stringify(values)!==JSON.stringify(Array.isArray(dto.links)?dto.links:[]))payload.links=values;
        const fullName=name.value.trim()!==str(s.dto.fullName)?name.value.trim():undefined;
        const changed=Object.keys(payload).length>0;
        if(!changed&&fullName===undefined){notice.textContent='O‘zgarish yo‘q.';return;}
        ownerMutation(s,current,notice,save,changed?'PATCH':null,BASE+'/me',payload,fullName);
      },'sp-button sp-primary');panel.append(save);
    });
  }
  function privacy(s){
    if(!same(s)||!s.dto||s.busy)return;s.bridge.modal('Profil maxfiyligi',(panel,current)=>{
      panel.classList.add('sp-form');panel.append(el('p','sp-muted','Har bir maydonni kim ko‘rishini siz tanlaysiz. Akkaunt xavfsizligi va kontakt ma’lumotlari ochiq profilga kirmaydi.'));
      const currentVisibility=s.dto.visibility||{},inputs={};
      for(const [key,text] of Object.entries(privacyLabels)){if(!audience.some(([v])=>v===currentVisibility[key]))continue;inputs[key]=select(panel,text,audience,currentVisibility[key]);}
      const notice=errors(panel);
      if(!Object.keys(inputs).length){notice.textContent='Maxfiylik sozlamalari tasdiqlanmadi.';return;}
      const save=btn('Saqlash',()=>{const visibility=Object.fromEntries(Object.entries(inputs).filter(([key,input])=>input.value!==currentVisibility[key]).map(([key,input])=>[key,input.value]));if(!Object.keys(visibility).length){notice.textContent='O‘zgarish yo‘q.';return;}ownerMutation(s,current,notice,save,'PATCH',BASE+'/me',{visibility});},'sp-button sp-primary');panel.append(save);
    });
  }
  function status(s){
    if(!same(s)||!s.dto||s.busy)return;s.bridge.modal('Shaxsiy status',(panel,current)=>{
      panel.classList.add('sp-form');const prev=s.dto.status||{};
      const emoji=label(panel,'Emoji','input',str(prev.emoji),{maxLength:16}),text=label(panel,'Status','input',str(prev.text),{maxLength:160});
      const busyLabel=el('label','sp-check');const busy=el('input');busy.type='checkbox';busy.checked=prev.busy===true;busyLabel.append(busy,el('span','','Bandman'));panel.append(busyLabel);
      const expires=select(panel,'Tugash muddati',[[ 'keep','O‘zgarmasin'],['hour','1 soat'],['day','24 soat'],['week','7 kun'],['never','Muddatsiz']],hasStatus(prev)?'keep':'day');
      const who=select(panel,'Kim ko‘radi',audience,audience.some(([key])=>key===prev.audience)?prev.audience:'SELF');
      const notice=errors(panel),save=btn('Saqlash',()=>{
        if(!text.value.trim()&&!emoji.value.trim()&&!busy.checked){notice.textContent='Status matni, emoji yoki bandlikni tanlang; yoki statusni o‘chiring.';return;}
        const duration={hour:36e5,day:864e5,week:6048e5}[expires.value];
        const expiresAt=duration?new Date(Date.now()+duration).toISOString():expires.value==='keep'?prev.expiresAt??null:null;
        ownerMutation(s,current,notice,save,'PUT',BASE+'/me/status',{emoji:emoji.value,text:text.value,busy:busy.checked,expiresAt,audience:who.value});
      },'sp-button sp-primary');
      panel.append(save,btn('Statusni o‘chirish',()=>ownerMutation(s,current,notice,save,'DELETE',BASE+'/me/status'), 'sp-button',!hasStatus(prev)));
    });
  }
  function search(b){
    if(!b.current())return;b.modal('Foydalanuvchini topish',(panel,current)=>{
      panel.classList.add('sp-form');const q=label(panel,'Login yoki ism','input','',{maxLength:100,autocomplete:'off'});
      const result=el('div','sp-search-results'),notice=errors(panel);let seq=0;
      async function run(page=0){if(!current())return;const value=q.value.trim(),read=++seq;result.replaceChildren();notice.textContent='';if(!value){notice.textContent='Login yoki ism kiriting.';return;}
        notice.textContent='Qidirilmoqda…';try{const data=await request(b,BASE+'/search?q='+encodeURIComponent(value)+'&page='+page+'&size=20');if(!current()||read!==seq)return;notice.textContent='';const rows=Array.isArray(data?.content)?data.content:[];
          for(const u of rows){if(u?.id==null)continue;const name=str(u.fullName)||str(u.name)||'Foydalanuvchi';const button=btn(name+(str(u.name)&&name!==u.name?' · @'+u.name:''),()=>visitor(b,u.id),'sp-button sp-search-row');result.append(button);}
          if(!rows.length)notice.textContent='Foydalanuvchi topilmadi.';
          const nav=el('div','sp-actions');if(page>0)nav.append(btn('Oldingi',()=>run(page-1)));if(Number(data?.totalPages)>page+1)nav.append(btn('Keyingi',()=>run(page+1)));if(nav.childElementCount)result.append(nav);
        }catch(e){if(current()&&read===seq)notice.textContent=errorText(e);}}
      const form=btn('Qidirish',()=>run(),'sp-button sp-primary');q.addEventListener('input',()=>{++seq;result.replaceChildren();notice.textContent='';});q.addEventListener('keydown',e=>{if(e.key==='Enter'&&!e.isComposing){e.preventDefault();run();}});panel.append(form,result);
    });
  }
  function visitor(b,id){
    if(!b.current()||!id)return;if(String(id)===String(b.userId)){b.close();b.openOwn();return;}
    b.modal('Foydalanuvchi profili',(panel,current)=>{
      panel.classList.add('sp-root','sp-visitor');let busy=false,read=0,dto=null,badgeRead=0,badges=[];
      const message=errors(panel);message.textContent='Profil yuklanmoqda…';
      const target=el('div','sp-visitor-body');panel.append(target);
      async function loadVisitor(){const seq=++read;++badgeRead;badges=[];target.replaceChildren();message.textContent='Profil yuklanmoqda…';try{const data=await request(b,path(id));if(!current()||seq!==read)return;if(!valid(data,id,false))throw Error('INVALID_RESPONSE');dto=data;message.textContent='';render();void loadPins();}
        catch(e){if(current()&&seq===read){dto=null;message.textContent=errorText(e);target.replaceChildren(btn('Qayta urinish',loadVisitor));}}}
      async function loadPins(){
        const seq=++badgeRead;badges=[];
        if(!current()||!dto)return;
        try{
          const data=await request(b,path(id)+'/achievements');
          if(!current()||seq!==badgeRead||busy||!dto)return;
          if(Array.isArray(data)){
            const used=new Set();
            badges=data.filter(a=>a&&typeof a.code==='string'&&typeof a.name==='string'&&
              Number.isInteger(a.pinnedPosition)&&a.pinnedPosition>=1&&a.pinnedPosition<=3)
              .sort((a,b)=>a.pinnedPosition-b.pinnedPosition)
              .filter(a=>!used.has(a.pinnedPosition)&&used.add(a.pinnedPosition)).slice(0,3);
          }
          render();
        }catch{if(current()&&seq===badgeRead&&dto&&!busy){badges=[];render();}}
      }
      async function mutate(method,url){if(!current()||busy||!dto)return;busy=true;message.textContent='So‘rov bajarilmoqda…';
        ++badgeRead;badges=[];target.querySelector('.sp-public-pins')?.remove();target.querySelectorAll('button').forEach(x=>x.disabled=true);
        try{const next=await request(b,url,method);if(!current())return;if(!valid(next,id,false))throw Error('INVALID_RESPONSE');dto=next;message.textContent='Saqlandi.';}
        catch(e){if(current())message.textContent=errorText(e);}finally{busy=false;if(current()&&dto){render();void loadPins();}}}
      function render(){if(!current()||!dto)return;const a=el('div','sp-actions'),r=dto.relations||{};
        a.append(btn('Xabar yozish',()=>{if(current())b.chat(dto);},'sp-button sp-primary',busy));
        if(typeof r.contact==='boolean')a.append(btn(r.contact?'Kontaktdan chiqarish':'Kontaktga qo‘shish',()=>mutate(r.contact?'DELETE':'PUT',path(id)+'/contact'), 'sp-button',busy));
        if(typeof r.following==='boolean')a.append(btn(r.following?'Kuzatishni bekor qilish':'Kuzatish',()=>mutate(r.following?'DELETE':'PUT',path(id)+'/follow'),'sp-button',busy));
        const friendship={NONE:[['Do‘stlik so‘rovi','request']],OUTGOING:[['So‘rovni bekor qilish','cancel']],INCOMING:[['Qabul qilish','accept'],['Rad etish','decline']],ACCEPTED:[['Do‘stlikni bekor qilish','remove']]}[r.friendship]||[];
        for(const [name,action] of friendship)a.append(btn(name,()=>mutate('POST',path(id)+'/friend-request/'+action),'sp-button',busy));
        if(str(dto.name)&&b.canInvite())a.append(btn('Jamoaga taklif qilish',()=>{if(current())b.invite(dto);},'sp-button',busy));
        a.append(btn('Bloklash',()=>{if(!current()||busy)return;b.confirm('Bu foydalanuvchini bloklaysizmi?',async yes=>{if(!yes||!current()||busy)return;busy=true;target.querySelectorAll('button').forEach(x=>x.disabled=true);try{await request(b,'/api/chat/blocks/'+encodeURIComponent(id),'PUT');if(current()){b.blocked(id);b.close();b.toast('Foydalanuvchi bloklandi.');}}catch(e){if(current())message.textContent=errorText(e);}finally{busy=false;if(current()&&dto)render();}});},'sp-button sp-danger',busy));
        target.replaceChildren(hero(dto,false,a),metrics(dto,false));
        if(badges.length){
          const card=el('section','sp-card sp-activity sp-public-pins'),grid=el('div','sp-pins');
          card.append(el('h2','','Qadalgan yutuqlar'));
          for(const badge of badges)grid.append(add(el('div','sp-pin'),el('span','sp-pin-icon','✦'),el('strong','',badge.name),el('small','',fmtDate(badge.earnedAt))));
          card.append(grid);target.append(card);
        }
      }
      loadVisitor();
    });
  }
  async function openOwnerAction(action,current){
    const s=state;
    if(!same(s))return;
    if(!s.dto)await load(s);
    if(!same(s)||!current())return;
    if(s.dto)action(s);
    else s.bridge.toast(s.error||'Profil hali yuklanmoqda. Qayta urinib ko‘ring.');
  }
  window.ChoySocialProfile={
    mount(host,b){bridge=b;let s=state;if(!s||s.key!==b.key){s=state={key:b.key,id:b.userId,bridge:b,host,dto:null,loading:false,error:'',busy:false,read:0,xp:null,xpRead:0,xpLoading:false,xpBusy:false,xpError:'',cosmetics:[],cosmeticsLoading:false,cosmeticsRead:0};load(s);loadXp(s);loadCosmetics(s);}else{const replace=s.host!==host;s.bridge=b;s.host=host;if(replace)ownerRender(s);}},
    refresh(){if(state&&same(state)){load(state);loadXp(state);loadCosmetics(state);}},
    openVisitor(b,id){visitor(b,id);},
    openEditor(current){return openOwnerAction(edit,current);},
    openPrivacy(current){return openOwnerAction(privacy,current);},
    clear(){state=null;bridge=null;}
  };
})();
