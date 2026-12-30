@C:\Users\Bekmurod\.codex\RTK.md

# CHOYLASHAMIZ — AGENTS.md

## Bosh qoida va ish tartibi

- Har yangi sessiya boshida [PLAYBOOK.md](PLAYBOOK.md)ni o‘qing. U loyiha egasi tasdiqlagan mahsulot, biznes, dizayn, AI hamkorligi va reliz standarti. Ushbu AGENTS.md repo-spetsifik texnik tafsilotlarni saqlaydi. Joriy vazifada egasining aniq ko‘rsatmasi ustun.
- Har yangi ishlab chiqish vazifasida avval kod va hujjatlarni o‘rganing, zarur savollarni bering, 2–3 asoslangan variant va tavsiyani taqdim eting. Reja va tegishli dizayn preview tasdiqlangach, mustaqil yakunlang. Doira ichidagi xatolarni tuzating; boshqa muammolarni alohida ro‘yxatga oling. Yangi texnologiya bepul, litsenziyasi mos, faol rivojlanadigan va yengil bo‘lsin.
- Ustuvorlik: barqarorlik va xavfsizlik → qulaylik va tezlik → dizayn va innovatsiya. Yakunida chatda qisqa natija, tekshiruv, aniq holat va qolgan muammolarni yozing; alohida hisobot fayli majburiy emas.

## Codex limitini samarali sarflash

- Bir sessiyada Playbook va loyiha xaritasini bir marta o‘qing; keyin faqat tegishli bo‘lim, fayl, diff, test va chegaralangan loglarni oching. Tasdiqlangan dalilni yangi o‘zgarish ta’sir qilmasa qayta izlamang; muhim topilma va commitni saqlab, uzilgan ishni davom ettiring.
- Avval eng muhim tasdiqlangan muammo: reproduksiya → sabab → maqsadli regressiya testi → tuzatish → qayta test. Har kichik tahrirda to‘liq audit, katta test matritsasi yoki barcha skilllarni qayta ishlatmang; keng tekshiruvni umumiy komponent, xavf yoki yakuniy reliz talab qilganda bajaring.
- Yangi/sezilarli dizayn uchun Playbookdagi 2–3 preview saqlanadi; statik rasmlar bilan tanlov qilish mumkin bo‘lsa, alohida interaktiv demo va katta matritsa yaratishga vaqt sarflamang. Tasdiqlangan dizayndagi kichik bug uchun qayta preview talab qilinmaydi.
- Bog‘liq tasdiqlangan tuzatishlarni bitta reliz paketida jamlang. Push oldidan backend, umumiy veb/Mini App va `android-client/` manbasini solishtiring; zarur Android tuzatishi lokalda qolmasin. Tegishli lokal testlar, yakuniy CI va xavfsizlik darvozalarini saqlang.
- Egasi dizayn tanlovi, qo‘lda qurilma sinovi yoki Render kuzatuvini o‘zi bajarishini aytsa, bu ishni takrorlamang. CI uchun qisqa holat/aniq SHA va havola bering; egasi deployni kuzatsa, jonli natija hali tasdiqlanmaganini ayting. Jiddiy xato, xavf va blokerni yashirmang.
- Mayda ruxsatlarni takror so‘ramang: vazifa doirasini boshida aniqlang, zarur qarorlarni jamlang; ruxsat kutayotgan ishni ajrating va xavfsiz, tasdiqlangan ishni davom ettiring. So‘ralmagan ZIP, audit hisobotlari va progress matnlarini yaratmang; 2–4 bandli yakun va test/CI holati yetarli.
- Limit sarflashning o‘zi maqsad emas. Ustuvor muammo hal bo‘lgach, keyingi ishni faqat tasdiqlangan doirada boshlang. Qolgan limitni aniq ko‘rolmasangiz foiz yoki davomiylikni taxminan va’da qilmang; xavfsizlik, test va tasdiq talablarini tejash bahonasida chetlab o‘tmang.

## Kontekst va ish doirasi

- Sessiya boshida [loyiha xaritasi](docs/PROJECT_MAP.md)ni, yangi vazifa boshida joriy `git status`ni o‘qing. Paket `com.taskcenter`, backend Java 17, Spring Boot 3.2.5, Maven Wrapper, PostgreSQL va Flyway asosida ishlaydi. Telegram Bot, REST, STOMP, `src/main/resources/static/app/` dagi veb/Mini App va `android-client/` dagi Android manbasi shu repoda.
- Vazifaga tegishli bo‘lsa, mahsulot talablari uchun [PRODUCT.md](PRODUCT.md), ECLIPSE Kanban uchun [DESIGN.md](DESIGN.md), ishga tushirish uchun [README.md](README.md), xavfsizlik siyosati uchun [SECURITY.md](SECURITY.md)ni o‘qing. Versiyalarni `pom.xml` va `.mvn/wrapper/maven-wrapper.properties`dan, amaldagi xatti-harakatni kod, migratsiya va testlardan tekshiring.
- Endpoint, metod va ustun nomlarini manbadan tasdiqlang. Vazifa ustuni `tasks.column_id` orqali, tugallanganligi `board_columns.is_done` orqali aniqlanadi. Chat xabarlari `PUBLIC`, `DIRECT`, `WORKSPACE` va `GROUP` turlarini qo‘llaydi; `sender_id`, `recipient_id`, `room_id` va xonaga oid amaldagi vakolat tekshiruvlarini `ChatMessage`, `ChatMessageType` hamda V74–V79 migratsiyalaridan tasdiqlang.
- Yangi controller, service, entity yoki Flyway migratsiyasi qo‘shilganda `scripts/generate-project-map.py` orqali xaritani yangilang. Foydalanuvchining joriy o‘zgarishlarini saqlang, tahrirlarni topshiriq doirasida tuting.

## MCP vositalari

Avval joriy sessiyada vosita, kirish huquqi va to‘g‘ri loyiha mavjudligini tekshiring. Kerakli vosita ishlamasa, aniq to‘siqni va ishlatilgan muqobil yo‘lni qayd eting. Taxminiy natijani tekshirilgan deb yozmang.

| Vosita | Qo‘llanishi va muqobil yo‘l |
| --- | --- |
| IntelliJ MCP | Simvollar, chaqiruvlar, IDE diagnostikasi va xavfsiz refactoring. Zaruratda `rg`, Git va Maven Wrapper ishlating. |
| Context7 | Kutubxona ID sini toping va loyihadagi versiyaga mos rasmiy hujjatni tekshiring. Versiya mosligi noaniq bo‘lsa, ishlab chiqaruvchining versiyalangan hujjatiga o‘ting. |
| GitHub | CI, PR, commit va issue bo‘yicha dalillar. Xatoda check-run annotatsiyalari, Step Summary va CI artefaktlarini tekshiring. MCP ishlamasa, avtorizatsiyalangan `gh` yoki GitHub UI/API ishlating. Ichki loglarni ochiq paste servislariga yuklamang. |
| Supabase | Faqat vazifada ko‘rsatilgan ajratilgan Supabase test loyihasining read-only metama’lumotlari va advisor natijalari. Ilova sxemasining jonli auditi uchun quyidagi lokal PostgreSQL qoidasi amal qiladi. |
| Render | Ruxsatli servisning loglari, metrikalari va deploy holatini o‘qish. Zaruratda Render Dashboard/CLI. Render-hosted DB so‘rovlari taqiqlanadi; joriy o‘rnatma yopiq sinov muhiti. |
| Playwright | Desktop va mobil funksional hamda vizual tekshiruv, skrinshotlar. MCP bo‘lmasa, mavjud Playwright runner yoki CLI’ni ishlating. Brauzer emulyatsiyasi va haqiqiy Telegram WebView sinovini hisobotda alohida ko‘rsating. Playwright mavjud bo‘lmasa, brauzer vositasidan foydalaning va sinov usulini qayd eting. |

## Skill tanlash

Vazifa va joriy stackka mos `SKILL.md`ni o‘qing. Bir xil nomdagi nusxalarda loyiha konfiguratsiyasiga mosini tanlang. Faqat zarur havola va qo‘shimchalarni yuklang. Yangi skill o‘rnatishdan oldin loyiha, foydalanuvchi va IDE kataloglarini tekshiring. Yetishmayotgan skillni rasmiy manbadan oling, tarkibi va skriptlarini ishga tushirishdan oldin tekshiring. SSL yoki tarmoq xatosida sertifikat tekshiruvini yoqilgan holda qoldiring va bir xil urinishni takrorlamang.

| Vazifa | Mos skilllar |
| --- | --- |
| Backend va ma’lumotlar bazasi | `backend-architecture`, sxema uchun `schema-migration-planner`, so‘rovlar uchun `supabase-postgres-best-practices` |
| Xavfsizlik va testlar | `security-audit`, `automated-testing`, STOMP oqimi uchun `spring-websocket-testing` |
| DevOps va reliz | `render-deployment`, holat yoki loglar uchun `render-monitor` / `render-debug`, reliz auditi uchun `production-ready` |
| Frontend va dizayn | Prototip uchun loyihadagi `frontend-design`, vizual tanqid va sayqal uchun `impeccable`, komponent izchilligi uchun `design-system`, UI va accessibility auditi uchun `web-design-guidelines` |
| Brauzer va Mini App | HTML/CSS va mijoz JS implementatsiyasi boshida `modern-web-guidance`. Vazifaga qarab `responsive-design`, `uzbek-localization` yoki `browser-testing` |
| Harakat va 3D | `animation-design`, WebGPU yoki Three.js TSL ishlari uchun `webgpu-threejs-tsl`, o‘lchash uchun `performance-optimization` |

## Backend va ma’lumotlar

- Joriy Java, Spring Boot va Maven versiyalariga mos ishlang. Dependency yangilash, Kotlin yoki Gradle’ga o‘tish uchun aniq topshiriq talab qilinadi. Kotlin yoki yangi Spring versiyasiga yozilgan skill misollarini Java 17 va amaldagi API’ga mosligini tekshirib qo‘llang.
- Constructor injection ishlating. Sikl uchun `@Lazy` zarur bo‘lsa, uni konstruktor parametriga qo‘ying. API va STOMP kontraktlari odatda saqlanadi. Yopiq sinov davrida zarurat bo‘lsa, egasi tasdiqlagan reja asosida API, legacy mijozlar, veb/APK/Mini App/bot va OpenAPI moslashtirilishi mumkin. Kontrakt tekshiruvini chetlab o‘tmang. REST javoblarida mavjud `ApiResponse.success("ok", data)` va `GlobalExceptionHandler` orqali `ApiError` formatiga rioya qiling. Stack trace tashqi javobga chiqmasin. `POST`, `PUT`, `PATCH` JSON DTO’larini `@Valid @RequestBody` bilan tekshiring. REST va STOMP’da `User` entity o‘rniga tegishli DTO ishlating.
- JWT filtri Telegram `initData` autentifikatsiyasidan oldin ishlashini saqlang. JWT, Telegram HMAC, rol va workspace nazorati, rate limit, CORS/CSP, STOMP destination ruxsatlari hamda Swagger/OpenAPI kirish qoidalarini tegishli o‘zgarishlarda tekshiring.
- Katta ro‘yxatlarni DB darajasida `Pageable` bilan sahifalang. Takroriy o‘qishlarda `CacheConfig`ga mos `@Cacheable`ni qo‘llang. N+1 va Dekart ko‘paytmasini boshqarish uchun `@EntityGraph` bilan `@BatchSize(size = 25)` yoki ikki bosqichli ID pagination kabi mavjud yechimlarni tanlang. `CacheConfig`dagi tegishli Caffeine keshlarini o‘zgartirishdan keyin `CacheInvalidationService` yoki `@CacheEvict` bilan tozalang. DB vaqti uchun `AppTime.nowUtc()`, foydalanuvchi sanasi va cron uchun `Asia/Tashkent` (`AppTime.today()`) ishlating.
- Flyway’da faqat yangi `src/main/resources/db/migration/V<N>__*.sql` qo‘shing. Keyingi versiya va sxemani joriy migratsiya fayllari hamda JPA mapping bilan tasdiqlang. Indekslarda `IF NOT EXISTS`, trigger almashtirishda `DROP TRIGGER IF EXISTS`, faol yozuvlar indeksida `WHERE deleted_at IS NULL` ishlating. Flyway yoqilgan PostgreSQL Testcontainers testi uchun `LexoRankReorderPostgresIntegrationTest` namunasiga qarang.
- Render Free uchun `Dockerfile`, profillar va `render.yaml`dagi resurs budjetiga rioya qiling. Hikari pool standarti 5 ta ulanish. Docker’dagi `MaxRAMPercentage=75` va `TieredStopAtLevel=1` sozlamalarini hisobga oling. Telegram, Brevo va S3 HTTP chaqiruvlarini DB tranzaksiyasidan tashqarida bajaring. Production’da `STORAGE_TYPE=db` va efemer diskni hisobga oling. `ByteArrayResource` bilan mos ishlang, MIME turini `MediaTypeFactory.getMediaType(resource)` orqali aniqlang. `resource.getFile()`ga tayanmang.
- Ilovaning jonli sxema tekshiruvi faqat lokal PostgreSQL’da `scripts/setup-readonly-db-user.sql` orqali tayyorlangan `readonly_agent` (`SELECT`, `default_transaction_read_only = on`) bilan bajariladi. MCP va agent vositalarida bevosita DDL/DML hamda Render-hosted PostgreSQL ulanishi taqiqlanadi. Hosted DB connection stringini vositalarga bermang. Playbook bo‘yicha ajratilgan sinov ma’lumotlari zaruratda tasdiqlangan doirada tozalanishi mumkin; to‘liq reset yoki haqiqiy/shubhali ma’lumotni o‘chirish alohida aniqlashtiriladi.

## Frontend va 3D

- Choylashamiz vizual yo‘nalishi — Cinematic UI, Spatial UI va Visual Maximalism. Premium badiiy yo‘nalish, ijodiy tipografika, dinamik yorug‘lik, fazoviy chuqurlik va o‘zbekona identifikatsiyani ravon o‘zbek tili hamda kundalik ish oqimi bilan uyg‘unlashtiring. Shablon SaaS paneli, bir xil kartochkalar va maqsadsiz gradientlardan qoching. Milliy bezaklar ixtiyoriy.
- Yangi ekran, komponent yoki vizual qayta dizayn uchun referenslar, badiiy yo‘nalish va desktop hamda mobil/Telegram Mini App o‘lchamlariga mos, sezilarli o‘zgargan har ekran uchun 2–3 preview tayyorlang. Dizayn egasi prototipni aniq tasdiqlagach, uni referens sifatida saqlab, asosiy frontendga integratsiyani boshlang. Tasdiqlangan kompozitsiya, effekt yoki animatsiyadan jiddiy chetga chiqish uchun rozilik oling.
- Tasdiqlangan konseptga mos sahifalarda interaktiv Three.js sahnasi, cinematic hero, parallax, fizikaga mos o‘tishlar va foydali mikrointeraksiyalarni qo‘llang. PixiJS, Three.js, GSAP, CSS yoki mavjud vositani arxitektura va o‘lchangan ehtiyojga qarab tanlang; avval rad etilgan Liquid Glass tajribasini egasi yangi qaror bermaguncha qayta kiritmang. Ortiqcha kutubxona qo‘shmang.
- GPU yukini mobil qurilmada o‘lchang. Og‘ir sahnalarni kech yuklang, sifat va piksel zichligini moslang, fondagi yoki ko‘rinmaydigan animatsiyani to‘xtating. WebGPU ishlatilsa WebGL fallback, GPU sahnasi ishlamasa statik tasvir bering. `prefers-reduced-motion` va foydalanuvchi sozlamalarini hurmat qiling. Telegram safe area, sensorli boshqaruv, klaviatura fokusi va asosiy amallarning ochiqligini tekshiring. ECLIPSE uchun `DESIGN.md`dagi budjetlar amal qiladi.
- Mini App JS/CSS o‘zgarsa `index.html`dagi tegishli `?v=<N>`ni yangilang. CSP uchun hodisalarni `data-action` orqali `ui-bind.js`da bog‘lang. Inline `onclick` ishlatmang. Himoyalangan fayllarni `downloadTaskAttachment` namunasi bo‘yicha avtorizatsiyali `fetch` va `Blob` bilan yuklang.

## Tekshiruv va operatsion chegaralar

- Backend o‘zgarishida tegishli Maven testlarini bajaring. Windows’da `.\mvnw.cmd test "-Dtest=TaskServiceTest"`, Linux/macOS’da `./mvnw test -Dtest=TaskServiceTest` namunasidan foydalaning. To‘liq CI tekshiruvi `.github/workflows/ci.yml`dagi `./mvnw -B clean verify` orqali H2, profil va PostgreSQL Testcontainers testlarini qamrab oladi.
- DTO, controller yoki Swagger annotatsiyasi o‘zgarsa, `OpenApiDocumentationTest` orqali `docs/openapi.json`ni generatsiya qiling va CI’dagi `oasdiff` tekshiruvi bilan `swagger-v1.json`ga nisbatan orqaga moslikni tekshiring. Eksport skriptlari `scripts/export-openapi.sh` va `scripts/export-openapi.bat`.
- Frontend o‘zgarishida Playwright orqali desktop va mobil o‘lchamlarda tegishli oqimlarni tekshiring. Vizual ishda haqiqiy skrinshotlarni tasdiqlangan maket bilan solishtiring, tafovutlarni tuzating va qayta tekshiring. Render’dagi umumiy Swagger, Postman, Mini App va STOMP sinovlari uchun ajratilgan test hisoblari, `API Test` workspace’i va Telegram test chatidan foydalaning.
- Ta’sirlangan yo‘llarda xavfsizlik, regressiya va unumdorlikni tekshiring. Yakunda bajarilgan testlar va natijalarini yozing. Bajarilmagan sinovlar uchun sababni ayting. Faqat hujjat o‘zgarsa, tegishli diff va havolalarni tekshiring.
- `master` — backend va embedded `/app/` uchun Render sinov deployi branchi. Egasi boshqa ko‘rsatma bermasa, tasdiqlangan o‘zgarishlarni ajratilgan sinov branch/PR orqali tayyorlang; mavjud worktree va boshqa mahalliy o‘zgarishlarni asrang.
- Tasdiqlangan ishni yakunlagach, tegishli avtomatik testlar va `git diff --check` muvaffaqiyatli o‘tganda faqat topshiriqqa tegishli fayllarni commit qiling. Sinov branchiga push va PR; aynan shu commit CI yashil bo‘lgach masterga merge, sinov deployini tekshirish. Qizil CI bilan merge/deploy qilmang. Faqat tahlil yoki maslahat so‘ralganda hech narsa yubormang; ommaviy reliz, xavfli reset yoki doiradan tashqari amallar alohida kelishiladi.
- Pushdan oldin `origin` manzili, joriy branch, masofadagi `master` holati va Render backend servisining `master`ga ulanganini tekshiring. Boshqa ishlarni saqlang, force push qilmang. Test xatosi yoki hal qilinmagan ziddiyat bo‘lsa, pushdan oldin bartaraf eting.
- Render’da avtomatik deploy yoqilgan bo‘lsa, master yangilanishi sinov deployini boshlaydi. Takroriy deploy boshlamang. O‘chiq bo‘lsa, tasdiqlangan sinov deployi uchun CI’dan o‘tgan release commitni chiqaring. CI, Render holati, jonli SHA, health check va tegishli funksional sinov natijasini tekshiring; egasi kuzatuvni o‘z zimmasiga olgan bo‘lsa, tasdiqlangan CI va deploy havolasini bering, tekshirilmagan jonli holatni aniq belgilang. 2027-yilda yoki birinchi haqiqiy foydalanuvchidan oldin, qaysi biri avval bo‘lsa, yopiq sinov qoidalarini egasi bilan qayta ko‘rib chiqing.
- Secret, token va API key’larni log, chat yoki repo fayllariga yozmang. MCP ulanish sozlamalarini Git’dan tashqaridagi tegishli vosita konfiguratsiyasida saqlang.
- Tashqi fayl yoki ZIP’dan o‘zgarish olishda avval tarkibni tekshiring. Joriy `git status` va diffni oldin/keyin solishtiring. `application.yml`dagi PostgreSQL `database-platform` va `hibernate.dialect`, `application-prod.yml`, `application-test.yml`, `Dockerfile` va `render.yaml`ni tekshiring.
- Windows’da Python yo‘lini `where.exe python` bilan tekshiring yoki haqiqiy interpreter yo‘lini bering. Murakkab Python kodini alohida `.py` faylga yozing. Vaqtinchalik skript, log va utilitalarni `%TEMP%` yoki Git’dan chiqarilgan `.gemini/scratch/`da saqlang va ish tugagach tozalang.
