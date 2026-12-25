# CHOYLASHAMIZ — Muloqot, Sakura mavsumi, profil va XP

Sinov kandidati: `test/muloqot-sakura-dusk-ii`, avvalgi Muloqot bazasi `389be262edade083fcbffcfa01c1eab8a563988f` (draft PR #11). Master/Render chiqarilishi bu topshiriq doirasida yo‘q.

## Ushbu kodga kiritilgan qismlar

- Muloqotning amaldagi umumiy, jamoa, guruh va shaxsiy chatlari, huquqlar, tarix, o‘qilganlar, bloklash va moderatsiya qoidalari saqlanadi.
- Sakura mavsumiy archa faqat autentifikatsiyalangan Doskada; 25-dekabr–7-yanvar (Toshkent vaqti). Real maqom, doska statistikasi va mavjud Fokus taymeri. Mavsum tugaganda avvalgi piyola qaytadi. Xabarnoma qor effekti deduplikatsiyasi, reduced-motion va statik poster fallback. Login/guest ekraniga archa qo‘shilmaydi.
- V80: server-filtrlangan egasi/mehmon profili, bio/kasb/shahar/HTTPS havolalar, maydonlar maxfiyligi, emoji+matn+bandlik+muddatli status, kontakt/follow/do‘stlik holatlari, chegaralangan qidiruv, bloklangan akkauntni rad etish, real hisob statistikasi. Qidiruvda yashirin login boshqa maydon orqali chiqmaydi.
- V81: to‘liq server Fokus seanslariga sozlanadigan XP, kunlik limit, auditli idempotent admin bonusi, ijobiy kreditlardan daraja, haqiqiy olingan yutuqlar va eng ko‘pi 3 ta pin. Mehmon faqat `achievements` ko‘rinish qoidasi ruxsat etgan qadalgan yutuqlarni ko‘radi; balans, ledger va admin bonusi unga berilmaydi.
- V82: admin katalogi, kosmetik XP xaridi, salbiy debit, inventar, jihozlash va yutuq/daraja sharti. Ikki marta bosish bir xil buyumni ikkinchi marta sotib olmaydi; sarflash lifetime XP yoki darajani pasaytirmaydi. Real pul va odamlar orasida XP transferi yo‘q. Katalog, ball, limit, daraja chegaralari va narxlar avtomatik seed qilinmagan; super admin aniq sozlaguncha mavjud bo‘lmagan ma’lumot uydirilmaydi.
- Akkaunt tiklash muddati tugab finalizatsiya qilinganda shaxsiy profil, aloqa, XP ledger, fokus receipt, yutuq va inventar ma’lumotlari o‘chiriladi; umumiy ish/chat/audit tarixi va admin katalog versiyalari saqlanadi.

## Qolgan ishlar — tashlab ketilmagan

1. **Task XP.** REST vazifa o‘tishi, GitHub webhook, Telegram bot orqali o‘tish va ustun `isDone` o‘zgarishlarining barchasida bir xil transactional/idempotent completion event talab etiladi. Qisman yoki qayta ochish orqali XP farming qiladigan mukofot yoqilmagan. Vazifa prioritet ballari va mavsumiy XP egasi/admin belgilaydigan qoidaga muvofiq keyin qo‘shiladi.
2. Avatar/banner fayl yuklash, QR generatsiyasi, do‘stlik so‘rovlari inboxi, tashabbusli jamoa so‘rovlari va profilga xos maxfiy moderatsiya. Mavjud jamoa taklifi va chat bloklashidan foydalaniladi.
3. Admin XP boshqaruvi hozir `/api/admin/xp/**` orqali: rules, bonus, achievements, cosmetics. Ajratilgan admin grafik formalarini keyingi bosqichda qo‘shish mumkin. Tashqi kosmetik asset yuklash yo‘q; owner UI faqat xavfsiz mahalliy bezaklarni qo‘llaydi. Mehmon profilida XP balansi yoki jihozlangan katalog ma’lumotlari chiqarilmaydi.
4. Yangi profil va directory qidiruv maxfiy; amaldagi chat/workspace xabar muallifi identifikatsiyasi, oldindan mavjud kontakt kartalari va global online legacy endpointi birdaniga o‘zgartirilmagan. Bu tafovutni production relizidan oldin mahsulot qoidasiga muvofiqlashtirish va race testlarini o‘tkazish kerak.
5. Egasi Liquid Glass dizaynini rad etdi: kod bu kandidatda yo‘q. PixiJS Sakura Horizon alohida sinov konsepti; egasi aniq tasdiqlamaguncha haqiqiy sahifaga qo‘shilmaydi. Kuchli bo‘ron animatsiyasi ham alohida ustuvorlik tasdig‘ini kutadi.

## Production darvozalari

- Aniq kandidat SHA uchun GitHub CI va OpenAPI orqaga moslik.
- Haqiqiy Redmi/TMA/APK qurilmasida login, fayl, fokus, klaviatura chati, GPU va quvvat o‘lchovi. Yangi APK build qilinmagan.
- Real PostgreSQL V79 → V80/V81/V82 migratsiya validatsiyasi; oldingi backup/restore rehearsal va yangi chat/XP policy ma’lumotlari bilan rollback strategiyasi. Yangi siyosatlarni eski build amalga oshira olmaydi; forward fix/maintenance yoki oldindan sinovdan o‘tgan muvofiqlashtirilgan recovery kerak.
- Sinov branchidagi draft PR #11 merge qilinmaydi; production egasining alohida ruxsati bilan.

## Mahalliy dalillar

- Muloqotning oldingi CI #110 yashil bazasi. Birlashtirilgan browser fixture: Sakura 4, profile 11, web 6, chat 18; shared JS 3. Yangi visitor pin va shop/equip browser ssenariylari alohida red→green.
- Backend profil 35/35 (chat/search regressiya va maxfiylik); XP 8/8 (ikkita parallel xarid, fokus, bonus, idempotency, pin, inventar/jihozlash); visitor pin real HTTP 1/1.
- JDK17 birlashtirilgan mahalliy suite 11/11: OpenAPI 7, PostgreSQL chat 3 va akkaunt finalizatsiya 1. Mahalliy PG16.6’da Flyway 77 migratsiya V82 gacha qo‘llandi va schema validate o‘tdi; maxsus local adapter commitga kiritilmagan.
- OASDiff 1.40.0: legacy Swagger v1 hamda `389be262` oldingi OpenAPI bilan ikkalasida ham breaking change 0. Yangilangan OpenAPI: 272 operation (oldingi 248).
- Profil va do‘kon brauzer testlari fixture asosida, real production hisobidan foydalanilmagan.
