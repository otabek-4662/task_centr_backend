# CHOYLASHAMIZ — Yagona Playbook

- **Versiya:** 1.0
- **Sana:** 2026-yil 28-dekabr
- **Holat:** loyiha egasi 2026-yil 28-dekabrda tasdiqlagan.
- **Jamoa:** loyiha egasi va AI texnik hamkor.

Bu hujjat mahsulot, biznes qoidalari, dizayn, muhandislik, xavfsizlik, sinov va reliz tartibini bir joyga jamlaydi. 2026-yil 28-dekabrdagi savol-javobda qabul qilingan qarorlar asos bo‘ladi. Quyidagi qo‘shimcha amaliy standartlar tasdiqlangan Playbook tarkibiga kiradi. Hujjat hech qanday o‘chirish, maxfiy ma’lumotni oshkor qilish yoki tashqi xarajatga avtomatik ruxsat bermaydi.

## 1. Mahsulot maqsadi va sifat tartibi

CHOYLASHAMIZ — O‘zbekistondagi jamoalar va mustaqil mutaxassislar uchun o‘zbek tilidagi ish muhiti. Vazifa, mas’ul, muddat, sprint, yozishma va shaxsiy unumdorlik bir-biriga bog‘lanadi.

Ustuvorlik qat’iy ketma-ketlikda:

1. **Barqarorlik va xavfsizlik.** Hisoblar, huquqlar, ma’lumotlar va asosiy amallar ishonchli ishlasin.
2. **Qulaylik va tezlik.** Odam nima qilish kerakligini darhol tushunsin. Zaif telefonda ham asosiy ish to‘xtamasin.
3. **Dizayn va innovatsiya.** Mahsulot o‘ziga xos bo‘lsin, lekin chiroyli effektlar birinchi ikki mezonga zarar bermasin.

V2, V3 kabi katta versiyalar faqat yangi tugmalar soni bilan emas, foydalanuvchi tajribasidagi real sifat o‘sishi bilan asoslanadi. Funksiya qo‘shishdan oldin: kimga kerak, qanday muammoni yechadi, qayerda ishlatiladi, nimani yaxshilaydi va qanday tekshiriladi?

## 2. Qarorlar va AI bilan ishlash tartibi

**Loyiha egasi** vazifani, biznes maqsadini va qabul qilinadigan yechimni belgilaydi. **AI** tahlil qiladi, savollar beradi, variantlarni asoslaydi, tasdiqlangan ishni bajaradi va natijani tekshiradi.

Har bir yangi ishlab chiqish vazifasida:

1. AI amaldagi kod, hujjat, Git holati va oldingi kelishuvlarni ko‘rib chiqadi. Avvaldan javobi ma’lum savolni takrorlamaydi.
2. Maqsad, xatti-harakat, chegaralar va istisnolarni savol-javob orqali aniqlaydi. Savollar qarorga ta’sir qiladigan darajada aniq bo‘lsin.
3. **2–3 mazmunli variant** beradi: foydasi, kamchiligi, xavfi, vaqt/resurs talabi; o‘z tavsiyasi va sababi bilan. Haqiqatan bitta oqilona variant bo‘lsa, sun’iy variant to‘qilmaydi.
4. Ish rejasini taqdim etadi: doira, tegiladigan qismlar, qabul mezonlari, test, kerak bo‘lsa ma’lumot migratsiyasi va deploy. Dizayn o‘zgarsa, har bir ta’sirlangan ekran uchun 2–3 preview.
5. **Reja va tegishli dizayn preview tasdiqlanmaguncha kod yozilmaydi.** Tahlil va ajratilgan preview tayyorlash mumkin; real ilovaga integratsiya emas.
6. Tasdiqdan so‘ng AI mustaqil ravishda oxirigacha ishlaydi: tuzatadi, tekshiradi, regressiyalarni bartaraf qiladi. Vazifa doirasidagi xatolarni ham tuzatadi; boshqa muammolarni alohida ro‘yxatga oladi.
7. Ishning doirasi yoki tasdiqlangan dizayn jiddiy o‘zgarsa, yangi qaror uchun egasiga qaytadi. Har bir mayda texnik qadam uchun qayta ruxsat so‘ramaydi.
8. Ish tugaganda qisqa va halol hisobot beradi.

AI o‘zi kiritgan xatolarni yashirmaydi. Sababni topib, regressiya testi bilan tuzatadi. Agentlar, MCP vositalari yoki boshqa ish usullari faqat vazifaga foydasi bo‘lsa ishlatiladi; foydalanishning o‘zi natija hisoblanmaydi.

## 3. Biznes qoidalari

Quyidagilar oldingi mahsulot muhokamalaridagi qarorlar va mavjud yo‘nalishlarning jamlanmasi. Bu ro‘yxat barcha imkoniyatlar hozirda to‘liq ishlaydi degani emas: implementatsiya darajasi kod va testlardan tekshiriladi.

### Hisob va sessiya
- Login/parol, Gmail va Telegram orqali kirish oqimlari izchil bo‘lsin. Login va parol bilan yangi hisob uchun 24 soatlik sinov; undan keyin Gmail yoki Telegram tasdig‘i talab qilinadi.
- Sessiya, qurilma tasdig‘i, 2FA, akkaunt tanlash va chiqish kanallarda bir xil xavfsizlik talablariga bo‘ysunadi. Telegram tasdig‘i APK'ga qaytish yoki sessiya ochilishi bilan adashtirilmaydi.
- Bloklangan yoki o‘chirilgan hisob vakolatlari, faol sessiyalari va ulanishlari bekor qilinishi kerak.

### Ish maydoni, vazifalar va statistika
- Ma’lumotlar workspace chegarasida ajratiladi. Bir xil nomli yo‘nalish turli workspace'larda mustaqil bo‘lishi mumkin.
- A’zolik, rol va mas’ullar serverda tekshiriladi. Vazifa holati amaldagi doska ustuni va bajarilganlik qoidasiga bog‘liq.
- Muddat, sprint, arxiv, checklist, fayl, izoh va bog‘liqliklar barcha tegishli ekranlarda izchil ishlasin.
- Statistika haqiqiy ma’lumotdan hisoblanadi. Nol, yuklanmoqda, qisman ma’lumot va xato farqlanadi. Arxivlangan vazifalar filtrining ta’siri hisobotlar bo‘ylab mos bo‘lsin.

### Muloqot
- Shaxsiy, jamoa, guruh va umumiy xona. Bitta ro‘yxat, tur bo‘yicha filtr, arxiv va o‘qilmaganlar.
- Guruh ochiq/yopiq; egasi qo‘shilish usuli va yangi a’zolar uchun tarix ko‘rinishini sozlaydi. Owner, admin, a’zo va sozlanadigan admin vakolatlari; workspace guruh sozlamalarida workspace egasi vakolati saqlanadi.
- Umumiy xonada ro‘yxatdan o‘tganlar yozishi mumkin; superadmin moderatsiya qiladi.
- O‘z xabarini 48 soat ichida tahrirlash; istalgan payt o‘zi uchun yoki o‘z xabarini hammadan o‘chirish.
- Shaxsiy va guruh xabarlarida o‘qilganlik va tegishli o‘quvchilar ro‘yxati. Har chatda bildirishnoma: hammasi, faqat @mention yoki ovozsiz.
- Bloklangan odamning umumiy chatdagi xabarlari yig‘ilgan ko‘rinishda; shaxsiy yozishma va profil ruxsatlari serverda himoyalanadi. Maxfiy shikoyat, moderator amallari tarixi.
- Tarmoq uzilib qayta kelganda xabar takroran yaratilmasin; o‘qilganlik, tartib va ruxsatlar saqlansin. Xabar yetkazilganini tasdiq bo‘lmasa muvaffaqiyat deb ko‘rsatmaslik.

### Profil, Fokus, XP va yutuqlar
- Ro‘yxatdan o‘tganlar boshqa profillarni ko‘ra oladi; egasi maydonlar ko‘rinishini alohida boshqaradi. Avatar, ism, bio, havolalar, status (emoji/yozuv), statistika va yutuqlar uchun sodda kompozitsiya.
- Kontakt, kuzatish, do‘stlik va jamoa taklifi; har bir amal uchun tegishli ruxsat, blok va maxfiylik qoidalari. Oddiy holatda foydalanuvchilar bir-biriga yozishi mumkin.
- Hozirgi maqom va haqiqiy XP ajratiladi. Profilga ko‘pi bilan **3 ta** yutuq mahkamlanadi.
- XP — serverda tekshiriladigan haqiqiy natija va tasdiqlangan admin bonusi; bonus alohida hisoblanadi. Ballar standart, admin audit bilan sozlay oladi. Bir vazifa uchun bir xil mas’uliyat qoidasi; takroriy mukofot yo‘q.
- Daraja, haqiqiy yutuqlar va XP do‘koni. Do‘kon bezak/ramka/mavzu kabi kosmetikalar uchun, real pul yoki soxta balans uchun emas. Mavjud fokus sessiyasi mukofotlari konfigga bog‘liq; vazifa XP tizimi barcha yakunlash yo‘llari muvofiqlashmaguncha to‘liq ishlaydi deb ko‘rsatilmaydi.
- Mavsumiy archa kirishdan oldingi sahifaga emas, ilova ichidagi piyola o‘rniga, tasdiqlangan mavzu doirasida; ustiga bosish haqiqiy Fokus/XP/statistika bilan bog‘lanadi.

## 4. Arxitektura va kod standarti

**Asosiy repo:** `otabek-4662/task_centr_backend`. Java 17 / Spring Boot 3.2.5 / Maven Wrapper, PostgreSQL, Flyway, Spring Security, REST va WebSocket/STOMP. Veb va Telegram Mini App: `src/main/resources/static/app/`. Android: Capacitor, keyingi native Android migratsiyasiga tayyor chegaralar. Render — joriy sinov muhiti. Eski alohida frontend repo ushbu ish doirasiga kirmaydi.

- Mavjud komponent, servis va kontraktni qayta ishlatish afzal. Noto‘g‘ri abstraksiya, takroriy biznes mantiq, keraksiz refaktor va katta dependency almashtirishdan qochish.
- Backend: konstruktor injection, validatsiyalangan DTO, mavjud javob/xato formati, server-side vakolat tekshiruvi. Entity, maxfiy maydon yoki stack trace'ni REST/STOMP javobiga chiqarma.
- Pagination DB darajasida; N+1 xatolarini so‘rovlar soni bilan tekshirish; keshni o‘zgarishda to‘g‘ri tozalash. Tashqi Telegram/email/S3 chaqiruvini DB tranzaksiyasida ushlab turmaslik.
- Migratsiyalar Flyway'da yangi versiya bilan; oldin bajarilgan migratsiyani tahrirlamaslik. UTC saqlash, foydalanuvchi sanalari uchun Asia/Tashkent.
- API kerak bo‘lsa sinov bosqichida o‘zgarishi mumkin. Sababini reja ichida ko‘rsatish, barcha ta’sirlangan veb/APK/Mini App/bot mijozlarini va OpenAPI/Swagger'ni birgalikda yangilash; eski API'ni jim buzmaslik. Zarur moslik o‘zgarishi CI kontrakt tekshiruvini chetlab o‘tish emas, boshqariladigan migratsiya.
- Android: sessiya va login qaytishini process recreation holatida hisobga olish; xavfsiz saqlash. Fayl I/O uchun oqimli native yechim, katta Base64 nusxalaridan qochish. Bir xil release imzo kaliti va oshuvchi versionCode; private key saqlanadi, tarqatilmaydi.
- Frontend: semantik elementlar, CSP'ga mos event binding, safe area, klaviatura, loading/empty/error state, bekor qilish va kechikkan javoblarni nazorat qilish. Tasdiqlangan dizayn barcha tegishli mavzularda mos.
- Texnologiya: **bepul, litsenziyasi mos, faol rivojlanadigan va yengil**. Avval mavjud vosita, keyin zarur yangi kutubxona. Rasmiy hujjat, amaldagi versiya, litsenziya, paket hajmi va xavfsizlikni tekshir. Pullik xizmatlarni roziliksiz ishlatma.

## 5. Dizayn va animatsiya

- Har bir yangi yoki sezilarli o‘zgargan ekran uchun **2–3 preview**: desktop va mobil kompozitsiya, asosiy holatlar va interaktiv oqim. Har variantning qulaylik/tezlik ta’sirini tushuntir; tanlangan variantga amal qil.
- Choylashamiz vizual identifikatsiyasi: piyola/brend, cinematic va spatial UI, sifatli tipografika, noodatiy ranglar, yorug‘lik, bloom, depth of field. Effekt matn va amalni xiralashtirmasin. Sakura Dusk va boshqa tasdiqlangan mavzular mos joyda saqlanadi.
- PixiJS, Three.js, CSS yoki boshqa mos vosita vazifaga qarab; joriy Liquid Glass tajribasi rad etilgan. Kutubxona tanlashning o‘zi sifat emas. Spring physics mikrointeraksiyalar tabiiy bo‘lsin.
- Desktop Muloqot ikki panel: siqilmaydigan ro‘yxat va keng yozishma; telefon: ro‘yxat → to‘liq chat, klaviatura ochilganda composer ko‘rinadi. Profilning asosiy ma’lumotlari tepada, tafsilotlari pastda; egasi va tashrifchi ko‘rinishi alohida.
- Minimal 48 dp sensorli amallar maqsadi, o‘qiladigan matn, klaviatura fokusi va reduced-motion. Og‘ir grafiklar kech yuklanadi, ko‘rinmasa to‘xtaydi; Eco/statik fallback bo‘ladi. 60 Hz uchun 16,7 ms kadr maqsadi — o‘lchangan natija emas. Faqat skrinshot chiroyli bo‘lishi yetarli emas: haqiqiy oqim qulay ishlashi kerak.

## 6. Xavfsizlik va maxfiylik

- Eng kam vakolat, har amal bo‘yicha autentifikatsiya va resource/workspace ownership; ruxsat tekshiruvi UI'ga ishonib qolmaydi.
- JWT imzosi, barqaror user ID, sessiya revokatsiyasi, Telegram initData/OIDC imzosi va muddati, PKCE, state, bir martalik kod, anti-replay; rate limit. STOMP CONNECT/SEND/SUBSCRIBE ham vakolatga bo‘ysunadi.
- Token, OTP, parol, API key, signing key, connection string, shaxsiy xat yoki chat matnini log va repoga yozma. Ommaviy log/paste xizmatlariga yuborma. Secretlar faqat xavfsiz konfiguratsiyada.
- Admin amallari auditlanadi. Profil maxfiyligi, blok, shikoyat va moderatsiyada boshqa shaxsga oid ma’lumotlar faqat tegishli vakolat bilan ochiladi.
- Xavfli yoki qaytarib bo‘lmaydigan harakatni alohida kelish. Tashqi xizmatdagi sozlamalarni o‘zgartirish, haqiqiy odamga xabar yuborish va xarajat qilish oldindan aniq doira bilan kelishiladi.
- Tegishli security regressiyasini test qil; jiddiy xavfsizlik muammosi bo‘lsa relizni to‘xtat va sababni ayt.

## 7. Test va qabul mezonlari

**Egasi qarori:** lokal vazifa yakunida faqat ta’sirlangan yo‘llarga tegishli avtomatik testlar majburiy. To‘liq takroriy audit har safar shart emas.

- Bug: avval reproduksiya yoki dalil → ildiz sabab → regressiya testi → tuzatish → qayta test. Xato reproduksiya bo‘lmasa taxminni dalil deb yozma.
- Backend: maqsadli Maven testlari; kerakli DB/parallel holatda PostgreSQL integratsiyasi. Xavfsizlik, ruxsat, takroriy so‘rov, xato, chegara va muvaffaqiyat holatlari.
- API o‘zgarsa OpenAPI eksporti va kontrakt tekshiruvi. Frontendda tegishli oqim va o‘lchamlar uchun avtomatik browser test; yangi dizaynda haqiqiy skrinshotni preview'ga solishtirish.
- Android o‘zgarsa tegishli JS/native test, kompilyatsiya va APK asset mosligi. Imzolangan build uchun paket, versiya, imzo, sha256; sinov natijasi real qurilma sinovidan ajratiladi.
- Hujjat o‘zgarishida kod testini majburan yugurtirish o‘rniga diff, atamalar va havolalarni tekshir.
- **Sinov deployi darvozasi:** amaldagi CI tekshiruvlaridan o‘tgan aniq commit. Qizil CI bilan merge/deploy qilinmaydi.
- «Tayyor» deganda tasdiqlangan doira bajarildi va tegishli testlar o‘tdi. «Relizga tayyor» esa alohida qaror. Real telefon, Telegram WebView, internet va provider sinovlari o‘tkazilmagan bo‘lsa, aniq aytiladi. Mock/browser emulyatsiyasi haqiqiy qurilma dalili emas.

## 8. Git, Render va ma’lumot bazasi

### Joriy yopiq sinov davri
Egasi 2027-yilgacha haqiqiy foydalanuvchilar bo‘lmasligini bildirdi. Joriy Render o‘rnatmasi umumiy reliz emas, rivojlantirish/sinov muhiti. 2027-yilda yoki birinchi haqiqiy foydalanuvchidan oldin, qaysi biri avval bo‘lsa, shu qoidalar qayta ko‘riladi. Sana kelishi avtomatik ochiq relizga ruxsat emas.

- Git status, remote, joriy commit va diffni tekshir. Faqat tasdiqlangan doiradagi fayllarni o‘zgartir. Boshqa mahalliy ishlarni saqla; force push va ko‘r-ko‘rona revert yo‘q.
- Tavsiya etilgan xavfsiz oqim: sinov branch/PR → tegishli test va CI yashil → masterga merge → Render deploy → aniq SHA, health/readiness va tegishli funksiyani tekshirish. Tasdiqlangan vazifa va sinov muhiti doirasida testdan keyin deploy; qo‘shimcha ruxsat talab qilinadigan amallar bundan mustasno. Auto-deploy bo‘lsa, takroran deploy boshlama.
- API breaking change yoki sxema yangi versiya bilan bo‘lsa, birgalikdagi integratsiya rejasini yoz. Yangi schema bilan mos kelmaydigan eski release'ga qaytma; forward fix afzal.
- Zarurat bo‘lsa, **faqat tasdiqlangan ajratilgan sinov ma’lumotlari** tozalanishi mumkin. Avval muhit, tegishli yozuvlar, egasining ma’lumotlari va ta’sirni tekshir. To‘liq reset, muhitni almashtirish yoki haqiqiy/shubhali ma’lumotni o‘chirishga alohida aniq rozilik ol. Repo'ning bevosita hosted DB DDL/DML taqiqi o‘z kuchida: migratsiyalar va ruxsatli lokal test orqali ishlash.
- Render Free resurs budjetini hisobga ol; health, latency, xotira, DB pool va slow query'larni tegishli o‘zgarishda kuzat. Yetkazilmagan xabar, retry va xato loglari natija bilan farqlansin.

### Ochiq relizdan oldin
- Real qurilmada Android login/return, account choice, signed-to-signed upgrade, fayl, Home va STOMP oqimlarini tekshirish; veb va Telegram Mini App'ni ham tekshirish.
- Haqiqiy ma’lumotlarni himoya qilish, backup va tiklash, minimal huquqlar, maxfiylik, deploy/rollback strategiyasi va xavfsizlik qoidalarini relizdan oldin egasi bilan kelish.
- Relizni alohida tasdiqlash; sinov deployini ommaviy reliz deb atamaslik.

## 9. Xato yuz bersa nima qilamiz?

1. Log, aniq reproduksiya, vaqt, versiya va muhitni tekshir; sabab va simptomni ajrat.
2. Xavfni belgilash: P0 — kirish, xavfsizlik yoki ma’lumot yo‘qolishi; P1 — asosiy ish oqimi ishlamasligi/katta regressiya; P2 — kichik qulaylik yoki ko‘rinish. P0/P1 ustuvor.
3. Tasdiqlangan ish doirasidagi sababni tuzat; tashqi muammolarni backlog'ga yoz. Zarur xavfli qaror uchun egasiga murojaat qil.
4. Tegishli testlar yashil bo‘lguncha yakun deb aytma. CI'da xato bo‘lsa, loglarni o‘qib asosiy sababni bartaraf et; bir xil muvaffaqiyatsiz urinishni ko‘r-ko‘rona takrorlama.
5. Sinov muhiti uchun tuzatish tekshirilgach deploy va kuzatuv. Hali takrorlanmagan muammo «tuzalgan» emas.

## 10. Qisqa yakuniy hisobot

Ish tugagach chatda:
- **Nima qilindi:** 2–4 asosiy natija.
- **Tekshiruv:** qaysi testlar, nechta muvaffaqiyat/xato/skip; real qurilmami yoki emulyatsiyami.
- **Holat:** lokal / commit / CI / sinov deployi / APK versiyasi, qaysi biri tasdiqlangan bo‘lsa.
- **Qoldi:** tekshirilmagan yoki keyingi doiradagi muhim masalalar.

Alohida har safar hisobot fayli shart emas. Egasi so‘rasa batafsil dalillar yoki fayl beriladi. Uzun progress xabarlar bilan chalg‘itmaslik; muhim bloklovchi masala yoki qaror kerak bo‘lsa xabar berish.

## 11. Hujjatni yuritish va repo bilan moslashtirish

Repo ildizidagi `PLAYBOOK.md` yagona bosh hujjat; `AGENTS.md` esa unga yo‘naltiruvchi va repo-spetsifik texnik yo‘riqnoma. Joriy vazifaning egasi bergan aniq ko‘rsatmasi doim ustun. Bu mavjud hujjatlarni yo‘qotish emas: `PRODUCT.md`, `DESIGN.md`, `SECURITY.md`, `docs/PROJECT_MAP.md`, `docs/AUTH_ROADMAP.md`, `docs/openapi.json` tegishli tafsilotlarning manbasi.

Repo hujjatlari va texnik manbalar:
- [AGENTS.md](./AGENTS.md) — mavjud vositalar, MVP stack, xavfsizlik, Git va deploy qoidalari. Playbook bilan moslashtirilgan texnik yo‘riqnoma.
- [PRODUCT.md](./PRODUCT.md) — auditoriya va mahsulot qadri.
- [DESIGN.md](./DESIGN.md) — ECLIPSE mavzusi va animatsiya budjeti.
- [SECURITY.md](./SECURITY.md) — hozir umumiy shablon. Amaldagi loyiha siyosatiga moslashtirish alohida vazifa.
- [README.md](./README.md), [loyiha xaritasi](./docs/PROJECT_MAP.md), [auth roadmap](./docs/AUTH_ROADMAP.md), [pom.xml](./pom.xml).

O‘zgarishlar tarixini sana, sabab va egasi tasdig‘i bilan yuritish. Texnik dalil uchun har doim joriy kod, migratsiya va testni tekshir: Playbook maqsadni belgilaydi, eski hujjat esa joriy kod holatini kafolatlamaydi.

**O‘zgarishlar tarixi:** 2026-12-28 — v1.0, loyiha egasi bilan savol-javob, draft tasdig‘i va repo hujjatlarini moslashtirish.
