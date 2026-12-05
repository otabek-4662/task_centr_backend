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
- Login va register javobidagi `data.token` hamda refresh javobidagi `data.accessToken` — Bearer access JWT. `data.refreshToken` refresh javobida yangilanadi. Hujjat tavsiflari 4A da aniqlashtiriladi.
- Ommaviy `GET /api/invitations/{token}` ochiq. `GET /api/invitations/me` autentifikatsiya talab qiladi.
- Prod Swagger UI va JSON standarti `${SWAGGER_ENABLED:false}`. Dev profilida ikkalasi ochiq.
- OpenAPI’dagi `ErrorResponse` va `ApiError` sxemalarining manbasi — `ApiError` DTO. Ixtiyoriy maydonlar qatorida `fieldErrors[{field,message}]`, `data`, `retryAfterSeconds` (int64) va `maskedReceiverEmail` bor.

## Tekshiruv

- H2 bilan `SecurityTest` 31/31, `SwaggerSecurityProfileTest` 3/3, `OpenApiDocumentationTest` 5/5. Profil sinovlari prod standarti, `SWAGGER_ENABLED=true` va dev holatlarini qamradi.
- `docs/openapi.json` test orqali yangilandi. `0-all`dagi 166 operatsiyaning URL, parametr nomlari va javob statuslari saqlandi. `ErrorResponse`ga DTO’dagi `maskedReceiverEmail` qo‘shildi.
- Audit snapshotidan joriy `master`gacha 165 → 166: `/api/admin/control` ostida 6 operatsiya qo‘shilgan, 4 legacy checklist operatsiyasi va `GET /api/me/tasks` chiqarilgan. `/details` avval ham `0-all`da bor edi. 3-bosqichda `0-all` soni 166 bo‘lib qoldi.
- CI’dagi `oasdiff` 1.40.0 `swagger-v1.json` bilan solishtirishda 0 xato va avvaldan mavjud 18 ogohlantirishni qaytardi.

## 4-bosqich uchun qaydlar

- Chat tarixi va workspace activity sahifasi standarti 30. Task ro‘yxatlari va chat qidiruvida 20. Umumiy chat qidiruvida `query`, public/direct qidiruvda `q` ishlatiladi.
- Task list tavsifidagi `directionId`, `labelId`, `isArchived` `TaskFilterRequest`da yo‘q. `sprintId` Swagger’da yashirilgan. `includeArchived` amaldagi parametr.
- `task-workflow` JSON izohida eski `0-all` menyu bandi tilga olingan. `0-all` JSON manzili — `/v3/api-docs/0-all`.
- 4-bosqich partiyalarini `master`dagi `2523513` va `3159be0` o‘zgarishlari bilan solishtiring. STOMP shartnomasi 4G da `docs/WEBSOCKET.md` ga yoziladi.
