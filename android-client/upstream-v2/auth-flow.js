// Shared by the Mini App, the web client and the first-party-only email landing page.
(() => {
  'use strict';
  const landing = location.pathname === '/auth/verify';
  const fragment = landing ? new URLSearchParams(location.hash.slice(1)) : null;
  if (landing) history.replaceState(null, '', '/auth/verify');

  const routes = new Map([
    ['LOGIN', 'gmail/login'], ['RESET_PASSWORD', 'gmail/reset'], ['REGISTER', 'register/gmail'],
    ['LINK', 'channel/gmail'], ['CHANGE_GMAIL', 'gmail/change'], ['SET_PASSWORD', 'password/setup'],
    ['VERIFY_DEVICE', 'login']
  ]);
  const host = document.createElement('div');
  const root = host.attachShadow({mode: 'open'});
  document.body.append(host);
  root.innerHTML = '<link rel="stylesheet" href="/app/auth-flow.css?v=2"><dialog aria-labelledby="auth-title"></dialog>';
  const dialog = root.querySelector('dialog');
  const telegram = window.Telegram?.WebApp;
  const read = key => { try { return localStorage.getItem(key); } catch { return null; } };
  const remember = (key, value) => { try { localStorage.setItem(key, value); } catch {} };
  let english = read('tc_auth_lang') === 'en';
  let reduced = read('tc_auth_reduced') === '1' || read('tc_anim_disabled') === '1';
  const t = (uz, en) => english ? en : uz;
  const esc = value => String(value ?? '').replaceAll('&', '&amp;').replaceAll('<', '&lt;')
    .replaceAll('>', '&gt;').replaceAll('"', '&quot;').replaceAll("'", '&#39;');
  const number = n => n ? '#' + String(n).padStart(6, '0') : '';
  const validId = id => /^[0-9a-f]{8}-(?:[0-9a-f]{4}-){3}[0-9a-f]{12}$/i.test(id);
  const validProof = proof => /^[A-Za-z0-9_-]{43}$/.test(proof || '');
  const value = id => root.getElementById(id)?.value || '';
  const button = (step, text, cls = 'primary', index = '') =>
    `<button type="button" data-action="auth-flow" data-step="${step}" data-index="${index}" class="${cls}">${text}</button>`;
  const field = (id, label, attrs = '') =>
    `<label class="field-label" for="${id}">${label}</label><input data-auth-field name="${id}" autocapitalize="none" spellcheck="false" class="field" id="${id}" ${attrs}>`;
  const hint = text => `<p class="hint">${text}</p>`;
  const password = () => field('new-password', t('Yangi parol','New password'), 'type="password" autocomplete="new-password"')
    + button('reveal', t('Parolni ko‘rsatish','Show password'), 'text-button')
    + hint(t('Kamida 8 ta belgi, bitta bosh harf va bitta raqam.','At least 8 characters, one uppercase letter and one digit.'));
  const loginName = () => field('name', t('Foydalanuvchi nomi','Username'), 'autocomplete="username" maxlength="255"');
  const title = (heading, lead, content) => `<h2 id="auth-title" tabindex="-1">${heading}</h2><p class="lead">${lead}</p>${content}`;
  let state = {}, busy = false, timer, relay;
  const protectedFlow = () => ['LINK','CHANGE_GMAIL','SET_PASSWORD'].includes(state.purpose);

  function insets() {
    for (const side of ['top','right','bottom','left']) {
      const pixels = (telegram?.safeAreaInset?.[side] || 0) + (telegram?.contentSafeAreaInset?.[side] || 0);
      host.style.setProperty('--tg-' + side, pixels + 'px');
      document.getElementById('login-view')?.style.setProperty('--inset-' + side, pixels + 'px');
    }
  }
  insets();
  telegram?.onEvent?.('safeAreaChanged', insets);
  telegram?.onEvent?.('contentSafeAreaChanged', insets);

  function show(screen, data = {}) {
    clearInterval(timer);
    Object.assign(state, data, {screen});
    dialog.lang = t('uz','en');
    dialog.classList.toggle('entry-flow', landing || Boolean(state.scoped) || state.telegram
      || document.getElementById('login-view')?.style.display !== 'none');
    dialog.classList.toggle('reduced', reduced);
    dialog.innerHTML = `<header><div class="brand">Choylashamiz</div>
      <div class="header-right">${button('motion', t('Harakatni kamaytirish','Reduce motion'), '')}</div></header>
      <main><aside><div class="aside-inner">
        <div class="seal" aria-hidden="true"><div>CH<br><span>✦</span></div></div>
        <h1>${t('Yaxshi ishlar <br><em>suhbatdan</em> <br>boshlanadi.', 'Good things <br>start with <br><em>a conversation.</em>')}</h1>
        <p class="aside-copy">${t('Jamoangiz, rejalaringiz va navbatdagi katta g‘oyangiz uchun bir joy.', 'One place for your team, your plans and your next big idea.')}</p>
        <div class="aside-footer">CHOYLASHAMIZ <span>—</span> ${t('XUSH KELIBSIZ','WELCOME')}</div></div></aside>
        <section class="workspace"><nav>${button('close',t('← Orqaga','← Back'),'')}${button('language',t('UZ / EN','EN / UZ'),'')}</nav>
        <div class="view">${content()}<div id="notice" role="alert" hidden></div></div><footer></footer></section></main>`;
    root.querySelector('[data-step=motion]').setAttribute('aria-pressed', String(reduced));
    if (!dialog.open) {
      insets();
      if (telegram?.initData) telegram.MainButton?.hide();
      dialog.showModal();
    }
    dialog.scrollTop = 0;
    if (screen === 'code') root.querySelector('[data-step=verify]').before(root.getElementById('notice'));
    if (root.getElementById('invite')) {
      root.getElementById('invite').value = document.getElementById('register-invite-token')?.value || '';
      root.getElementById('name').value = document.getElementById('login-username')?.value || '';
    }
    root.getElementById('auth-title').focus({preventScroll:true});
    if (screen === 'code') root.getElementById('code').focus();
    const fields = [...root.querySelectorAll('input')];
    fields.forEach((field, i) => { field.enterKeyHint = i === fields.length-1 ? 'go' : 'next'; });
    if (screen === 'start' && !state.gmail && state.purpose === 'RESET_PASSWORD') {
      const name = document.getElementById('login-username')?.value.trim();
      if (/@gmail\.com$/i.test(name || '')) root.getElementById('gmail').value = name;
    }
    if (screen === 'start' && state.gmail) root.getElementById('gmail').value = state.gmail;
    if ((screen === 'sent' || screen === 'code') && state.retry) countdown();
  }

  function content() {
    const {screen, purpose, channels = [], method, gmail, accounts, channel} = state;
    const verify = t('Tasdiqlash','Verify');
    const code = t('Kod yuborish','Send code');
    const link = t('Havola yuborish','Send link');
    const next = t('Davom etish','Continue');
    const setup = t('Foydalanuvchi nomi va parolni o‘rnating','Set your username and password');
    const headings = {
      LOGIN:t('Gmail orqali kirish','Sign in with Gmail'), RESET_PASSWORD:t('Parolni tiklash','Reset password'),
      REGISTER:t('Gmail orqali ro‘yxatdan o‘tish','Register with Gmail'), LINK:t('Gmail ulash','Link Gmail'),
      CHANGE_GMAIL:t('Gmailni almashtirish','Change Gmail'), SET_PASSWORD:setup,
      VERIFY_DEVICE:t('Kirishni tasdiqlang','Confirm sign-in')
    };
    const mailTime = t('Gmail kodi va havolasi 10 daqiqa amal qiladi.','Gmail codes and links are valid for 10 minutes.');
    const again = hint(button('resend', t('Qayta yuborish','Resend'), 'text-button'));
    switch (screen) {
      case 'start':
        return title(headings[purpose], mailTime,
          field('gmail', purpose === 'CHANGE_GMAIL' ? t('Yangi Gmail','New Gmail') : 'Gmail', 'type="email" autocomplete="email" maxlength="255"')
          + (purpose === 'CHANGE_GMAIL' ? field('current',t('Joriy parol','Current password'),'type="password" autocomplete="current-password"') : '')
          + button('sendCode',code) + button('sendLink',link,'secondary')
          + (state.scoped ? button('telegramLink', t('Telegram ulash','Link Telegram'),'secondary') : ''));
      case 'method':
        return title(headings[purpose], channels.includes('GMAIL') ? mailTime : t('Telegram kodi 5 daqiqa amal qiladi.','Telegram codes are valid for 5 minutes.'),
          (channels.includes('GMAIL') ? button('sendCode','Gmail · '+code) + button('sendLink','Gmail · '+link,'secondary') : '')
          + (channels.includes('TELEGRAM') ? button('telegramCode','Telegram · '+code, channels.includes('GMAIL') ? 'secondary' : 'primary') : ''));
      case 'sent':
        return title(t('Pochtangizni tekshiring','Check your email'),
          t('Xat yuborish navbatiga qo‘yildi. Kelgach havolani shu brauzerda oching yoki quyida kiriting. Spam jildini ham tekshiring. Havola 10 daqiqa amal qiladi.',
            'Your email is queued. When it arrives, open the link in this browser or paste it below. Check spam as well. The link is valid for 10 minutes.'),
          field('paste',t('Tasdiqlash havolasi','Verification link'),'type="url" autocomplete="off"') + button('paste',next) + again);
      case 'code':
      case 'link': {
        const isCode = method === 'CODE';
        const tg = channel === 'TELEGRAM';
        const target = gmail ? '<strong>'+esc(gmail)+'</strong>' : tg ? 'Telegram' : 'Gmail';
        const extra = purpose === 'REGISTER' ? loginName()+password()+field('invite',t('Taklif havolasi yoki kodi (ixtiyoriy)','Invitation code (optional)'))
          : purpose === 'SET_PASSWORD' ? password() : '';
        return title(tg ? headings[purpose] : t('Pochtangizni tasdiqlang','Verify your email'),
          isCode ? (tg ? t('Telegram orqali yuborish so‘rovi qabul qilindi. Kod kelgach, 6 xonali kodni kiriting.', 'The Telegram delivery request was accepted. Enter the 6-digit code when it arrives.')
            : t(target+(gmail ? ' manziliga' : ' orqali')+' kod yuborish navbatiga qo‘yildi. Xat kelgach, 6 xonali kodni kiriting. Spam jildini ham tekshiring.', 'The code for '+target+' is queued. Enter the 6-digit code when it arrives. Check spam as well.'))
            : headings[purpose]+'. '+t('Havola 10 daqiqa amal qiladi.', 'This link is valid for 10 minutes.'),
          (isCode ? `<label class="field-label" for="code">${t('Tasdiqlash kodi','Verification code')}</label><input data-auth-field id="code" name="code" enterkeyhint="done" class="code" inputmode="numeric" autocomplete="one-time-code" maxlength="6" placeholder="• • • • • •" aria-describedby="code-hint"><p class="hint" id="code-hint">${tg ? t('Kod 5 daqiqa amal qiladi.','The code is valid for 5 minutes.') : t('Kod 10 daqiqa amal qiladi.','The code is valid for 10 minutes.')}</p>` : '')
          + extra + button('verify', verify) + (isCode ? hint(t('Kod kelmadimi? ','Didn’t receive a code? ')+button('resend',t('Qayta yuborish','Resend'),'text-button')) : ''));
      }
      case 'accounts':
        return title(t('Akkauntni tanlang','Choose an account'), state.telegram ?
          t('Telegram’ga bog‘langan akkauntni tanlang.','Choose an account connected to Telegram.') :
          t('Tasdiqlangan pochtaga bog‘langan akkauntlardan birini tanlang.','Choose an account connected to the verified email.'),
          accounts.map((a,i) => button('choose',`<span class="avatar">${esc(Array.from(a.name)[0])}</span><span class="details"><strong>${esc(a.name)}</strong><small>${t('Akkaunt','Account')} ${number(a.accountNumber)}</small></span><span>→</span>`,'account',i)).join('')
          + hint(accounts.length ? t('Tanlov 5 daqiqa amal qiladi.','Your selection is valid for 5 minutes.') : t('Bog‘langan faol akkaunt topilmadi.','No active account is linked.')));
      case 'password':
        return title(headings[purpose],esc(state.selected.name),password()+button('complete',next));
      case 'profile':
        return title(t('Profilingizni to‘ldiring','Complete your profile'),setup+'. '+t('Buni keyin ham qilishingiz mumkin.','You can do this later.'),
          button('setup', t('Profilga o‘tish','Go to profile')) + button('close',t('Keyinroq','Maybe later'),'secondary'));
      case 'username':
        return title(setup,t('Avval login nomini saqlang.','Save your username first.'),loginName()+button('saveName',next));
      case 'devices': return devices();
      case 'settings':
        return title(t('Akkaunt xavfsizligi','Account security'),t('Tasdiqlash usullari va qurilmalar','Verification methods and devices'),
          button('devices',t('Faol qurilmalar','Active devices'))
          + button(channels.includes('GMAIL') ? 'change':'bind', headings[channels.includes('GMAIL') ? 'CHANGE_GMAIL':'LINK'],'secondary')
          + (state.needsSetup ? button('setup',setup,'secondary') : '')
          + (channels.length ? button('toggle',state.enabled ? t('2FA’ni o‘chirish','Disable 2FA') : t('2FA’ni yoqish','Enable 2FA'),'secondary') : ''));
      case 'bot':
        return title(t('Telegram ulash','Link Telegram'),t('Botda tasdiqlang va qayta kiring.','Confirm in the bot and sign in again.'),
          state.botLink ? `<a class="primary" href="${esc(state.botLink)}" target="_blank" rel="noopener">Telegram</a>` : esc(state.botToken));
      case 'success':
        return title(t('Hammasi tayyor!','You’re all set!'),state.relogin ? t('Tasdiqlash yakunlandi. Qayta kiring.','Verification is complete. Sign in again.') :
          t('Tasdiqlash muvaffaqiyatli yakunlandi. Ishlaringizni davom ettirishingiz mumkin.','Verification is complete. You can continue to your workspace.'),
          '<div class="check" aria-hidden="true">✓</div><hr class="divider">'+button('close',next));
      default:
        return title(screen === 'used' ? t('Havola ishlatilgan','This link has already been used') :
          screen === 'expired' ? t('Havola muddati tugagan','This link has expired') : t('Havola yaroqsiz','Invalid link'),
          t('Yangi tasdiqlash havolasini so‘rang. Uni so‘rovni boshlagan brauzerda oching.','Request a new link and open it in the browser where you started verification.'),
          button('restart',t('Yangi havola so‘rash','Request a new link')));
    }
  }

  function devices() {
    const unknown = t('Noma’lum','Unknown');
    const display = s => !s || s === 'Noma’lum' ? unknown : esc(s)
      .replace(/^Qurilma/, t('Qurilma','Device')).replace(/^Telefon/, t('Telefon','Phone')).replace('Noma’lum', unknown);
    const time = new Intl.DateTimeFormat(t('uz-UZ','en-GB'), {timeZone:'Asia/Tashkent', dateStyle:'medium', timeStyle:'short'});
    return title(t('Faol qurilmalar','Active devices'),t('Akkauntingizga kirilgan qurilmalarni ko‘rib chiqing.','Review the devices signed in to your account.'),
      state.sessions.map((s,i) => {
        const date = new Date(s.lastActiveAt.endsWith('Z') ? s.lastActiveAt : s.lastActiveAt+'Z');
        const device = display(s.deviceName?.split(' · ')[0]);
        return `<div class="device"><span class="avatar">${device[0]}</span>
          <span class="details"><strong>${display(s.browser)} · ${display(s.os)}</strong>
          <small>${device} · ${display(s.location)} · ${isNaN(date) ? unknown : time.format(date)}</small></span>
          ${s.current ? '<span class="tag">'+t('Shu qurilma','This device')+'</span>' : button('end', t('Tugatish','End session'),'text-button',i)}</div>`;
      }).join('') + (state.more ? button('more',t('Yana ko‘rish','Show more'),'secondary') : '')
      + (state.sessions.some(s => !s.current) ? button('others',t('Boshqa sessiyalarni tugatish','End other sessions'),'secondary') : ''));
  }

  root.addEventListener('input', event => {
    if (event.target.matches('[data-auth-field]')) root.getElementById('notice').hidden = true;
  });
  function notice(text) {
    const el = root.getElementById('notice');
    el.hidden = false;
    el.className = 'notice';
    el.textContent = text;
    el.scrollIntoView({block:'nearest'});
  }

  async function request(path, body, method = 'POST', auth = false) {
    const headers = {'Accept-Language': t('uz','en')};
    if (body) headers['Content-Type'] = 'application/json';
    if (auth) {
      let bearer = state.scoped || (landing ? await browserSession.resume() : token);
      if (!landing && !state.scoped && bearer && isTokenExpiredOrNear(bearer)) {
        bearer = await refreshAuthToken();
      }
      if (!bearer) throw {status:401};
      headers.Authorization = 'Bearer '+bearer;
    }
    const controller = new AbortController();
    const timeout = setTimeout(() => controller.abort(), 45000);
    try {
      const res = await fetch(path.startsWith('/') ? path : '/api/v2/auth/'+path, {
        signal:controller.signal,
        method, headers, credentials:'same-origin', cache:'no-store', body:body ? JSON.stringify(body) : undefined
      });
      const json = await res.json().catch(() => null);
      if (!res.ok || !json || json.success === false) {
        throw {status:res.status, code:json?.errorCode, wait:Number(json?.retryAfterSeconds || res.headers.get('Retry-After'))};
      }
      return json.data;
    } finally {
      clearTimeout(timeout);
    }
  }

  function requestError(error) {
    if (error.status === 429) {
      const seconds = Math.ceil(error.wait);
      return seconds > 0 && Number.isFinite(seconds)
        ? t('Urinishlar ko‘p. '+seconds+' soniyadan keyin qayta urinib ko‘ring.', 'Try again in '+seconds+' seconds.')
        : t('Urinishlar ko‘p. Birozdan keyin qayta urinib ko‘ring.', 'Too many attempts. Try again later.');
    }
    if (error.name === 'AbortError') return t('Javob kechikdi. Qayta urinib ko‘ring.', 'Request timed out. Try again.');
    if (error.name === 'TypeError') return t('Ulanib bo‘lmadi. Internetni tekshiring.', 'Check your connection and try again.');
    return t('So‘rov bajarilmadi. Qayta urinib ko‘ring.', 'Request failed. Please try again.');
  }

  // Registration accepts the raw token only. Never fetch a pasted URL.
  async function checkInvite(raw) {
    let code = raw.trim();
    if (!code) return undefined;
    if (/^https?:/i.test(code)) {
      try { code = new URL(code).pathname.match(/^\/invite\/([\w-]+)\/?$/)?.[1] || ''; }
      catch { code = ''; }
    }
    if (!/^[A-Za-z0-9_-]{43}$/.test(code)) throw {invalidInvite:true};
    try {
      const preview = await request('/api/invitations/'+code, null, 'GET');
      if (preview?.expired !== false) throw {invalidInvite:true};
      return code;
    } catch (error) {
      if ([400,404,410].includes(error.status)) throw {invalidInvite:true};
      throw error;
    }
  }

  function start(purpose, data = {}) {
    state = {purpose,...data};
    show(['VERIFY_DEVICE','SET_PASSWORD'].includes(purpose) ? 'method' : 'start');
  }

  async function accept(result) {
    if (result.nextAction === 'VERIFY_DEVICE' && validId(result.flowId) && result.channels?.length) {
      start('VERIFY_DEVICE',{flowId:result.flowId,channels:result.channels});
    } else if (result.nextAction === 'VERIFY_CHANNEL' && result.verificationToken) {
      start('LINK',{scoped:result.verificationToken});
    } else if (result.accounts) {
      state = {telegram:true, flowId:result.flowId, accounts:result.accounts};
      show('accounts');
    } else {
      if (result.nextAction) throw new Error('AUTH');
      const session = result.session || result;
      if (!session.token || !session.refreshToken) throw new Error('AUTH');
      const access = await browserSession.save(session);
      if (window.onAdminSession) {
        dialog.close();
        return window.onAdminSession(access);
      }
      success(false,true);
    }
  }

  function success(relogin = false, reload = false) {
    relay?.close();
    state = {relogin,reload};
    show('success');
  }

  async function send(method, channel) {
    const {purpose, flowId} = state;
    const device = purpose === 'VERIFY_DEVICE';
    const address = !device && purpose !== 'SET_PASSWORD';
    const gmail = address ? (state.screen === 'start' ? value('gmail').trim() : state.gmail) : null;
    if (address && !/^[^@\s]+@gmail\.com$/i.test(gmail || '')) return notice(t('Gmail manzilini kiriting.','Enter your Gmail address.'));
    const payload = address ? {gmail,method,flowId} : {channel,method};
    if (purpose === 'CHANGE_GMAIL') {
      payload.currentPassword = value('current');
      if (!payload.currentPassword) {
        if (state.screen !== 'start') {
          show('start');
          root.getElementById('gmail').value = gmail;
        }
        return notice(t('Joriy parolni kiriting.','Enter your current password.'));
      }
    }
    if (purpose === 'SET_PASSWORD') payload.flowId = flowId;
    const path = routes.get(purpose)+(device ? '/'+flowId+'/send' : '');
    const draft = purpose === 'REGISTER' && root.getElementById('name')
      ? {name:value('name'), invite:value('invite')} : null;
    const sent = await request(path,payload,'POST',protectedFlow());
    if (!validId(sent?.flowId)) throw new Error('AUTH');
    const cooldown = channel === 'TELEGRAM' ? 60000 : 180000;
    show(method === 'LINK' ? 'sent':'code',{gmail,channel,method,flowId:sent.flowId,retry:Date.now()+cooldown});
    if (draft && root.getElementById('name')) root.getElementById('name').value = draft.name;
    if (draft && root.getElementById('invite')) root.getElementById('invite').value = draft.invite;
    // The restricted channel bearer stays in the initiating tab.
    if (state.scoped && method === 'LINK' && window.BroadcastChannel) {
      relay?.close();
      relay = new BroadcastChannel('auth-'+sent.flowId);
      relay.onmessage = event => {
        if (state.screen === 'sent' && state.flowId === sent.flowId && validProof(event.data)) {
          show('link',{proof:event.data});
        }
      };
    }
  }

  function countdown() {
    clearInterval(timer);
    const button = root.querySelector('[data-step=resend]');
    if (!button) return;
    const update = () => {
      const left = Math.max(0, Math.ceil((state.retry-Date.now())/1000));
      const time = [Math.floor(left/60), left%60].map(n => String(n).padStart(2,'0')).join(':');
      button.disabled = left > 0;
      button.textContent = t('Qayta yuborish','Resend') + (left ? ' ('+time+')' : '');
      if (!left) clearInterval(timer);
    };
    timer = setInterval(update,1000);
    update();
  }

  function openLink(params) {
    const purpose = params.get('purpose'), flowId = params.get('flow'), proof = params.get('proof');
    if (!routes.has(purpose) || !validId(flowId) || !validProof(proof)
        || (!landing && (flowId !== state.flowId || purpose !== state.purpose))) return show('invalid');
    show('link',{purpose,flowId,proof,method:'LINK'});
  }

  function passwordChecks(str) {
    return {
      length: Array.from(str).length >= 8,
      upper: /\p{Lu}/u.test(str),
      digit: /\p{Nd}/u.test(str),
      bytes: new TextEncoder().encode(str).length <= 72
    };
  }

  function validNewPassword(str) {
    return Object.values(passwordChecks(str)).every(Boolean);
  }

  function validPassword(str) {
    if (validNewPassword(str)) return true;
    notice(t('Parolni tekshiring. Eng ko‘pi 72 bayt.','Check the password requirements. Maximum 72 bytes.'));
    return false;
  }

  async function verify() {
    const {purpose,flowId,method} = state;
    const proof = method === 'CODE' ? value('code') : state.proof;
    if (method === 'CODE' && !/^\d{6}$/.test(proof)) return notice(t('6 xonali kodni kiriting.','Enter a 6-digit code.'));
    if (landing && purpose === 'LINK' && !state.scoped && !browserSession.available()) {
      if (window.BroadcastChannel) {
        relay?.close();
        relay = new BroadcastChannel('auth-'+flowId);
        relay.postMessage(proof);
      }
      return notice(t('Tasdiqlashni boshlagan oynaga qayting. Kerak bo‘lsa, havolani o‘sha yerga nusxalang.',
        'Return to the original tab to confirm. If needed, paste the link there.'));
    }
    const payload = {proof};
    if (purpose === 'REGISTER' || purpose === 'SET_PASSWORD') {
      const password = value('new-password');
      if (!validPassword(password)) return;
      if (purpose === 'SET_PASSWORD') payload.newPassword = password;
      else {
        const name = value('name').trim();
        if (!name) return notice(t('Login nomini kiriting.','Enter a username.'));
        payload.account = {name,password,inviteToken:await checkInvite(value('invite'))};
      }
    }
    const result = await request(routes.get(purpose)+'/'+flowId+'/verify',payload,'POST',protectedFlow());
    state.proof = null;
    if (result?.accounts) return show('accounts',{accounts:result.accounts});
    if (result?.token || result?.session || result?.nextAction) return accept(result);
    if (['LOGIN','REGISTER','RESET_PASSWORD','VERIFY_DEVICE'].includes(purpose)) throw new Error('AUTH');
    if (purpose === 'CHANGE_GMAIL') {
      await browserSession.logout();
    }
    success(Boolean(state.scoped) || purpose === 'CHANGE_GMAIL',true);
  }

  async function complete(selected) {
    const {purpose,flowId,telegram} = state;
    const path = telegram ? 'telegram/select-login' : routes.get(purpose)+'/'+flowId+'/complete';
    const payload = telegram ? {flowId,userId:selected.id} : {userId:selected.userId,selectionToken:selected.selectionToken};
    if (purpose === 'RESET_PASSWORD') {
      payload.newPassword = value('new-password');
      if (!validPassword(payload.newPassword)) return;
    }
    const result = await request(path,payload);
    if (purpose === 'RESET_PASSWORD') return success(true,true);
    await accept(result);
  }

  async function list(page = 0) {
    const rows = await request('sessions?page='+page+'&size=50',null,'GET',true);
    const sessions = page ? state.sessions.concat(rows) : rows;
    show('devices',{sessions,more:rows.length === 50,page});
  }

  function close() {
    if (landing || state.reload) return location.replace('/app/');
    dialog.close();
    dialog.replaceChildren();
    relay?.close();
    clearInterval(timer);
    state = {};
    if (telegram?.initData && document.getElementById('login-view')?.style.display !== 'none') telegram.MainButton?.show();
  }
  dialog.addEventListener('cancel', event => { event.preventDefault(); if (!busy) close(); });

  async function perform(step, index) {
    switch (step) {
      case 'reveal': {
        const input = root.getElementById('new-password');
        const visible = input.type === 'password';
        input.type = visible ? 'text' : 'password';
        root.querySelector('[data-step=reveal]').textContent = visible
          ? t('Parolni yashirish','Hide password') : t('Parolni ko‘rsatish','Show password');
        return;
      }
      case 'close': return close();
      case 'motion':
        reduced = !reduced;
        remember('tc_auth_reduced',reduced ? '1':'0');
        dialog.classList.toggle('reduced', reduced);
        root.querySelector('[data-step=motion]').setAttribute('aria-pressed',String(reduced));
        return;
      case 'language': {
        const fields = [...root.querySelectorAll('input')].map(el => [el.id,el.value]);
        english = !english;
        remember('tc_auth_lang',t('uz','en'));

        show(state.screen);
        fields.forEach(([id,v]) => { root.getElementById(id).value = v; });
        return;
      }
      case 'gmail': return start(authMode === 'register' ? 'REGISTER':'LOGIN');
      case 'reset': return start('RESET_PASSWORD');
      case 'bind': return start('LINK');
      case 'change': return state.needsSetup ? perform('setup') : start('CHANGE_GMAIL');
      case 'restart':
        if (['LOGIN','RESET_PASSWORD','REGISTER'].includes(state.purpose)) return start(state.purpose);
        return location.replace('/app/');
      case 'sendCode': return send('CODE','GMAIL');
      case 'sendLink': return send('LINK','GMAIL');
      case 'telegramCode': return send('CODE','TELEGRAM');
      case 'resend': if (Date.now() >= state.retry) return send(state.method,state.channel); return;
      case 'paste': {
        let url;
        try { url = new URL(value('paste')); } catch {}
        if (url?.origin !== location.origin || url.pathname !== '/auth/verify') return notice(t('Havolani tekshiring.','Check the link.'));
        return openLink(new URLSearchParams(url.hash.slice(1)));
      }
      case 'verify': return verify();
      case 'choose': {
        const selected = state.accounts[index];
        return state.purpose === 'RESET_PASSWORD' ? show('password',{selected}) : complete(selected);
      }
      case 'complete': return complete(state.selected);
      case 'devices': return list();
      case 'more': return list(state.page+1);
      case 'others':
      case 'end':
        await request('sessions/'+(step === 'others' ? 'others' : encodeURIComponent(state.sessions[index].id)),null,'DELETE',true);
        return list();
      case 'settings':
        state = {needsSetup:currentUser.credentialsConfigured === false};
        show('settings',await request('2fa',null,'GET',true));
        return;
      case 'toggle':
        return show('settings',await request('2fa',{enabled:!state.enabled},'PUT',true));
      case 'setup':
        show('username');
        if (!/^tg_[a-f0-9]{20}$/.test(currentUser.name)) root.getElementById('name').value = currentUser.name;
        return;
      case 'saveName': {
        const name = value('name').trim();
        if (name.length < 3) return notice(t('Login kamida 3 ta belgidan iborat bo‘lsin.','Enter at least 3 characters.'));
        const settings = await request('2fa',null,'GET',true);
        const epoch=sessionEpoch;
        const updated=await request('/api/users/me',{name},'PATCH',true);
        if(!window.applyProfileUsernameChange(updated,epoch))throw {status:409};
        return start('SET_PASSWORD',{channels:settings.channels});
      }
      case 'telegramLink': {
        if (telegram?.initData) {
          await request('channel/telegram/mini-app',{initData:telegram.initData},'POST',true);
          return success(true,true);
        }
        const bot = await request('channel/telegram/bot',null,'POST',true);
        show('bot',{botLink:bot.link?.startsWith('https://t.me/') ? bot.link:null, botToken:bot.token});
        return;
      }
    }
  }

  async function action(step,index) {
    if (busy) return;
    if (step === 'submit') {
      const fields = [...root.querySelectorAll('input')];
      const next = fields[fields.indexOf(root.activeElement)+1];
      if (next) return next.focus();
    }
    if (step === 'submit') step = ({start:'sendCode',code:'verify',link:'verify',sent:'paste',password:'complete',username:'saveName'})[state.screen];
    busy = true;
    const old = root.getElementById('notice');
    if (old && !['reveal','motion'].includes(step)) old.hidden = true;
    dialog.setAttribute('aria-busy','true');
    const waiting = ['sendCode','sendLink','telegramCode','verify','complete','paste'].includes(step);
    const active = waiting ? root.querySelector('[data-step="'+step+'"]') : null;
    const original = active?.textContent;
    if (active) {
      active.textContent = t('Kuting…','Please wait…');
    }
    const fields = [...root.querySelectorAll('input')];
    fields.forEach(field => { field.readOnly = true; });
    try {
      await perform(step,index);
    } catch (error) {
      const expired = error.code === 'AUTH_PROOF_EXPIRED';
      const used = error.code === 'AUTH_PROOF_USED';
      if (step === 'verify' && state.method === 'LINK' && error.status === 400 && !error.invalidInvite) {
        return show(used ? 'used' : expired ? 'expired':'invalid');
      }
      let message = requestError(error);
      if (error.invalidInvite) message = t('Taklifnoma yaroqsiz yoki muddati tugagan. Yangi havola so‘rang.', 'Check your invitation or request a new one.');
      else if (error.status === 401 || error.status === 403) message = t('Qayta kiring yoki avvalgi brauzerga qayting.','Sign in again or return to the original browser.');
      else if (error.status === 409) message = t('Bu login yoki Gmail band.','That username or Gmail is unavailable.');
      else if (error.status === 400 && step === 'verify') message = expired ? t('Kod muddati tugadi. Yangi kod so‘rang.','This code has expired. Request a new one.')
        : used ? t('Kod ishlatilgan.','This code has already been used.') : t('Kod noto‘g‘ri. Tekshirib, qayta kiriting.','That code is incorrect. Check it and try again.');
      else if (error.status === 400 && ['complete','choose'].includes(step)) message = t('Tanlov yaroqsiz. Qayta kiring.','Selection expired. Sign in again.');
      else if (error.status === 400) message = t('Kiritilgan ma’lumotlarni tekshiring.','Check the details you entered.');
      if (dialog.open) notice(message);
      else window.showErrorNotification?.(message);
    } finally {
      if (active?.isConnected) active.textContent = original;
      fields.forEach(field => { field.readOnly = false; });
      busy = false;
      dialog.removeAttribute('aria-busy');
    }
  }

  window.authFlow = {action,accept,number,t,request,requestError,passwordChecks,validNewPassword,checkInvite,open:() => dialog.open,remind() {
    if (!dialog.open) { state = {}; show('profile'); }
  }};
  if (landing) {
    openLink(fragment);
    // Opening another email on the same page may only change the fragment.
    window.addEventListener('hashchange', () => {
      if (!location.hash) return;
      const params = new URLSearchParams(location.hash.slice(1));
      history.replaceState(null, '', '/auth/verify');
      state = {};
      openLink(params);
    });
  }
})();
