# CHOYLASHAMIZ auditini tuzatish rejasi va natijalar

Boshlang‘ich versiya `master@02e0c0bcae1d693c6ff87ec6e25d20242102a964`. Ish doirasi backend, unga kiritilgan `/app/` va `/admin`. Alohida frontend repozitoriysi o‘zgarmadi.

## 1. Suhbat, fayllar va ruxsatlar

| Audit | Amalga oshirilgan o‘zgarish | Tekshiruv |
| --- | --- | --- |
| F-01 | Reply yozilganda va javobni DTOga joylashda suhbat turi va shaxsiy suhbat ishtirokchilari tekshiriladi. | Public va direct ajratildi. Bir juftlik ichida teskari yo‘nalish saqlanadi. |
| F-02, F-32 | WebSocket xabar yetkazishdan oldin workspace egasi yoki amaldagi a’zoni bazadan tekshiradi. Originlar aniq ro‘yxatdan olinadi. | Bir subscription davomida a’zolik bekor qilinishi va sessiya tugashi, lokal STOMP ulanishi. |
| F-07 | Chat fayli va kichik rasmi yuklagan foydalanuvchiga bog‘lanadi. Biriktirish bir marta, server saqlagan metadata asosida bajariladi. Shaxsiy faylni faqat tomonlar oladi. | PostgreSQL bilan biriktirish, soxta MIME qiymatini e’tiborsiz qoldirish, begona foydalanuvchi va qayta biriktirishni rad qilish. |
| F-05, F-06 | Timer va vazifa fayli uchun tahrirlash huquqi talab qilinadi. Huquq yo‘qolsa timer vazifaga soat yozmaydi. | Ruxsati bekor qilingan uploader va sobiq a’zo bo‘yicha regressiya testlari. |
| F-23 | Chat va workspace hodisalari tranzaksiya muvaffaqiyatli yakunlangach yuboriladi. | Rollback va commit alohida sinaldi. |

## 2. Kirish, chiqish va tasdiqlash

| Audit | Amalga oshirilgan o‘zgarish | Tekshiruv |
| --- | --- | --- |
| F-03, F-22, F-30 | Brauzer `/api/auth/browser` yo‘li bilan Secure, HttpOnly, SameSite=Strict cookie ishlatadi. Origin va maxsus sarlavha tekshiriladi. Brauzerga berilgan qisqa JWT ko‘pi bilan 15 daqiqa amal qiladi. Chiqish server sessiyasini bekor qiladi. Web Locks bor brauzerda yangilash va chiqish oynalararo navbatga qo‘yiladi. | Ikki oynada bir vaqtda yangilash, chiqish, eski JWT bilan rad etilish, begona origin, qayta kirish. V1 token kontrakti saqlandi. |
| F-04, F-15 | Doska localStorage’da saqlanmaydi. Eski keshlar o‘chiriladi. Keshni tozalash sozlamalar va sessiyaga tegmaydi. | Chromium’da kesh tozalangach sahifani qayta ochish va boshqa sozlama saqlanishi. |
| F-16, F-17, F-28 | Tasdiqlanmagan standart sender olib tashlandi. Brevo javobida messageId talab qilinadi. Gmail uchun 429 va 5xx javoblarida uch urinishgacha, Retry-After va har gal kod holatini tekshirish qo‘llanadi. Job ID takroriy xat xavfini kamaytiradi. Production Gmail kaliti ishga tushishda tekshiriladi. | Brevo taqlidi, muddati o‘tgan kod, vaqtinchalik va doimiy xatolar. 202 navbatga qo‘yilganini, SENT provayder qabulini bildiradi. Inboxga yetib borish haqidagi eski shikoyat sababini qaytadan tasdiqlashning imkoni bo‘lmadi. |
| F-20 | Admin panel V2 login va qurilma tasdig‘i oynasini ishlatadi. Huquqni server tekshiradi. | Qurilma tasdig‘iga o‘tish va Telegram kod formasi brauzerda taqlid qilindi. |
| F-27 | Telegram PKCE va akkaunt tanlovi shifrlangan holda besh daqiqaga bazaga yoziladi. Bir martalik iste’mol, muddati o‘tgan holatni tozalash va qayta kirish ekrani qo‘shildi. | OIDC obyektini almashtirish, soxta provayder imzosi bilan sinov, qayta ishlatishni rad qilish, ko‘p akkauntli PostgreSQL testi. |

## 3. Doska, navigatsiya va interfeys

| Audit | Natija |
| --- | --- |
| F-08, F-09 | Workspace tanlovi bitta handlerga ega. Kech qaytgan sprint, statistika, kontakt va suhbat javoblari tekshiriladi. Chat, checklist hamda sprint tugmalarida takroriy yuborish cheklanadi. |
| F-10 | Workspace ro‘yxati sahifalab olinadi. Shaxsiy vazifalar va backlogda sahifa tugmalari, chatda eski xabarlarni ochish bor. |
| F-11, F-21 | Workspace yozuvini qulflash va rekursiv SQL orqali uzun sikllar to‘xtatiladi. Yangi reorder barcha IDlarni bir martadan kutadi. Eski PATCH qisman tartiblashni saqlaydi va yakuniy takroriy pozitsiyani rad etadi. |
| F-12, F-13 | Sprint o‘ziga ko‘chirilmaydi. Tugallanganlikni isDone belgilaydi. Birinchi ochiq ustun reja, qolgan ochiq ustunlar jarayon hisoblanadi. |
| F-14 | STOMP CONNECTED dan keyin obuna ochiladi. Qayta ulanishda va drag tugaganda joriy doska qayta olinadi. |
| F-18, F-19 | Home birinchi chizishdan keyin ko‘rinadi. Fokus ko‘rinadigan elementga qaytadi. Motion sozlamasi o‘zgarsa parallax to‘xtaydi, touchcancel va pointercancel hisobga olinadi. |
| F-24, F-25, F-29, F-34 | Eski toast taymeri bekor qilinadi. Soxta rol tanlovi va ishlatilmaydigan KPI kodi olib tashlandi. API xatolari HTMLga qo‘yilishdan oldin kodlanadi. |
| F-31 | Task so‘rovida bir nechta kolleksiyani birdaniga JOIN qilish qisqartirildi. Fayllar bazadan 50 tadan olinadi. Eski list javobi saqlandi. Katta production hajmi uchun EXPLAIN va yuklama o‘lchovi bajarilmadi. |

## 4. Reliz va tekshiruv chegaralari

- **F-26, F-33.** Production profilida storage standarti db. Aniq berilgan STORAGE_TYPE ustuvor. Blueprint uchun kerakli muhit kalitlari va checksPass yozildi. Docker build tanlangan xavfsizlik testlarini bajaradi. Jonli Render servisining alohida auto-deploy sozlamasi kod bilan avtomatik almashmaydi. Joriy sozlama commit bo‘lsa CI va deploy parallel boshlanadi.
- **V73** ikki jadval va indekslarni qo‘shadi. Eski migratsiyalar o‘zgarmagan. Egasi isbotlanmagan eski chat URLlari yopiq qoladi. Ma’lumotni tiklash uchun ishonchli bog‘lanish dalili kerak. V73 dan avvalgi vaqtinchalik Telegram jarayonini qayta boshlash kerak bo‘lishi mumkin.
- **Orqaga qaytish** zarur bo‘lsa oldingi jonli SHA bilan xavflarni solishtiring. V73 jadvallarini o‘chirmang. Eski kodga qaytish chat va sessiya himoyasini ham bekor qiladi. Yangi cookie orqali kirganlar eski klientda qayta kirishi kerak bo‘ladi.
- Lokal Maven tekshiruvida 690 test, ajratilgan PostgreSQLda 77 test o‘tdi. Lokal Docker yo‘qligi sababli PostgreSQL sinovlari alohida nusxada Testcontainers ishga tushirish qismini lokal serverga almashtirib bajarildi. Repozitoriydagi CI Testcontainers ishlatadi. OpenAPI eksporti va oasdiff tekshiruvi bajarildi.
- Lokal backend bilan Chromium 390×844 va 1440×900 da Home, Enter orqali ro‘yxatdan o‘tish, WebSocket, kesh, yangilash, ikki oyna, chiqish va qayta kirish sinaldi. Gmail, Telegram, admin tasdig‘i, bir vaqtdagi so‘rovlar va xato matnlari uchun taqlid ham ishlatildi. Haqiqiy Telegram WebView, real xat, haqiqiy OTP va production bazasida amaliy sinovlar bajarilmadi.
