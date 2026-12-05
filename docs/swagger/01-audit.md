# Swagger/OpenAPI auditi — 1-bosqich

## Ko‘rinadigan skillar

| Manba yoki prefiks | Skill nomlari |
|---|---|
| Loyiha va foydalanuvchi | `animation-design`, `automated-testing`, `backend-architecture`, `browser-testing`, `code-review`, `design-system`, `frontend-design`, `impeccable`, `jira-product-expert`, `performance-optimization`, `production-ready`, `prompt-engineering`, `render-deployment`, `responsive-design`, `security-audit`, `token-saver`, `ui-ux-audit`, `uzbek-localization`, `web-design-guidelines` |
| Tizim | `imagegen`, `openai-docs`, `skill-creator`, `skill-installer` |
| `superpowers:` | `brainstorming`, `diagnosing-superpowers`, `dispatching-parallel-agents`, `executing-plans`, `finishing-a-development-branch`, `receiving-code-review`, `requesting-code-review`, `subagent-driven-development`, `systematic-debugging`, `test-driven-development`, `using-git-worktrees`, `using-superpowers`, `verification-before-completion`, `writing-plans`, `writing-skills` |
| Render (`app-6a624c56bfe081918f7544f7d58f6faf:`) | `render-background-workers`, `render-blueprints`, `render-cli`, `render-cron-jobs`, `render-debug`, `render-deploy`, `render-disks`, `render-docker`, `render-domains`, `render-env-vars`, `render-keyvalue`, `render-mcp`, `render-migrate-from-heroku`, `render-monitor`, `render-networking`, `render-postgres`, `render-private-services`, `render-sandboxes`, `render-scaling`, `render-static-sites`, `render-web-services`, `render-workflows` |
| `codex-security:` | `assess-patch-risk`, `attack-path-analysis`, `check-skills`, `cloud-findings`, `deep-security-scan`, `define-security-policy`, `finding-discovery`, `fix-finding`, `propose-security-hardening`, `publish-findings`, `resolve-dependency-alert`, `security-diff-scan`, `security-scan`, `threat-model`, `threat-model-visualize`, `track-findings`, `triage-finding`, `validation`, `verify-fix`, `vulnerability-writeup` |
| `data-analytics:` | `analyze-data-quality`, `answers-follow-up`, `build-dashboard`, `build-report`, `customize-data-plugin`, `design-kpis`, `index`, `jupyter-notebooks`, `kpi-reporting`, `market-sizing`, `metric-diagnostics`, `onboarding`, `product-business-analysis`, `publish-artifact-to-sites`, `validate-data`, `visualize-data` |
| Google Drive, Pages, Sites | `google-drive:{google-docs,google-drive,google-drive-comments,google-sheets,google-slides}`, `pages:{maintain-space,manage-schedules,organize-space,write-page}`, `sites:{sites,sites-remix}` |
| Hujjat va vizual vositalar | `documents:documents`, `pdf:pdf`, `presentations:Presentations`, `spreadsheets:{Spreadsheets,excel-live-control}`, `template-creator:template-creator`, `visualize:visualize`, `write-like-me:write-like-me`, `app-6a883213fb288191aa91f89a5db31f60:magicpath` |
| Muhit va ilovalar | `cloud-environment:{cloud-desktop,cloud-environment-runtime}`, `codex-app-tools:desktop-review`, `computer-use:computer-use`, `plugin-management:plugin-management`, `supabase:{supabase,supabase-postgres-best-practices}`, `work-pets:{create-pet,pets,update-pet}` |

- Auditda `code-review` topilmalarni manba bilan tekshirish uchun ishlatildi. `backend-architecture` Spring REST va API chegaralarini loyihalashga, `automated-testing` OpenAPI contract testlariga mos.
- Maxsus Spring/Swagger skilli ko‘rinmadi. Nomzod `springdoc-openapi` — springdoc’ning rasmiy hujjatlari va OpenAPI Initiative spetsifikatsiyasi asosida tayyorlanadigan mahalliy skill. U annotatsiya, auth, schema va generatsiyalangan spec’ni tekshirishni qamraydi. O‘rnatish bajarilmadi.

## Spring Boot va OpenAPI konfiguratsiyasi

- `pom.xml:7–8,87–89` — Spring Boot **3.2.5**, `springdoc-openapi-starter-webmvc-ui` **2.5.0**.
- `OpenApiConfig.java:20,104` — API metadata versiyasi 2.0.0, local va Render serverlari, global `bearerAuth`, `ErrorResponse` va `PageResponse`. Customizer umumiy 400/401/403/404/409/429/500 javoblari va parametr misollarini qo‘shadi.
- `OpenApiConfig.java:237–342` — `0-all`, `app`, `legacy`, `1-auth-users`, `2-workspaces`, `3-tasks-board`, `4-sprints`, `5-chat-more`. `app` Java `@Deprecated`ni filtrlab tashlaydi. `legacy` va `0-all` ikkalasi ham `/**` bilan ishlaydi.
- `application.yml:148` — UI `/swagger-ui.html`, taglar alfavit bo‘yicha, bo‘limlar yopiq, qidiruv, auth’ni saqlash va so‘rov vaqti yoqilgan. JSON `/v3/api-docs`, guruhlar `/v3/api-docs/{group}`.
- `application-dev.yml` — UI va API docs yoqilgan. `application-prod.yml` — ikkalasi `${SWAGGER_ENABLED:true}`ga bog‘liq. `application-test.yml`da springdoc override topilmadi.
- Saqlangan `docs/openapi.json`da 130 path va 165 operation, `swagger-v1.json`da 86 path va 118 operation. `OpenApiDocumentationTest` `0-all` guruhidan snapshot yozadi.

## Security, JWT va refresh

- REST stateless. `Authorization: Bearer <token>` access JWT uchun. Telegram filtri `X-Telegram-Init-Data`, `Authorization: tma …` yoki `initData` query parametrini ham qabul qiladi.
- `POST /api/auth/{register,login,refresh,logout,forgot-password,reset-password}` va `/api/v1/auth` aliaslari JWT talab qilmaydi. Login/register javobida `token` va `refreshToken`. Refresh body’da `refreshToken` yuboriladi, javobda `accessToken` va yangi `refreshToken` keladi. Access muddati standart 7 kun, refresh 30 kun va har ishlatishda yangilanadi.
- `SecurityConfig.java:223–261` — `OPTIONS /**`, `POST /api/{auth,v1/auth,webhooks}/**`, `GET /api/v1/config/public`, `GET /api/invitations/*`, `GET /api/calendar/feed/**`, `/favicon.ico`, `/ws/**` va `/actuator/health` ochiq. Swagger yoqilganda UI, API docs, swagger-resources va webjars ham ochiq. Mini App kirish yo‘llari va statik resurslari uchun GET/HEAD alohida ruxsatlangan.
- Boshqa API’lar autentifikatsiya talab qiladi. `/api/admin/**`, actuator metrics/prometheus, `workspaceId`siz `GET /api/users` va ayrim user o‘chirish amallari ADMIN uchun. Webhooklar va calendar feed o‘z imzo yoki token tekshiruviga ega.
- Snapshot login, refresh va taklifni ko‘rish operatsiyalarida Bearer talabini ko‘rsatadi. `GET /api/invitations/me` ochiq matcherga tushadi va servis `currentUser.getId()`ni o‘qiydi. Anonim HTTP javobi runtime’da tekshirilmadi.

## GlobalExceptionHandler javobi

- `ResponseEntity<ApiError>` — `timestamp` (UTC `Instant`), `status`, `error`, `message`, `path`, `success:false`, `code`, `errorCode`. `ApiError` null maydonlarni JSON’dan chiqarib tashlaydi.
- Validatsiyada `fieldErrors:[{field,message}]` va `data:{field:message}` qaytishi mumkin. `409`da `data` concurrency tafsilotini, `429`da `retryAfterSeconds` va `Retry-After` headerini, ayrim `403`larda `maskedReceiverEmail`ni qaytaradi.
- Handler 400/401/403/404/405/409/413/429/500 va `ResponseStatusException` statusini ishlatadi. OpenAPI’dagi qo‘lda yozilgan `ErrorResponse`da `maskedReceiverEmail` va `fieldErrors` element sxemasi ko‘rsatilmagan.

## TaskController va DTO annotatsiyalari

- `TaskController.java:30–282` — `@Tag("Tasks")`, `@SecurityRequirement("bearerAuth")`, 15/15 metodda `@Operation` va explicit `operationId`. Path va ayrim query parametrlarida `@Parameter`, filtr va pagination’da `@ParameterObject` bor. Metodlarda explicit `@ApiResponses` topilmadi.
- `TaskDto` va `TaskWorklogDto`da `@Schema` keng ishlatilgan. `TaskCreateRequest`, `TaskUpdateRequest`, `TaskWorklogCreateRequest`da `@Schema` va Bean Validation mavjud. `TaskReorderRequest`, `TaskAssignRequest`, `TaskFilterRequest`da ham `@Schema` bor, filtrning ayrim maydonlari yashirilgan.
- Create/update/patch/reorder/worklog body’lari `@Valid` bilan belgilanadi. Assign ixtiyoriy `userId` query parametrini yoki `@Valid`siz `TaskAssignRequest` body’ni oladi.

## Controllerlar domen bo‘yicha

Bir handler bir marta sanaldi. Aliaslar bilan **168 HTTP marshrut** bor. Telegram Auth ikki prefixga ulangan (+2), calendar feed `.ics` aliasiga ega (+1). `@Hidden` bo‘lgan 3 marshrut chiqarilganda, qolgan 165 marshrut saqlangan `docs/openapi.json` bilan mos.

| Domen | Controller (handler soni) | REST | STOMP |
|---|---|---:|---:|
| Auth, profil va kontaktlar | AuthController (6), AuthV1LegacyController (6), TelegramAuthController (2), UserController (10), ContactController (3) | 27 | 0 |
| Workspace | WorkspaceController (5), WorkspaceMemberController (4), WorkspaceInvitationController (17) | 26 | 0 |
| Task va Kanban | BoardController (2), ColumnController (7), DirectionController (4), LabelController (4), TaskController (15), TaskControllerV2 (1), TaskDirectController (2), TaskChecklistController (4), TaskChecklistDirectController (4), TaskDependencyController (3), TaskActivityController (2), CommentController (4), AttachmentController (4) | 56 | 0 |
| Sprint, hisobot va eksport | SprintController (12), ReportController (2), ExportController (2) | 16 | 0 |
| Chat, bildirishnoma va fayl | ChatController (15), ChatWebSocketController (6 STOMP), NotificationController (3), FileController (3) | 21 | 6 |
| Kalendar va taymer | CalendarController (2), FocusTimerController (3) | 5 | 0 |
| Admin va konfiguratsiya | AdminController (11), ConfigController (1) | 12 | 0 |
| Webhook | WebhookController (1), TelegramWebhookController (1) | 2 | 0 |
| Xatolar | GlobalExceptionHandler (0, `@RestControllerAdvice`) | 0 | 0 |
| **Jami 35 fayl** | **33 REST controller, 1 STOMP controller, 1 advice** | **165** | **6** |

## Bevosita JPA entity javoblari

- `@Entity` turlari va controller qaytish signaturalari bo‘yicha **0 ta**. `User` principal sifatida kiradi. `AttachmentController.downloadAttachment` ichida `Attachment` ishlatiladi va javobda `Resource` qaytadi.

## Takror va eski marshrutlar

- `AuthV1LegacyController` `/api/v1/auth` ostida 6 deprecated dublikatga ega. `TelegramAuthController` ikkala prefixda faol bo‘lgan `/telegram` va `/telegram/pending-invite` marshrutlarini taqdim etadi.
- `TaskDirectController` klassi deprecated. `GET /api/tasks/{id}` eski alias, `GET /api/tasks/{id}/details` alohida `TaskDetailsDto` qaytaradi va klass belgisi sabab `app`dan chetda qoladi.
- Eski `TaskChecklistController` (workspace URL, 4 deprecated metod) va `TaskChecklistDirectController` (task URL, 4 metod) birga mavjud. `TaskControllerV2` faqat create uchun, `TaskCreateRequestV2 → TaskResponseV2` shartnomasiga ega va deprecated belgilanmagan.
- `UserController` eski `/api/auth/me` va `/api/me/tasks` aliaslarini, `ColumnController` eski root PATCH reorder variantini saqlagan. `SprintController`dagi `/sprints/velocity` deprecated va `@Hidden`. `/api/v1/config/public` joriy config endpointi.

## Pagination, sort va filter

- `page` 0 dan boshlanadi, `size` sahifa hajmini, `sort=field,asc|desc` saralashni belgilaydi. Workspace tasklari uchun standart `size=20&sort=createdAt,desc`. Chat tarixida hajm 30, commentlarda saralash `createdAt,asc`, ayrim user ro‘yxatlarida `name,asc`. Sprint backlog `page=0` va `size=20`ni alohida oladi.
- Task filtri DTO’sida `search` (`q` alias), `status`, `columnId`, `priority`, `assigneeId`, `assignedToMe`, `includeArchived`, `workspaceId` bor. `issueType`, `sprintId`, `isOverdue`, `dueToday`, `dueThisWeek` va ichki maydonlar Swagger’da yashirilgan.
- Task list tavsifidagi `directionId`, `labelId`, `isArchived` DTO’da yo‘q, `sprintId` esa yashirilgan. Chat qidiruvida `query` va `q`, adminda `search`, sprint ro‘yxatida `status`, board’da `sprintId` va `doneLimit` ishlatiladi.

## Multipart va WebSocket

- `POST /api/tasks/{taskId}/attachments` (201) va `POST /api/files/upload` (200) majburiy binary `file`ni `multipart/form-data` orqali oladi. Limitlar bitta fayl uchun 10 MB, so‘rov uchun 15 MB.
- HTTP handshake `/ws`da (native WebSocket va SockJS), STOMP CONNECT JWT bilan. SEND manzillari `/app/chat.public`, `/app/chat.direct`, `/app/chat.read`, `/app/chat.typing`, `/app/chat.edit` va `/app/chat.delete`.
- Broker prefixlari `/topic` va `/queue`, foydalanuvchi prefixi `/user`. Subscribe misollari `/topic/public-chat`, `/topic/workspace/{workspaceId}`, `/user/queue/private-chat`, `/user/queue/notifications`, `/user/queue/errors`. STOMP handlerlar REST spec’da yo‘q.
