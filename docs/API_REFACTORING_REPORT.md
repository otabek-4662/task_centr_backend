# API refactoring hisoboti

## Inventar va qarorlar

O‘lchov birligi `docs/openapi.json`dagi HTTP metod va path juftligi. BEFORE — ish boshlanishidagi Git HEAD spetsifikatsiyasi. AFTER — Maven orqali generatsiya qilingan spetsifikatsiya. STOMP destination, Swagger infratuzilmasi va statik fayllar hisobdan tashqarida.

| Ko‘rsatkich | BEFORE | AFTER |
| --- | ---: | ---: |
| Ochiq HTTP amallari | 166 | 166 |
| O‘chirilgan HTTP amallari | | 0 |
| Moslik yo‘li saqlanib, umumiy implementatsiyaga birlashtirilgan amallar | | 7 |
| Yangi deprecation belgilari | | 3 |

| Modul yoki amal | Qaror va asos |
| --- | --- |
| Tasks, Board, Tasks Direct | **REMOVE** — JSON va filter kontraktidan `issueType`, `storyPoints` chiqarildi. Kanban kartalari va task DTO’dan tuziladigan javoblar moslashtirildi. Direct ID yo‘li ish maydoni ko‘rsatilmagan navigatsiya uchun saqlandi. |
| V2 task create | **DEPRECATE** — canonical POST tayinlandi. V2 delegatsiyasi saqlandi, chunki u ijrochini tekshirish va javobda rol qaytarish kontraktiga ega. |
| Task PUT/PATCH | **MERGE / DEPRECATE** — PUT canonical PATCH ishlovini chaqiradi. Oldingi URL va muvaffaqiyat xabari saqlangan. |
| LexoRank | **INTERNAL / DEPRECATE** — avtomatik qayta muvozanatlash tartibni o‘zgartiruvchi tahrirlarga ham tatbiq qilindi. Qo‘lda rebalance API’si moslik uchun mavjud. |
| Worklogs, Watch, Assign, Subtasks | **KEEP** — Mini App vaqt qaydi, kuzatuv va bola vazifa yo‘llaridan foydalanadi. Assign bitta ijrochini o‘zgartirish amali, to‘liq ro‘yxatni almashtirish uchun PATCH tavsiya etiladi. |
| Auth va Telegram Auth | **MERGE / KEEP** — registratsiya, login, refresh, logout va ikki parol tiklash v1 yo‘li canonical Auth implementatsiyasiga delegatsiya qiladi. Telegram JWT almashinuvi va taklif oqimi mavjud. |
| Reports, Sprints | **FIX / KEEP** — hisobotlar barcha `is_done` ustunlarini hisoblaydi. Tarixiy story-point yig‘indilari va sprint kontraktlari saqlangan. |
| Workspace, Members, Invitations, Columns, Labels, Directions | **KEEP** — ish maydoni, rol, taklif va doska resurslari mustaqil kontraktlar. Columns PUT va PATCH turli validatsiya DTO’larini qabul qiladi. Ularning ichki takroriy yangilash kodi qolgan. |
| Attachments, Files, Export, Calendar, Focus Timers | **KEEP** — fayl va oqim formatlari, kalendar obunasi va taymer amallari o‘z funksiyasiga ega. |
| Chat, Contacts, Notifications, Comments, Checklists, Task Activities, Task Dependencies | **KEEP** — suhbat va vazifa bilan bog‘liq holatlar uchun alohida resurslar. STOMP kontrakti saqlangan. |
| Admin Panel, Platform Control, Config, Users | **KEEP** — operator va foydalanuvchi vakolatlari, profil va servis sozlamalari saqlangan. |

## API xatolari va xavfsizlik

- MVC advice mavjud `ApiError` formasini saqlaydi. Noto‘g‘ri Content-Type uchun `415/UNSUPPORTED_MEDIA_TYPE` qo‘shildi, `405` javobi `Allow` sarlavhasini qaytaradi. `400` validatsiya, `401` autentifikatsiya, `403` ruxsat, `404` resurs, `409` konflikt va `500` ichki xato holatlari ajratilgan.
- Ishonch chegaralari — JWT yoki tasdiqlangan Telegram ma’lumoti orqali foydalanuvchi, workspace roli orqali resurs, STOMP orqali workspace yoki shaxsiy navbat va operator API’lari orqali platforma nazorati. Ushbu patch URL filterlari va STOMP destination qoidalarini o‘zgartirmaydi. Task va hisobot so‘rovlari workspace tekshiruvidan o‘tadi.
- Flyway tarixi va saqlangan `issue_type` hamda `story_points` ma’lumotlari saqlangan. PostgreSQL so‘roviga kiritilgan hisobot o‘zgarishi workspace bilan bog‘langan ustun joinidan foydalanadi. Unumdorlik yutug‘i o‘lchangan deb hisoblanmaydi.

## Tekshiruv va ochiq masalalar

- Maqsadli Maven sinovida 94 testdan bittasi Swagger faol guruhidagi deprecation filtri sababli yiqildi. Mos controller metodlariga `@Deprecated` qo‘shilgach, Swagger testlari yakuniy ishga tushishda o‘tdi.
- `mvnw.cmd -B clean verify` muvaffaqiyatli yakunlandi. 688 test qayd etildi, 670 tasi o‘tdi, 18 tasi Docker daemon mavjud bo‘lmagani sababli o‘tkazib yuborildi. Xato va muvaffaqiyatsizliklar soni 0.
- `oasdiff` 1.40.0 CI bazasi bilan 0 xato va avvaldan mavjud 18 ogohlantirish qaytardi. Ish boshlanishidagi amaldagi kontrakt bilan solishtirganda POST, PUT va PATCH’dan ikki task maydoni chiqarilgani qayd etildi.
- Playwright orqali Chrome’da 1440×900 va 390×844 o‘lchamlarda vazifa yaratish hamda tahrirlash sinovdan o‘tdi. Lokal API javob namunalari bilan POST va PATCH yuklamasida olib tashlangan maydonlar yo‘qligi tekshirildi.
- Haqiqiy Telegram WebView sinovi bajarilmadi. Tashqi mijozlarni eski yo‘llardan ko‘chirish tasdiqlangachgina route’larni o‘chirish mumkin.
- Ko‘rib chiqilgan modullarning barchasida kod tahriri bo‘lmadi. Mavjud xato payload aliaslari, tarixiy metrikalar va eski URL’larning olib tashlanishi alohida kontrakt qarorini talab qiladi.

Qo‘llangan skillar — `project-context-ingestion`, `error-model-validation-architect`, `spring-security-configurator-auditor`, `threat-model`, `schema-migration-planner`, `supabase-postgres-best-practices`, `transaction-consistency-designer`, `performance-concurrency-advisor`, `spring-mvc-testing`, `spring-security-testing`, `spring-websocket-testing`, `test-suite-builder` va `browser-testing`. `gh-fix-ci` yo‘riqnomasi o‘qildi. Topshiriqda PR yoki masofaviy CI nosozligi ko‘rsatilmagani uchun tekshiruv lokal CI buyruqlari bilan bajarildi. Uzoq lokal buyruqlar Command Monitor MCP orqali kuzatildi.

Frontend o‘tish tartibi [migratsiya qo‘llanmasida](FRONTEND_API_MIGRATION_GUIDE.md).
