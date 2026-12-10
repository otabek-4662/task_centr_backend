# Swagger/OpenAPI ish holati

## Bosqichlar

- 1-bosqich — [audit](01-audit.md). 2-bosqich — [reja](02-plan.md). Ikkalasi manba kodi va OpenAPI snapshotlariga tayangan.
- 3-bosqich yakunlandi. `/api/invitations/me` uchun auth matcheri umumiy taklif matcheridan oldin turadi. Prod Swagger standarti o‘chirildi.
- `TaskDirectController`da deprecation faqat `GET /api/tasks/{id}`da qoldi. `/details` `app` va `0-all` guruhlarida bor.
- OpenAPI’da global `size=20` va `createdAt,desc` misollari olib tashlandi. 429 uchun `Retry-After` hujjatlandi.

## Qarorlar

- Asosiy task create — `POST /api/workspaces/{workspaceId}/tasks`. V2 deprecation hujjati 4C doirasida. Joriy `master`da V2 allaqachon deprecated deb belgilangan.
- Swagger UI menyusida faqat `app` va `legacy`, boshlang‘ich guruh `app`. Springdoc avtomatik qo‘shadigan guruhlar UI konfiguratsiyasida filtrlanadi. `0-all`, beshta domen guruhi, `admin` va `task-workflow` ta’riflari hamda JSON manzillari saqlanadi.
- `legacy` faqat deprecated operatsiyalarni, `app` faol operatsiyalarni, `0-all` barcha ko‘rinadigan operatsiyalarni qamraydi.
- Tag nomlari qisqa, inglizcha va qavssiz (`Files`, `Config`). Tavsiflar o‘zbekcha. Yangi `operationId`lar `TaskController` uslubida.
- Login va register javobidagi `data.token` hamda refresh javobidagi `data.accessToken` — Bearer access JWT. `data.refreshToken` refresh javobida yangilanadi. Swagger access JWT uchun standart 7 kunni, refresh token uchun 30 kunni ko‘rsatadi.
- Ommaviy `GET /api/invitations/{token}` ochiq. `GET /api/invitations/me` autentifikatsiya talab qiladi.
- Prod Swagger UI va JSON standarti `${SWAGGER_ENABLED:false}`. Dev profilida ikkalasi ochiq.
- OpenAPI’dagi `ErrorResponse` va `ApiError` sxemalarining manbasi — `ApiError` DTO. Ixtiyoriy maydonlar qatorida `fieldErrors[{field,message}]`, `data`, `retryAfterSeconds` (int64) va `maskedReceiverEmail` bor.

## Tekshiruv

- H2 bilan `SecurityTest` 31/31, `SwaggerSecurityProfileTest` 3/3, `OpenApiDocumentationTest` 5/5. Profil sinovlari prod standarti, `SWAGGER_ENABLED=true` va dev holatlarini qamradi.
- `docs/openapi.json` test orqali yangilandi. `0-all`dagi 166 operatsiyaning URL, parametr nomlari va javob statuslari saqlandi. `ErrorResponse`ga DTO’dagi `maskedReceiverEmail` qo‘shildi.
- Audit snapshotidan joriy `master`gacha 165 → 166: `/api/admin/control` ostida 6 operatsiya qo‘shilgan, 4 legacy checklist operatsiyasi va `GET /api/me/tasks` chiqarilgan. `/details` avval ham `0-all`da bor edi. 3-bosqichda `0-all` soni 166 bo‘lib qoldi.
- CI’dagi `oasdiff` 1.40.0 `swagger-v1.json` bilan solishtirishda 0 xato va avvaldan mavjud 18 ogohlantirishni qaytardi.

## 4A

- Auth, Telegram Auth, Users va Contacts taglari ostida jami 28 HTTP operatsiyasi hujjatlandi. `UserController`da 9 handler bor. Rejada unga qo‘shib hisoblangan `GET /api/users/me/calendar-link` `CalendarController`ga tegishli.
- 16 ta auth POST operatsiyasida, shu jumladan logout va v1 aliaslarida, `security: []` bor. `GET /api/auth/me` Bearer talabini saqlaydi. Telegram v1 aliaslari mavjud URL va `operationId` bilan `legacy` guruhiga o‘tdi.
- `GET /api/users` uchun `page=0, size=20, sort=name,asc`. Shaxsiy vazifalarda amaldagi `createdAt,desc` saqlandi. Telegram ulash tokeni 15 daqiqa amal qiladi.
- Parolga oid so‘rov maydonlari faqat Swagger sxemalaridan yashirildi. Server ularni avvalgidek tekshiradi. Mijoz ishlatadigan access, refresh, tiklash, taklif va Telegram ulash tokenlari hujjatlandi.
- `POST /api/v1/auth/register` uchun amaldagi 201 javobi `docs/openapi.json`da hujjatlangan. `swagger-v1.json` tarixiy bazasida 200 ko‘rsatilgan. Joriy tavsifda registratsiya, Telegram orqali kirish va taklifni saqlash uchun 503 javobi ham bor.
- `lastSeenAt` va `expiresAt` amaldagi JSON’da siljishsiz ISO-8601 `LocalDateTime`. UTC siljishini qo‘shish JSON shartnomasini o‘zgartiradi. `AuthResponse.user` uchun snapshotdagi umumiy `UserDto` havolasi saqlandi.
- Operatsiyalar hisobi `0-all`da 166 → 166. Auditdagi 165 dan farq: 6 admin control operatsiyasi qo‘shilgan, 4 eski checklist operatsiyasi va `GET /api/me/tasks` chiqarilgan. `/details` oldindan `0-all`da bor edi.
- 4A tekshiruvi. `compile` va `OpenApiDocumentationTest` 5/5 o‘tdi. `oasdiff` 1.40.0 da 0 xato, 26 ogohlantirish bor. Oldingi snapshotga nisbatan 8 yangi ogohlantirish faqat parol maydonlarini yashirishdan chiqdi.
- OpenAPI diffida barcha URL, HTTP metod, status va `operationId`lar saqlandi. Telegram login javobining sxemasi amaldagi `ApiResponseAuthResponse` turiga bog‘landi.
- Render servisida Auto-Deploy `On Commit` bo‘lgani uchun 4A commit tanasiga `[skip render]` qo‘shildi.

## 4A tuzatishi

- `LoginRequest.password`, `RegisterRequest.password`, `ResetPasswordRequest.newPassword` hamda `ChangePasswordRequest.oldPassword` va `newPassword` OpenAPI sxemasiga qaytarildi. Tiklash tokeni bilan birga oltita maydon `required`, `writeOnly` va `format: password` bo‘lib ko‘rinadi. Parol va tiklash tokeniga misol berilmagan.
- Ro‘yxatdan o‘tish paroli uchun `minLength: 6`, ikki `newPassword` uchun `minLength: 6` va `maxLength: 100` tasdiqlandi. Qolgan sxemalar, URL va javob statuslari saqlandi. Javob sxemalarida parol va parol hashi ko‘rinmaydi.
- Boshqa yashirilgan so‘rov maydonlari: `TaskCreateRequest.sprintId`, `TaskUpdateRequest.sprintId` va `TaskFilterRequest`dagi `sprintId`, `isOverdue`, `dueToday`, `dueThisWeek`, `currentUserId`, `endOfWeek`, `today`. Barchasi avvalgi holatida.
- `SendDirectMessageRequest.isValidMessage()` va `SendPublicMessageRequest.isValidMessage()` yashirilgan validatsiya metodlari.
- `compile` va `OpenApiDocumentationTest` (5/5) o‘tdi. Test `docs/openapi.json`ni yangiladi. `swagger-v1.json` bilan `oasdiff` 1.40.0 tekshiruvida 0 xato va 18 ogohlantirish qoldi. 8 ta `request-property-removed` ogohlantirishi yo‘qoldi.
- Git qoidalariga har bir commit xabarida `[skip render]` bo‘lishi qo‘shildi.

## 4-bosqich uchun qaydlar

- Registratsiya kontrakti tuzatilgach, CI’dagi `oasdiff` tekshiruvi `POST /api/v1/auth/register` uchun tarixiy 200 javobi olib tashlanganini bitta xato sifatida qayd etadi. Avvalgi 18 ogohlantirish ham mavjud. MockMvc sinovida ushbu yo‘l 201 va token qaytaradi.
- Chat tarixi va workspace activity sahifasi standarti 30. Task ro‘yxatlari va chat qidiruvida 20. Umumiy chat qidiruvida `query`, public/direct qidiruvda `q` ishlatiladi.
- Task list tavsifidagi `directionId`, `labelId`, `isArchived` `TaskFilterRequest`da yo‘q. `sprintId` Swagger’da yashirilgan. `includeArchived` amaldagi parametr.
- `task-workflow` izohi to‘liq JSON tavsifining `/v3/api-docs/0-all` manzilini ko‘rsatadi.
- 4-bosqich partiyalarini `master`dagi `2523513` va `3159be0` o‘zgarishlari bilan solishtiring. STOMP shartnomasi 4G da `docs/WEBSOCKET.md` ga yoziladi.
