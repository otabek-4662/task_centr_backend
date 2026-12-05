# Swagger/OpenAPI ish holati

## Bajarilgan bosqichlar

- **1-bosqich yakunlandi.** [Audit](01-audit.md) 33 REST controllerda 165 handler, aliaslar bilan 168 HTTP marshrut, 6 STOMP handler va bitta REST advice qayd etdi.
- **2-bosqich yakunlandi.** [Reja](02-plan.md) manba bo‘yicha tekshiruvlar, P1–P3 navbati va 4-bosqichning yettita partiyasini qamraydi. Tekshiruv joriy manba va saqlangan OpenAPI snapshotlariga tayandi. Backend ishga tushirilmadi va testlar bajarilmadi.

## Qabul qilingan qarorlar

- `GET /api/invitations/me` autentifikatsiya talab qiladi. `SecurityConfig` da aniq GET matcher ochiq `/api/invitations/*` matcheridan oldin turadi. `GET /api/invitations/{token}` ommaviy qoladi.
- `legacy` faqat deprecated operatsiyalarni ko‘rsatadi. `TaskDirectController` klassidan `@Deprecated` olinadi, eski `GET /api/tasks/{id}` metodida saqlanadi. `GET /api/tasks/{id}/details` faol `app` guruhida ko‘rinadi.
- Tag nomlari qisqa, inglizcha va qavssiz (`Files`, `Config`). Tavsiflar o‘zbekcha. Yangi `operationId`lar `TaskController` uslubida yoziladi.
- Login/register javobida `data.token`, refresh javobida `data.accessToken` ishlatilishi `@Schema` tavsiflariga yoziladi. `data.refreshToken` refresh javobida yangilanadi. Amaldagi URL, JSON maydon nomlari va HTTP statuslari saqlanadi.
- `ApiError` xato javobining manbasi. `GlobalExceptionHandler` va JSON serializatsiyasi saqlanadi. Rejada OpenAPI’dagi `ErrorResponse` va `ApiError` nomlarini saqlab, ikkalasini bitta sxemaga moslashtirish ko‘zda tutilgan. Sxema ixtiyoriy `fieldErrors[{field,message}]`, `data`, `retryAfterSeconds` va `maskedReceiverEmail`ni qamraydi.
- `RULES.md` bo‘yicha prod UI va JSON standartini `${SWAGGER_ENABLED:false}`ga o‘tkazish 3-bosqichga kiritildi. Dev Swagger yoqilgan holda qoladi.

## Manbadan tasdiqlangan topilmalar

- Mini App create formasi `index.html:763` → `ui-bind.js:191–192` → `app.js:2122–2124,444` zanjiri orqali `POST /api/workspaces/{workspaceId}/tasks`ni chaqiradi. V2 boshqa request va response DTO’larini ishlatadi.
- Prod konfiguratsiyasida `SWAGGER_ENABLED` standarti hozir `true`. Render’dagi amaldagi override va tashqi UI holati tekshirilmagan.
- Chat tarixi va workspace activity standarti 30, tegishli task ro‘yxatlari va chat qidiruvi 20. `ChatController` umumiy qidiruvda `query`, public/direct qidiruvda `q` ishlatadi.
- Task list matnidagi `directionId`, `labelId`, `isArchived` `TaskFilterRequest`da yo‘q. `sprintId` Swagger’da yashirilgan. `includeArchived` amaldagi parametr.

## Qaror kutilmoqda

- Mini App ishlatadigan workspace task yaratish yo‘lini asosiy deb ko‘rsatish va `POST /api/v2/workspaces/{workspaceId}/tasks`ni deprecated deb belgilash.
- Swagger UI menyusini `app` va `legacy` bilan cheklash. `0-all` CI snapshot uchun kerak, beshta domen JSON manzili saqlanishi taklif qilindi.

## Keyingi qadam

- Reja `codex/deploy-eclipse` ishchi nusxasidagi audit hisobiga tayangan. `master`dagi `2523513` va `3159be0`dan keyin amaldagi OpenAPI shartnomasi hamda controller partiyalarini qayta tekshiring.
- 3-bosqichda tasdiqlangan auth, prod Swagger, guruh filtrlari va umumiy OpenAPI sxemalarini tuzatish. 4-bosqichda 33 REST controllerni reja partiyalari bo‘yicha hujjatlash va `docs/WEBSOCKET.md`ni yozish.
