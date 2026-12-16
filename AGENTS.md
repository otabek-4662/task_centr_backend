@C:\Users\Bekmurod\.codex\RTK.md

# CHOYLASHAMIZ — AGENTS.md

## Kontekst va ish doirasi

- Ish boshida [loyiha xaritasi](docs/PROJECT_MAP.md) va joriy `git status`ni o‘qing. Paket `com.taskcenter`, backend Java 17, Spring Boot 3.2.5, Maven Wrapper, PostgreSQL va Flyway asosida ishlaydi. Telegram Bot, REST, STOMP va `src/main/resources/static/app/` dagi veb/Mini App shu loyihada.
- Mahsulot talablari uchun [PRODUCT.md](PRODUCT.md), ECLIPSE Kanban mavzusi uchun [DESIGN.md](DESIGN.md), ishga tushirish uchun [README.md](README.md), xavfsizlik siyosati uchun [SECURITY.md](SECURITY.md)ni o‘qing. Versiyalarni `pom.xml` va `.mvn/wrapper/maven-wrapper.properties`dan, amaldagi xatti-harakatni kod, migratsiya va testlardan tekshiring.
- Endpoint, metod va ustun nomlarini manbadan tasdiqlang. Vazifa ustuni `tasks.column_id` orqali, tugallanganligi `board_columns.is_done` orqali aniqlanadi. `chat_messages`da `workspace_id` yo‘q. Xabarlar `PUBLIC` yoki `DIRECT` bo‘lib, `sender_id` va `recipient_id` ishlatiladi.
- Yangi controller, service, entity yoki Flyway migratsiyasi qo‘shilganda `scripts/generate-project-map.py` orqali xaritani yangilang. Foydalanuvchining joriy o‘zgarishlarini saqlang, tahrirlarni topshiriq doirasida tuting.

## MCP vositalari

Avval joriy sessiyada vosita, kirish huquqi va to‘g‘ri loyiha mavjudligini tekshiring. Kerakli vosita ishlamasa, aniq to‘siqni va ishlatilgan muqobil yo‘lni qayd eting. Taxminiy natijani tekshirilgan deb yozmang.

| Vosita | Qo‘llanishi va muqobil yo‘l |
| --- | --- |
| IntelliJ MCP | Simvollar, chaqiruvlar, IDE diagnostikasi va xavfsiz refactoring. Zaruratda `rg`, Git va Maven Wrapper ishlating. |
| Context7 | Kutubxona ID sini toping va loyihadagi versiyaga mos rasmiy hujjatni tekshiring. Versiya mosligi noaniq bo‘lsa, ishlab chiqaruvchining versiyalangan hujjatiga o‘ting. |
| GitHub | CI, PR, commit va issue bo‘yicha dalillar. Xatoda check-run annotatsiyalari, Step Summary va CI artefaktlarini tekshiring. MCP ishlamasa, avtorizatsiyalangan `gh` yoki GitHub UI/API ishlating. Ichki loglarni ochiq paste servislariga yuklamang. |
| Supabase | Faqat vazifada ko‘rsatilgan ajratilgan Supabase test loyihasining read-only metama’lumotlari va advisor natijalari. Ilova sxemasining jonli auditi uchun quyidagi lokal PostgreSQL qoidasi amal qiladi. |
| Render | Ruxsatli servisning loglari, metrikalari va deploy holatini o‘qish. Zaruratda Render Dashboard/CLI. Production DB so‘rovlari taqiqlanadi. |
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
- Constructor injection ishlating. Sikl uchun `@Lazy` zarur bo‘lsa, uni konstruktor parametriga qo‘ying. API va STOMP kontraktlarini, shu jumladan legacy `/api/v1/**` mijozlarini saqlang. REST javoblarida mavjud `ApiResponse.success("ok", data)` va `GlobalExceptionHandler` orqali `ApiError` formatiga rioya qiling. Stack trace tashqi javobga chiqmasin. `POST`, `PUT`, `PATCH` JSON DTO’larini `@Valid @RequestBody` bilan tekshiring. REST va STOMP’da `User` entity o‘rniga tegishli DTO ishlating.
- JWT filtri Telegram `initData` autentifikatsiyasidan oldin ishlashini saqlang. JWT, Telegram HMAC, rol va workspace nazorati, rate limit, CORS/CSP, STOMP destination ruxsatlari hamda Swagger/OpenAPI kirish qoidalarini tegishli o‘zgarishlarda tekshiring.
- Katta ro‘yxatlarni DB darajasida `Pageable` bilan sahifalang. Takroriy o‘qishlarda `CacheConfig`ga mos `@Cacheable`ni qo‘llang. N+1 va Dekart ko‘paytmasini boshqarish uchun `@EntityGraph` bilan `@BatchSize(size = 25)` yoki ikki bosqichli ID pagination kabi mavjud yechimlarni tanlang. `CacheConfig`dagi tegishli Caffeine keshlarini o‘zgartirishdan keyin `CacheInvalidationService` yoki `@CacheEvict` bilan tozalang. DB vaqti uchun `AppTime.nowUtc()`, foydalanuvchi sanasi va cron uchun `Asia/Tashkent` (`AppTime.today()`) ishlating.
- Flyway’da faqat yangi `src/main/resources/db/migration/V<N>__*.sql` qo‘shing. Keyingi versiya va sxemani joriy migratsiya fayllari hamda JPA mapping bilan tasdiqlang. Indekslarda `IF NOT EXISTS`, trigger almashtirishda `DROP TRIGGER IF EXISTS`, faol yozuvlar indeksida `WHERE deleted_at IS NULL` ishlating. Flyway yoqilgan PostgreSQL Testcontainers testi uchun `LexoRankReorderPostgresIntegrationTest` namunasiga qarang.
- Render Free uchun `Dockerfile`, profillar va `render.yaml`dagi resurs budjetiga rioya qiling. Hikari pool standarti 5 ta ulanish. Docker’dagi `MaxRAMPercentage=75` va `TieredStopAtLevel=1` sozlamalarini hisobga oling. Telegram, Brevo va S3 HTTP chaqiruvlarini DB tranzaksiyasidan tashqarida bajaring. Production’da `STORAGE_TYPE=db` va efemer diskni hisobga oling. `ByteArrayResource` bilan mos ishlang, MIME turini `MediaTypeFactory.getMediaType(resource)` orqali aniqlang. `resource.getFile()`ga tayanmang.
- Ilovaning jonli sxema tekshiruvi faqat lokal PostgreSQL’da `scripts/setup-readonly-db-user.sql` orqali tayyorlangan `readonly_agent` (`SELECT`, `default_transaction_read_only = on`) bilan bajariladi. MCP va agent vositalarida bevosita DDL/DML hamda production PostgreSQL ulanishi taqiqlanadi. Production connection stringini vositalarga bermang.

## Frontend va 3D

- Choylashamiz vizual yo‘nalishi — Cinematic UI, Spatial UI va Visual Maximalism. Premium badiiy yo‘nalish, ijodiy tipografika, dinamik yorug‘lik, fazoviy chuqurlik va o‘zbekona identifikatsiyani ravon o‘zbek tili hamda kundalik ish oqimi bilan uyg‘unlashtiring. Shablon SaaS paneli, bir xil kartochkalar va maqsadsiz gradientlardan qoching. Milliy bezaklar ixtiyoriy.
- Yangi ekran, komponent yoki vizual qayta dizayn uchun referenslar, badiiy yo‘nalish va desktop hamda Telegram Mini App o‘lchamlariga mos prototip tayyorlang. Dizayn egasi prototipni aniq tasdiqlagach, uni referens sifatida saqlab, asosiy frontendga integratsiyani boshlang. Tasdiqlangan kompozitsiya, effekt yoki animatsiyadan jiddiy chetga chiqish uchun rozilik oling.
- Tasdiqlangan konseptga mos sahifalarda interaktiv Three.js sahnasi, cinematic hero, parallax, fizikaga mos o‘tishlar va foydali mikrointeraksiyalarni qo‘llang. Three.js, GSAP, CSS yoki mavjud vositani arxitektura va o‘lchangan ehtiyojga qarab tanlang. Ortiqcha kutubxona qo‘shmang.
- GPU yukini mobil qurilmada o‘lchang. Og‘ir sahnalarni kech yuklang, sifat va piksel zichligini moslang, fondagi yoki ko‘rinmaydigan animatsiyani to‘xtating. WebGPU ishlatilsa WebGL fallback, GPU sahnasi ishlamasa statik tasvir bering. `prefers-reduced-motion` va foydalanuvchi sozlamalarini hurmat qiling. Telegram safe area, sensorli boshqaruv, klaviatura fokusi va asosiy amallarning ochiqligini tekshiring. ECLIPSE uchun `DESIGN.md`dagi budjetlar amal qiladi.
- Mini App JS/CSS o‘zgarsa `index.html`dagi tegishli `?v=<N>`ni yangilang. CSP uchun hodisalarni `data-action` orqali `ui-bind.js`da bog‘lang. Inline `onclick` ishlatmang. Himoyalangan fayllarni `downloadTaskAttachment` namunasi bo‘yicha avtorizatsiyali `fetch` va `Blob` bilan yuklang.

## Tekshiruv va operatsion chegaralar

- Backend o‘zgarishida tegishli Maven testlarini bajaring. Windows’da `.\mvnw.cmd test "-Dtest=TaskServiceTest"`, Linux/macOS’da `./mvnw test -Dtest=TaskServiceTest` namunasidan foydalaning. To‘liq CI tekshiruvi `.github/workflows/ci.yml`dagi `./mvnw -B clean verify` orqali H2, profil va PostgreSQL Testcontainers testlarini qamrab oladi.
- DTO, controller yoki Swagger annotatsiyasi o‘zgarsa, `OpenApiDocumentationTest` orqali `docs/openapi.json`ni generatsiya qiling va CI’dagi `oasdiff` tekshiruvi bilan `swagger-v1.json`ga nisbatan orqaga moslikni tekshiring. Eksport skriptlari `scripts/export-openapi.sh` va `scripts/export-openapi.bat`.
- Frontend o‘zgarishida Playwright orqali desktop va mobil o‘lchamlarda tegishli oqimlarni tekshiring. Vizual ishda haqiqiy skrinshotlarni tasdiqlangan maket bilan solishtiring, tafovutlarni tuzating va qayta tekshiring. Render’dagi umumiy Swagger, Postman, Mini App va STOMP sinovlari uchun ajratilgan test hisoblari, `API Test` workspace’i va Telegram test chatidan foydalaning.
- Ta’sirlangan yo‘llarda xavfsizlik, regressiya va unumdorlikni tekshiring. Yakunda bajarilgan testlar va natijalarini yozing. Bajarilmagan sinovlar uchun sababni ayting. Faqat hujjat o‘zgarsa, tegishli diff va havolalarni tekshiring.
- Foydalanuvchining doimiy ko‘rsatmasi bo‘yicha ushbu backend va uning ichidagi `/app/` uchun yagona ish va production branchi `master`. Mavjud `master` worktree’da ishlang. Yangi branch yoki qo‘shimcha worktree yaratmang.
- Foydalanuvchi joriy topshiriqda boshqacha ko‘rsatma bermasa, o‘zgarish so‘ralgan ishni yakunlagach, tegishli testlar va `git diff --check` muvaffaqiyatli o‘tganda faqat topshiriqqa tegishli fayllarni commit qiling va `origin/master`ga push qiling. Bu commit, push va production deploy uchun doimiy ruxsat. Faqat tahlil yoki maslahat so‘ralganda hech narsa yubormang.
- Pushdan oldin `origin` manzili, joriy branch, masofadagi `master` holati va Render backend servisining `master`ga ulanganini tekshiring. Boshqa ishlarni saqlang, force push qilmang. Test xatosi yoki hal qilinmagan ziddiyat bo‘lsa, pushdan oldin bartaraf eting.
- Render’da avtomatik deploy yoqilgan bo‘lsa, push production deployni boshlaydi. Takroriy deploy boshlamang. O‘chiq bo‘lsa, CI’dan o‘tgan aynan shu SHA’ni productionga chiqaring. CI, Render holati, jonli SHA, health check va tegishli funksional sinov natijasini tekshirib, foydalanuvchiga xabar bering.
- Secret, token va API key’larni log, chat yoki repo fayllariga yozmang. MCP ulanish sozlamalarini Git’dan tashqaridagi tegishli vosita konfiguratsiyasida saqlang.
- Tashqi fayl yoki ZIP’dan o‘zgarish olishda avval tarkibni tekshiring. Joriy `git status` va diffni oldin/keyin solishtiring. `application.yml`dagi PostgreSQL `database-platform` va `hibernate.dialect`, `application-prod.yml`, `application-test.yml`, `Dockerfile` va `render.yaml`ni tekshiring.
- Windows’da Python yo‘lini `where.exe python` bilan tekshiring yoki haqiqiy interpreter yo‘lini bering. Murakkab Python kodini alohida `.py` faylga yozing. Vaqtinchalik skript, log va utilitalarni `%TEMP%` yoki Git’dan chiqarilgan `.gemini/scratch/`da saqlang va ish tugagach tozalang.
