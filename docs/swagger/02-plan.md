# Swagger/OpenAPI rejasi — 2-bosqich

Maqsad — frontend dasturchisi Swagger’dan endpoint, auth va javob shartnomasini aniqlay olishi. Hisob [1-bosqich auditi](01-audit.md)dan olindi.

> Reja `codex/deploy-eclipse` ishchi nusxasiga tayangan. Keyin `master`da `2523513` eski `TaskChecklistController`ni olib tashladi, `3159be0` OpenAPI hujjatlarini yangiladi. Keyingi bosqichdan oldin reja bandlari va partiyalarini joriy `master`ga solishtiring.

Bu bosqichdagi natija reja va [qarorlar qaydi](STATE.md). Keyingi bosqichlarda URL, JSON maydonlari va HTTP statuslari saqlanadi. Runtime’dagi tasdiqlangan istisnolar — takliflar uchun auth matcher tartibi va prod Swagger standarti.

## Manba bo‘yicha tekshiruvlar

### Prod Swagger va REST autentifikatsiyasi

- `application-prod.yml:16–20` da UI va JSON uchun `${SWAGGER_ENABLED:true}`. O‘zgaruvchi berilmasa, `SecurityConfig` Swagger UI va `/v3/api-docs/**` ga anonim kirishga ruxsat beradi. Bu prod’da API marshrutlari va sxemalarini ommaga ochishi mumkin. Render muhitidagi amaldagi override va UI holati tekshirilmagan.
- 3-bosqichda ikkala prod standartini `${SWAGGER_ENABLED:false}` qiling. `SwaggerSecurityProfileTest` prod standartida anonim UI va JSON yopiq, `SWAGGER_ENABLED=true` bilan ikkalasi ochiq ekanini tekshirsin. Dev profilida Swagger yoqilgan holda qoladi.
- `SecurityConfig.java:228` dagi ochiq `GET /api/invitations/*` matcheriga `/me` ham tushadi. Ochiq matcherdan oldin aniq `GET /api/invitations/me` uchun `authenticated()` qo‘ying. Ommaviy `GET /api/invitations/{token}` auth talab qilmaydi.
- 3-bosqichda `SecurityTest` anonim `/me` uchun 401, autentifikatsiyalangan foydalanuvchi uchun 200 va haqiqiy tokenli ommaviy taklifni anonim ko‘rishni tekshirsin. 4A/4B da generatsiyalangan OpenAPI’da `/me` uchun `bearerAuth`, ommaviy taklif, login va refresh uchun global Bearer’ni bekor qiluvchi `security: []` bo‘lsin.
- `AuthResponse` login va register uchun `data.token`ni, `TokenRefreshResponse` refresh uchun `data.accessToken`ni qaytaradi. Ikkalasi Bearer access JWT, `data.refreshToken` esa refresh body’siga yuboriladi va refresh javobida yangilanadi. 4A da `@Schema` tavsiflari, misollar va API kirish matnini aniqlashtiring. Maydon nomlari va v1 aliaslari saqlanadi.

### Xato javobi

- Runtime manbasi `dto/ApiError.java`. `OpenApiConfig` dagi qo‘lda yozilgan `ErrorResponse` ikki joyda takrorlangan, `maskedReceiverEmail` hamda `fieldErrors` element sxemasi yetishmaydi. `retryAfterSeconds` DTO’da `Long`, tavsifda `data` validatsiya xaritasidan tashqari 409 tafsilotlarini ham qamrashi kerak.
- 3-bosqichda `ErrorResponse` va mavjud `ApiError` OpenAPI nomlarini snapshot hamda generatsiyalangan mijozlar mosligi uchun saqlang. Ikkalasi `ApiError`dan olingan bitta sxema ta’rifidan foydalansin. Umumiy xato javoblari `ErrorResponse`ga havola qilishda davom etadi. O‘zgarish `OpenApiConfig` va OpenAPI testlariga tegishli.
- `timestamp` UTC `date-time`, `status` integer, `success` false. `error`, `message`, `path`, `code` va `errorCode` string. Ixtiyoriy `fieldErrors` — `{field, message}` obyektlari massivi, `data` — xato turiga bog‘liq obyekt, `retryAfterSeconds` — `int64`, `maskedReceiverEmail` — string. Null maydonlar JSON’dan chiqariladi.
- 400 uchun validatsiya xaritasi va `fieldErrors`, 403 uchun `INVITE_EMAIL_MISMATCH` hamda niqoblangan email, 409 uchun to‘qnashuv tafsiloti, amaldagi 429 javoblari uchun `Retry-After` headeri va qaytadigan joyda `retryAfterSeconds`ni hujjatlang. `GlobalExceptionHandler` va serializatsiya amaldagi shaklda qoladi.

### Pagination va qidiruv

- `page` 0 dan boshlanadi, `size` sahifa hajmi, `sort=field,asc|desc` saralash. 3-bosqichda `OpenApiConfig` global `size=20` va `createdAt,desc` misollarini majburan yozishni to‘xtatsin. 4-bosqichda `@PageableDefault` yoki `@RequestParam` bo‘yicha har operatsiyada OpenAPI `schema.default` va mos misolni tekshiring.
- `page=0,size=20,sort=createdAt,desc` — workspace va task ro‘yxatlari, task activity va chat qidiruvi. `page=0,size=30,sort=createdAt,desc` — public/direct chat tarixi va workspace activity. Commentlar `20,createdAt,asc`, user va admin user ro‘yxati `20,name,asc`. Sprint backlog parametrlari `page=0,size=20`.
- `ChatController`da `GET /api/chat/search?query=…` barcha ko‘rinadigan xabarlarni qidiradi. `GET /api/chat/public/search?q=…` va `GET /api/chat/direct/{otherUserId}/search?q=…` uchun majburiy parametr `q`. 4G da aynan shu nomlar va misollar hujjatlanadi.
- `TaskController.java:45` tavsifidan DTO’da yo‘q `directionId`, `labelId`, `isArchived` va Swagger’da yashirilgan `sprintId`ni olib tashlang. 4C da `TaskFilterRequest` bo‘yicha `includeArchived`, `search` (`q` aliasi), `status`, `columnId`, `priority`, `assigneeId`, `assignedToMe` va ko‘rinadigan boshqa parametrlarni tavsiflang.

### Task create, guruhlar va taglar

- `rg` zanjiri: `static/app/index.html:763` (`data-action="save-task"`) → `ui-bind.js:191–192` (`saveTask`) → `app.js:2122–2124` (ID bo‘lmasa `POST endpoints.tasks(workspaceId)`) → `app.js:444`. Mini App’dagi asosiy create — **`POST /api/workspaces/{workspaceId}/tasks`** (`TaskCreateRequest` → `TaskDto`).
- Taklif — `TaskControllerV2.createTaskV2` dagi `POST /api/v2/workspaces/{workspaceId}/tasks`ni 4C da deprecated deb belgilang. U `TaskCreateRequestV2` → `TaskResponseV2` ishlatadi. Rozilikdan keyin farqlar va asosiy URL ko‘rsatiladi, V2 marshruti hamda javobi saqlanadi. Tashqi V2 iste’molchilari bu tekshiruvda aniqlanmagan.
- `app` — frontend uchun faol operatsiyalar. `legacy` — faqat `@Deprecated` metod yoki klassdagi ko‘rinadigan operatsiyalar. 3-bosqichda `OpenApiConfig` da shu filtrlarni moslang. `TaskDirectController` klassidan `@Deprecated`ni oling, `GET /api/tasks/{id}` metodida saqlang. `GET /api/tasks/{id}/details` (`TaskDetailsDto`) `app`da ko‘rinsin.
- `0-all` — `OpenApiDocumentationTest` va CI snapshot uchun kerak. U faol va deprecated operatsiyalarni qamraydi. `1-auth-users`, `2-workspaces`, `3-tasks-board`, `4-sprints`, `5-chat-more` UI navigatsiyasida `app` taglarini takrorlaydi. `ContactController` va `TaskDependencyController` mos domen filtrlariga kiritilmagan.
- Taklif — Swagger UI menyusida `app` va `legacy`ni ko‘rsating, `0-all` va beshta domen JSON manzillarini saqlang. Qaror 3-bosqichdagi UI menyusiga taalluqli. Mavjud guruh URL’lari va CI integratsiyasi saqlanadi.
- Tag nomlari qisqa, inglizcha va qavssiz. `Files` va `Config` nomlari `OpenApiConfig` hamda controller annotatsiyalarida bir xil bo‘lsin. Tavsiflar o‘zbekcha. Yangi `operationId`lar `TaskController` uslubida, mavjud ID’lar saqlanadi.

### STOMP hujjati

- 4G da `docs/WEBSOCKET.md` yarating. `WebSocketConfig`dan `/ws` native/SockJS handshake, `/app` SEND prefiksi, `/topic` va `/queue` broker prefikslari hamda `/user` obunalarini yozing. STOMP shartnomasi shu hujjatda yuritiladi.
- CONNECT uchun `Authorization: Bearer <access JWT>` misoli, qayta ulanishda amaldagi token va qayta obuna bo‘lish, SEND/SUBSCRIBE autentifikatsiyasi va workspace kanalining a’zolik talabini kiriting.
- Oltita SEND yo‘lini JSON misoli va majburiy maydonlari bilan yozing. `/app/chat.public` va `/app/chat.direct` uchun tegishli request DTO, `/app/chat.read` va `/app/chat.delete` uchun `messageId`, `/app/chat.typing` uchun `recipientId` va `public`, `/app/chat.edit` uchun `messageId` va `content`.
- SUBSCRIBE jadvalida `/topic/public-chat`, `/topic/public-chat-events`, `/topic/presence`, `/topic/typing`, `/topic/workspace/{workspaceId}` hamda `/user/queue/{private-chat,chat-events,typing,notifications,errors}`ni alohida manzillar sifatida tushuntiring. Har biriga manba kodi bo‘yicha jo‘natuvchi, auditoriya va payload misolini bering. `/user/queue/errors` uchun validatsiya xabari matnini ko‘rsating.

## Kamchiliklar va bajarish navbati

| Ustuvorlik | Kamchilik | Fayl va bosqich |
|---|---|---|
| P1 | `/invitations/me` anonim matcherga tushadi. Ommaviy taklif va ochiq auth amallari Swagger’da Bearer bilan ko‘rinadi. | 3 — `SecurityConfig.java`, `SecurityTest.java`. 4A/4B — `AuthController.java`, `AuthV1LegacyController.java`, `WorkspaceInvitationController.java`, `OpenApiDocumentationTest.java`. |
| P1 | Login va refresh access JWT’ni turli JSON maydonlarida qaytaradi. | 4A — `AuthResponse.java`, `TokenRefreshResponse.java`, `OpenApiConfig.java`. |
| P1 | Xato sxemasi validatsiya va taklif emaili nomuvofiqligi uchun frontendga kerakli maydonlarni to‘liq ko‘rsatmaydi. | 3 — `OpenApiConfig.java`, `OpenApiDocumentationTest.java`. |
| P1 | Faol `/details` `app`dan tushib qolgan va ikki create shartnomasidan qaysi biri asosiyligi ko‘rsatilmagan. | 3 — `TaskDirectController.java`, `OpenApiConfig.java`, `OpenApiDocumentationTest.java`. 4C — `TaskController.java`, `TaskControllerV2.java` (V2 belgisi qarorga bog‘liq). |
| P1 | Task list tavsifi mavjud bo‘lmagan filtrlarni va Swagger’da yashirilgan `sprintId`ni va’da qiladi. | 4C — `TaskController.java`, `TaskFilterRequest.java`. |
| P2 | Prod profilida Swagger UI va JSON standart holatda anonim ochilishi mumkin. | 3 — `application-prod.yml`, `SwaggerSecurityProfileTest.java`. |
| P2 | Global pagination misoli 30 hajmli tarix va endpointga xos sort bilan mos kelmaydi. Qidiruvda `q` va `query` turli yo‘llarda ishlatiladi. | 3 — `OpenApiConfig.java`. 4A–4G — pagination’li controllerlar, qidiruv uchun 4G — `ChatController.java`. |
| P2 | STOMP ulanish, obuna va payload shartnomalari bitta joyda hujjatlanmagan. | 4G — `docs/WEBSOCKET.md`. |
| P3 | Domen menyusi va ayrim tag nomlari navigatsiyani chalkashtiradi. | 3 — `OpenApiConfig.java`, `application.yml` (menyu qarorga bog‘liq). 4F/4G — `ConfigController.java`, `FileController.java`. |

## 4-bosqich partiyalari

| Partiya | Domen va controllerlar (REST handler soni) | Controller / handler |
|---|---|---:|
| 4A | Auth, profil, kontaktlar — AuthController (6), AuthV1LegacyController (6), TelegramAuthController (2), UserController (10), ContactController (3) | 5 / 27 |
| 4B | Workspace, kalendar, taymer — WorkspaceController (5), WorkspaceMemberController (4), WorkspaceInvitationController (17), CalendarController (2), FocusTimerController (3) | 5 / 31 |
| 4C | Task va Kanban yadrosi — TaskController (15), TaskControllerV2 (1), TaskDirectController (2), BoardController (2), ColumnController (7) | 5 / 27 |
| 4D | Task tasnifi va checklist — DirectionController (4), LabelController (4), TaskChecklistController (4), TaskChecklistDirectController (4) | 4 / 16 |
| 4E | Task bog‘liqligi, tarixi va ilovalari — TaskDependencyController (3), TaskActivityController (2), CommentController (4), AttachmentController (4) | 4 / 13 |
| 4F | Sprint, hisobot va boshqaruv — SprintController (12), ReportController (2), ExportController (2), AdminController (11), ConfigController (1) | 5 / 28 |
| 4G | Chat, fayl va integratsiyalar — ChatController (15), NotificationController (3), FileController (3), WebhookController (1), TelegramWebhookController (1) | 5 / 23 |
| **Jami** | **Task va Kanban (4C–4E) 56, Workspace 26, kalendar va taymer 5, Auth 27, sprint/hisobot/eksport 16, admin/config 12, chat/bildirishnoma/fayl 21, webhook 2** | **33 / 165** |

Aliaslar bilan audit hisobi 168 HTTP marshrut. `ChatWebSocketController` (6 STOMP handler) 4G hujjatiga manba, `GlobalExceptionHandler` esa xato sxemasi uchun manba.

## Qabul tekshiruvlari

- **3-bosqich.** Profil va matcher testlari. OpenAPI guruhlari bo‘yicha `legacy`dagi har bir operation `deprecated: true`, `app`da `/details` bor, eski `GET /api/tasks/{id}` yo‘q, `0-all`da ikkalasi bor. `@Hidden` marshrutlar uchun amaldagi ko‘rinish saqlanadi.
- **4-bosqich.** Har partiyada request/response, auth, validatsiya, real status, pagination va deprecation shartnomasini manbaga solishtiring. 4E/4G multipart uchun majburiy binary `file` va amaldagi limitlarni tekshirsin. OpenAPI testi `security: []`, xato schema reference’lari va 20/30 standartlarini tasdiqlasin.
- Controller, DTO yoki Swagger annotatsiyasi o‘zgarganda `OpenApiDocumentationTest` bilan `docs/openapi.json`ni generatsiya qiling va CI’dagi `oasdiff` orqali `swagger-v1.json` bilan solishtiring. Bu bosqichda tekshiruv manba va snapshotlarga tayandi.

## Qaror talab qiladigan savollar

1. Mini App ishlatayotgan `POST /api/workspaces/{workspaceId}/tasks`ni asosiy deb ko‘rsatib, `POST /api/v2/workspaces/{workspaceId}/tasks`ni deprecated deb belgilaymizmi?
2. Swagger UI menyusida `app` va `legacy`ni qoldirib, `0-all` hamda beshta domen JSON manzilini saqlagan holda ularni menyudan yashiramizmi?
