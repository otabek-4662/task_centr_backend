# CHOYLASHAMIZ interfeys auditi tuzatishlari

> Ishni quyidagi tartibda bajarish. Har bosqich foydalanuvchi oqimidan olingan regressiya bilan boshlanadi.

**Maqsad.** RC.3 auditida tasdiqlangan yettita interfeys muammosini veb, Mini App va Android uchun tuzatish.

**Arxitektura.** Umumiy o‘zgarishlar Spring Boot ichidagi `static/app` fayllariga tushadi. Android V2 shu fayllarning hash bilan tekshirilgan nusxasidan quriladi. Dizayn va API uchun mavjud komponentlar ishlatiladi.

**Asos.** 2026-12-29 sanasidagi `CHOYLASHAMIZ-interfeys-va-mavzular-auditi.md`.

## Ish tartibi

1. **Dialog fokusi.** Doskadan tafsilotni ochish, `Tab` va `Shift+Tab` aylanishi, `Escape`, brauzer Orqaga, dialog ichidagi keyingi dialog va ochuvchi element o‘chirilishi sinovlari. `index.html`, `app.js` va kerak bo‘lsa `ui-bind.js`da dialogning bitta ochish/yopish sikli, inert fon va fokusni qaytarish.
2. **Kontrast.** Pixel 2000 va Sakura Dusk’ning ikkala rejimida Muloqot ikonlari kamida 3:1. Pixel Profil qidiruvi, Dark/Gold faol qurilmalari va Oq minimal matn namunalari kamida 4.5:1. `style.css` va `profile-social.css`da har bir boshqaruv uchun rang va fon juftligini moslash.
3. **Tor ekran va bosish maydonlari.** 320 px’da ECLIPSE tanlagichida «Jamoa» ko‘rinsin, Analitika ichida kutilmagan gorizontal siljish bo‘lmasin. Doska qidiruvi va tez kiritish, chat muallifi, tahrir va asosiy mobil amallarda 48 px. Past viewport va 768–1440 px chegaralarini tekshirish.
4. **Bildirishnomalar.** Mavzu xabari mobil navigatsiya va kiritish qatoriga, kichik chat ekranida composer’ga tegmasin. Safe-area hisobga olinsin. Bo‘sh va hammasi o‘qilgan ro‘yxatda «Barchasini o‘qilgan qilish» chiqmasin. O‘qilmagan element bo‘lsa ishlasin.
5. **Veb va Android tekshiruvi.** Tahrirlangan embedded resurslarning URL versiyalarini yangilash, Android pinlarini aniq veb commitiga moslash. Playwright’da qizil–yashil regressiya, Android JS, TypeScript va QA/reliz asset build. Mini App uchun sintetik Telegram ko‘prigi. Natijalar va lokal holatni qayd etish.

## Ko‘rib chiqish

- Dialog ochiq paytda workspace o‘zgarsa yoki sessiya tugasa, keyingi sahifaning fokusi tiklansin.
- Tahrir yoki ichki dialogga o‘tish bir xil boshlang‘ich fokus va bitta brauzer tarix yozuvini ishlatsin.
- Sakura Dusk ohangi global mavzudan mustaqil ishlasin.
- Tor ekranda uzun nomlar, safe-area va klaviatura uchun joy saqlansin.
- API, RC.3 imzosi, mavzular va dizayn kompozitsiyasida funksional o‘zgarishlar kiritilmasin.
