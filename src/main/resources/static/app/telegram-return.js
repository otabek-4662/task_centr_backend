'use strict';
(() => {
    const status = document.getElementById('return-status');
    const title = document.getElementById('return-title');
    const primary = document.getElementById('return-app');
    const alternate = document.getElementById('return-alternate');
    const hasQuery = Boolean(location.search);
    const match = /^#code=([A-Za-z0-9_-]{42}[AEIMQUYcgkosw048])$/.exec(location.hash);
    // No query parameters, external destinations, local storage or secret logging.
    history.replaceState(null, '', location.pathname);
    if (!match || hasQuery) {
        status.textContent = 'Tasdiqlash havolasi yaroqsiz yoki tugagan. Choylashamiz ilovasidan qayta kiring.';
        return;
    }
    const code = match[1];
    primary.href = 'intent://telegram?code=' + code + '#Intent;scheme=choylashamiz;package=uz.choylashamiz.app;end';
    alternate.href = 'choylashamiz://telegram?code=' + code;
    title.textContent = 'Telegram tasdiqlandi';
    status.textContent = 'Ilovaga qaytish tugmasini hoziroq bosing. Agar birinchi tugma ochilmasa, ikkinchisini sinang. Kod 60 soniya amal qiladi.';
    primary.hidden = false;
    alternate.hidden = false;
})();
