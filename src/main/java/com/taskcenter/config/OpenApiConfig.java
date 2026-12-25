package com.taskcenter.config;

import com.taskcenter.dto.ApiError;
import io.swagger.v3.core.converter.ModelConverters;
import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.headers.Header;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.media.*;
import io.swagger.v3.oas.models.responses.ApiResponse;
import io.swagger.v3.oas.models.responses.ApiResponses;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import io.swagger.v3.oas.models.servers.Server;
import io.swagger.v3.oas.models.tags.Tag;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springdoc.core.properties.SwaggerUiConfigParameters;
import org.springdoc.core.properties.SwaggerUiConfigProperties;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.http.HttpHeaders;

import java.lang.reflect.Method;

@Configuration
public class OpenApiConfig {
    @Bean
    public org.springdoc.core.models.GroupedOpenApi adminOpenApi(OpenApiCustomizer customizer) {
        return org.springdoc.core.models.GroupedOpenApi.builder().group("admin").pathsToMatch("/api/admin/**")
                .addOpenApiCustomizer(customizer).build();
    }

    @Bean
    @Primary
    @ConditionalOnProperty(name = "springdoc.swagger-ui.enabled", matchIfMissing = true)
    public SwaggerUiConfigParameters swaggerUiMenu(SwaggerUiConfigProperties properties) {
        return new SwaggerUiConfigParameters(properties) {
            @Override
            public void addGroup(String group) {
                addGroup(group, group);
            }

            @Override
            public void addGroup(String group, String displayName) {
                if ("app".equals(group) || "legacy".equals(group)) {
                    super.addGroup(group, displayName);
                }
            }
        };
    }

    @Bean
    public org.springdoc.core.models.GroupedOpenApi boardReadOpenApi(OpenApiCustomizer customizer) {
        var readOperations = java.util.Set.of("getMyWorkspaces", "getKanbanBoardInit", "getKanbanBoard",
                "listWorkspaceTasks", "getWorkspaceTaskById");
        return org.springdoc.core.models.GroupedOpenApi.builder()
                .group("board-read")
                .displayName("Doska va javob hajmi")
                .addOpenApiMethodFilter(method -> {
                    var operation = method.getAnnotation(io.swagger.v3.oas.annotations.Operation.class);
                    return operation != null && readOperations.contains(operation.operationId());
                })
                .addOpenApiCustomizer(customizer)
                .addOpenApiCustomizer(api -> api.setInfo(new Info()
                        .title("Doska va javob hajmi")
                        .version(api.getInfo().getVersion())
                        .description("""
                                **Authorize** oynasiga login javobidagi access tokenni kiriting.
                                Ish maydonlari ro‘yxatidan `workspaceId`ni oling.

                                | Kerakli ma’lumot | Mavjud endpoint |
                                | --- | --- |
                                | Sarlavha, tartib, teg va ijrochi nomlari bilan ixcham kartalar | `GET /api/workspaces/{workspaceId}/board/init` |
                                | Vazifalarni sahifalab o‘qish | `GET /api/workspaces/{workspaceId}/tasks?page=0&size=20` |
                                | Bitta vazifaning to‘liq tafsilotlari | `GET /api/workspaces/{workspaceId}/tasks/{id}` |
                                | Tavsif, muhimlik, muddat va ijrochi obyektlari bilan to‘liq doska | `GET /api/workspaces/{workspaceId}/board` |

                                To‘liq doskada `tasks` va `cards` bir xil vazifalar ro‘yxatini beradi.
                                `sprintId` bilan doirani toraytiring. `doneLimit` faqat tugallangan ustunlarga ta’sir qiladi.
                                """)))
                .build();
    }

    @Bean
    public OpenAPI customOpenAPI(@Value("${spring.profiles.active:local}") String activeProfile) {
        String renderUrl = System.getenv("RENDER_EXTERNAL_URL");
        if (renderUrl == null || renderUrl.isBlank()) {
            renderUrl = "https://task-centr-backend.onrender.com";
        }

        Schema<?> pageResponseSchema = createPageResponseSchema();

        String apiDescription = "### Task Center Backend REST API\n\n" +
                "Loyiha boshqaruvi, Kanban doskalari, vazifalar, sprintlar va jamoaviy chat platformasi.\n\n" +
                "Swagger menyusida faol amallar **App**, eskirgan amallar **Legacy** guruhida. To‘liq JSON tavsifi `/v3/api-docs/0-all` manzilida.\n\n" +
                "#### 🔐 Autentifikatsiya (JWT):\n" +
                "1. `POST /api/auth/register` yoki `POST /api/auth/login` orqali tizimga kiring va `token` oling (token 7 kun amal qiladi).\n" +
                "2. Yuqoridagi **Authorize 🔓** tugmasini bosing va tokenni kiriting (Swagger `Bearer ` prefiksini avtomatik qo'shadi).\n" +
                "3. Token muddati o'tganda `POST /api/auth/refresh` orqali yangilang.\n\n" +
                "#### 📦 Standart Javob Wrappper (`ApiResponse<T>`):\n" +
                "- Barcha muvaffaqiyatli javoblar `{ success: true, message: 'ok', data: ... }` ko'rinishida qaytadi.\n" +
                "- Ro'yxatlar `page` (0 dan boshlanadi), `size` va `sort=field,asc|desc` parametrlari orqali sahifalanadi.\n\n" +
                "#### ⚠️ Xatoliklar:\n" +
                "- 400 Bad Request, 401 Unauthorized, 403 Forbidden, 404 Not Found, 409 Conflict, 500 Server Error.\n" +
                "- Validatsiya xatolarida `data` maydonida `{ \"field\": \"xato xabari\" }` obyekti qaytadi.";

        return new OpenAPI()
                .info(new Info()
                        .title("Task Center API")
                        .description(apiDescription)
                        .version("2.0.0")
                        .contact(new io.swagger.v3.oas.models.info.Contact()
                                .name("Task Center Team")
                                .email("dev@taskcenter.com")))
                .components(new Components()
                        .addSecuritySchemes("bearerAuth",
                                new SecurityScheme()
                                        .type(SecurityScheme.Type.HTTP)
                                        .scheme("bearer")
                                        .bearerFormat("JWT")
                                        .in(SecurityScheme.In.HEADER)
                                        .name("Authorization")
                                        .description("JWT access token. Faqat tokenni o'zini kiriting, 'Bearer ' prefiksi avtomatik qo'shiladi."))
                        .addSchemas("PageResponse", pageResponseSchema))
                .addSecurityItem(new SecurityRequirement().addList("bearerAuth"))
                .addTagsItem(new io.swagger.v3.oas.models.tags.Tag().name("Auth").description("Autentifikatsiya va avtorizatsiya (login, register, token refresh, parol tiklash)"))
                .addTagsItem(new io.swagger.v3.oas.models.tags.Tag().name("Telegram Auth").description("Telegram Mini App autentifikatsiyasi"))
                .addTagsItem(new io.swagger.v3.oas.models.tags.Tag().name("Users").description("Foydalanuvchi profili, shaxsiy vazifalar va Telegram integratsiyasi"))
                .addTagsItem(new io.swagger.v3.oas.models.tags.Tag().name("Workspaces").description("Ishchi maydonlar (Workspace CRUD)"))
                .addTagsItem(new io.swagger.v3.oas.models.tags.Tag().name("Workspace Members").description("Ishchi maydon a'zolari va rollarini boshqarish"))
                .addTagsItem(new io.swagger.v3.oas.models.tags.Tag().name("Workspace Invitations").description("Ishchi maydonga taklifnomalar yuborish va qabul qilish"))
                .addTagsItem(new io.swagger.v3.oas.models.tags.Tag().name("Board").description("Kanban doskasi ma'lumotlari (barcha ustunlar va vazifalar)"))
                .addTagsItem(new io.swagger.v3.oas.models.tags.Tag().name("Columns").description("Ustunlar (statuslar) CRUD va qayta tartiblash"))
                .addTagsItem(new io.swagger.v3.oas.models.tags.Tag().name("Directions").description("Yo'nalishlar (Frontend, Backend, QA, Mobile va h.k.)"))
                .addTagsItem(new io.swagger.v3.oas.models.tags.Tag().name("Labels").description("Teglar (Labels) boshqaruvi"))
                .addTagsItem(new io.swagger.v3.oas.models.tags.Tag().name("Tasks").description("Vazifalar (Tasks) CRUD, saralash va boshqarish"))
                .addTagsItem(new io.swagger.v3.oas.models.tags.Tag().name("Checklists").description("Vazifa quyi topshiriqlari (Checklist elementlari)"))
                .addTagsItem(new io.swagger.v3.oas.models.tags.Tag().name("Comments").description("Vazifaga izohlar qoldirish va boshqarish"))
                .addTagsItem(new io.swagger.v3.oas.models.tags.Tag().name("Attachments").description("Vazifaga fayl va rasm biriktirish"))
                .addTagsItem(new io.swagger.v3.oas.models.tags.Tag().name("Activities").description("Vazifaning o'zgarishlar tarixi (Audit log)"))
                .addTagsItem(new io.swagger.v3.oas.models.tags.Tag().name("Sprints").description("Agile & Scrum Sprint boshqaruvi"))
                .addTagsItem(new io.swagger.v3.oas.models.tags.Tag().name("Reports").description("Loyiha va Sprint hisobotlari (Summary, Burn-down)"))
                .addTagsItem(new io.swagger.v3.oas.models.tags.Tag().name("Export").description("Vazifalar ma'lumotlarini CSV formatida eksport qilish"))
                .addTagsItem(new io.swagger.v3.oas.models.tags.Tag().name("Notifications").description("Foydalanuvchi bildirishnomalari"))
                .addTagsItem(new io.swagger.v3.oas.models.tags.Tag().name("Chat").description("Umumiy va shaxsiy chat xabarlari"))
                .addServersItem(new Server().url("/").description("Swagger ochilgan server"))
                .addServersItem(new Server().url("http://localhost:8080").description("Lokal ishlab chiqish muhiti (Local: localhost:8080)"))
                .addServersItem(new Server().url(renderUrl).description("Jonli server (Production)"));
    }

    @Bean
    public OpenApiCustomizer globalErrorResponsesCustomizer() {
        var errorSchemas = ModelConverters.getInstance().readAll(ApiError.class);
        Schema<?> errorSchema = errorSchemas.get("ApiError");
        errorSchema.getProperties().get("success").setExample(false);
        errorSchema.getProperties().get("data")
                .setDescription("Xato turiga bog'liq obyekt, masalan validatsiya xaritasi yoki 409 to'qnashuv tafsilotlari");

        return openApi -> {
            if (openApi.getComponents() == null) {
                openApi.setComponents(new Components());
            }

            // Legacy endpoints never return GROUP or WORKSPACE; their dedicated API uses RoomMessage.
            var schemas = openApi.getComponents().getSchemas();
            if (schemas != null && schemas.get("ChatMessageDto") != null) {
                var properties = schemas.get("ChatMessageDto").getProperties();
                if (properties != null && properties.get("type") != null) {
                    ((Schema) properties.get("type")).setEnum(java.util.List.of("PUBLIC", "DIRECT"));
                }
            }
            errorSchemas.forEach(openApi.getComponents()::addSchemas);
            openApi.getComponents().addSchemas("ErrorResponse", errorSchema);

            if (openApi.getTags() != null) {
                openApi.getTags().removeIf(tag -> "Fayllar (Files)".equals(tag.getName()) || "Config".equals(tag.getName()));
            }
            openApi.addTagsItem(new Tag().name("Files").description("Fayllarni yuklash va yuklab olish"));
            openApi.addTagsItem(new Tag().name("Config").description("Tizimning umumiy konfiguratsiyasi"));

            if (openApi.getComponents().getSchemas() == null || !openApi.getComponents().getSchemas().containsKey("PageResponse")) {
                openApi.getComponents().addSchemas("PageResponse", createPageResponseSchema());
            }

            if (openApi.getComponents().getSecuritySchemes() == null || !openApi.getComponents().getSecuritySchemes().containsKey("bearerAuth")) {
                openApi.getComponents().addSecuritySchemes("bearerAuth",
                        new SecurityScheme()
                                .type(SecurityScheme.Type.HTTP)
                                .scheme("bearer")
                                .bearerFormat("JWT")
                                .in(SecurityScheme.In.HEADER)
                                .name("Authorization")
                                .description("JWT access token. Faqat tokenni o'zini kiriting, 'Bearer ' prefiksi avtomatik qo'shiladi."));
            }

            Content errorContent = new Content().addMediaType(
                    org.springframework.http.MediaType.APPLICATION_JSON_VALUE,
                    new MediaType().schema(new Schema<>().$ref("#/components/schemas/ErrorResponse"))
            );

            ApiResponse badRequest = new ApiResponse().description("Noto'g'ri so'rov yoki validatsiya xatosi (400 Bad Request)").content(errorContent);
            ApiResponse unauthorized = new ApiResponse().description("Autentifikatsiya xatosi yoki token yaroqsiz (401 Unauthorized)").content(errorContent);
            ApiResponse forbidden = new ApiResponse().description("Amalni bajarish uchun ruxsat yetarli emas (403 Forbidden)").content(errorContent);
            ApiResponse notFound = new ApiResponse().description("Resurs topilmadi (404 Not Found)").content(errorContent);
            ApiResponse conflict = new ApiResponse().description("Ma'lumotlar to'qnashuvi yoki dublikat (409 Conflict)").content(errorContent);
            ApiResponse unsupportedMediaType = new ApiResponse()
                    .description("So‘rov tanasining Content-Type formati qo‘llab-quvvatlanmaydi (415)")
                    .content(errorContent);
            Header retryAfter = new Header().description("Qayta urinishgacha kutish vaqti soniyalarda")
                    .schema(new IntegerSchema().format("int64"));
            ApiResponse rateLimited = new ApiResponse()
                    .description("So'rovlar soni limiti oshdi (429 Too Many Requests)")
                    .content(errorContent)
                    .addHeaderObject(HttpHeaders.RETRY_AFTER, retryAfter);
            ApiResponse serverError = new ApiResponse().description("Server ichki xatoligi (500 Internal Server Error)").content(errorContent);

            java.util.Map<String, ApiResponse> defaultErrorResponses = java.util.Map.of(
                    "400", badRequest,
                    "401", unauthorized,
                    "403", forbidden,
                    "404", notFound,
                    "409", conflict,
                    "429", rateLimited,
                    "500", serverError
            );

            if (openApi.getPaths() != null) {
                openApi.getPaths().values().forEach(pathItem -> {
                    pathItem.readOperations().forEach(operation -> {
                        if (operation.getTags() != null && operation.getTags().contains("Fayllar (Files)")) {
                            operation.setTags(operation.getTags().stream()
                                    .map(tag -> "Fayllar (Files)".equals(tag) ? "Files" : tag)
                                    .distinct().toList());
                        }

                        ApiResponses responses = operation.getResponses();
                        if (responses != null) {
                            if (operation.getRequestBody() != null) {
                                responses.putIfAbsent("415", unsupportedMediaType);
                            }
                            defaultErrorResponses.forEach((code, defaultResp) -> {
                                ApiResponse existing = responses.get(code);
                                if (existing == null) {
                                    responses.addApiResponse(code, defaultResp);
                                } else {
                                    Content content = existing.getContent();
                                    if (content == null || content.isEmpty() || content.containsKey("*/*") || !content.containsKey(org.springframework.http.MediaType.APPLICATION_JSON_VALUE)) {
                                        existing.setContent(errorContent);
                                    }
                                    if ("429".equals(code) && (existing.getHeaders() == null
                                            || !existing.getHeaders().containsKey(HttpHeaders.RETRY_AFTER))) {
                                        existing.addHeaderObject(HttpHeaders.RETRY_AFTER, retryAfter);
                                    }
                                }
                            });
                        }

                        if (operation.getParameters() != null) {
                            for (var param : operation.getParameters()) {
                                if ("page".equals(param.getName())) {
                                    param.setDescription("Sahifa indeksi (0 dan boshlanadi)");
                                    param.setExample(0);
                                } else if ("size".equals(param.getName())) {
                                    param.setDescription("Sahifadagi elementlar soni");
                                } else if ("sort".equals(param.getName())) {
                                    param.setDescription("Saralash sharti: maydon,asc yoki maydon,desc");
                                } else if ("search".equals(param.getName())) {
                                    if (param.getDescription() == null || param.getDescription().isBlank()) {
                                        param.setDescription("Qidiruv so'zi (nom yoki tavsif bo'yicha)");
                                    }
                                    if (param.getExample() == null) param.setExample("Swagger");
                                } else if ("status".equals(param.getName())) {
                                    if (param.getDescription() == null || param.getDescription().isBlank()) {
                                        param.setDescription("Holat bo'yicha filtrlash");
                                    }
                                    if (param.getExample() == null) param.setExample("ACTIVE");
                                } else if ("includeArchived".equals(param.getName())) {
                                    if (param.getDescription() == null || param.getDescription().isBlank()) {
                                        param.setDescription("Arxivlangan elementlarni ham qo'shish");
                                    }
                                    if (param.getExample() == null) param.setExample(false);
                                }
                            }
                        }
                    });
                });
            }
        };
    }

    private Schema<?> createPageResponseSchema() {
        return new Schema<>()
                .type("object")
                .description("Standart sahifalangan (pagination) ma'lumotlar formati")
                .addProperty("totalElements", new IntegerSchema().format("int64").example(42).description("Jami elementlar soni"))
                .addProperty("totalPages", new IntegerSchema().format("int32").example(3).description("Jami sahifalar soni"))
                .addProperty("first", new BooleanSchema().example(true).description("Birinchi sahifami"))
                .addProperty("last", new BooleanSchema().example(false).description("Oxirgi sahifami"))
                .addProperty("size", new IntegerSchema().format("int32").example(20).description("Sahifa o'lchami"))
                .addProperty("content", new ArraySchema().description("Sahifadagi elementlar ro'yxati"))
                .addProperty("number", new IntegerSchema().format("int32").example(0).description("Joriy sahifa indeksi (0 dan boshlanadi)"))
                .addProperty("sort", new ArraySchema().items(new Schema<>().$ref("#/components/schemas/SortObject")).description("Saralash ma'lumotlari"))
                .addProperty("numberOfElements", new IntegerSchema().format("int32").example(20).description("Joriy sahifadagi elementlar soni"))
                .addProperty("pageable", new Schema<>().$ref("#/components/schemas/PageableObject").description("Sahifalash konfiguratsiyasi"))
                .addProperty("empty", new BooleanSchema().example(false).description("Sahifa bo'shmi"));
    }

    @Bean
    public org.springdoc.core.models.GroupedOpenApi allOpenApi(OpenApiCustomizer customizer) {
        return org.springdoc.core.models.GroupedOpenApi.builder()
                .group("0-all")
                .displayName("0. Barchasi (All APIs)")
                .pathsToMatch("/**")
                .addOpenApiCustomizer(customizer)
                .build();
    }

    @Bean
    public org.springdoc.core.models.GroupedOpenApi appOpenApi(OpenApiCustomizer customizer) {
        return org.springdoc.core.models.GroupedOpenApi.builder()
                .group("app")
                .displayName("App (Faol API lar)")
                .pathsToMatch("/**")
                .addOpenApiMethodFilter(method -> !isDeprecated(method))
                .addOpenApiCustomizer(customizer)
                .addOpenApiCustomizer(api -> api.setInfo(new Info()
                        .title(api.getInfo().getTitle())
                        .version(api.getInfo().getVersion())
                        .contact(api.getInfo().getContact())
                        .description("""
                        ### Sinashni boshlash

                        1. [Login](#/Auth/loginUser) javobidan `data.token`ni olib, **Authorize** oynasiga kiriting.
                        2. [Ish maydonlari](#/Workspace/getMyWorkspaces) javobidan ishlatmoqchi bo‘lgan `workspaceId`ni oling.
                        3. [Ixcham doska](#/Board/getKanbanBoardInit) orqali kartalarni o‘qing va kerakli vazifa ID’sini oling.
                        4. [Vazifa tafsilotlari](#/Tasks/getWorkspaceTaskById) uchun ikkala ID’ni kiriting.

                        **401** — tokenni tekshiring. **403** — hisob yoki ish maydoni ruxsatini tekshiring.
                        So‘rovni bajarib bo‘lgach, **Curl** blokidan tayyor buyruqni nusxalashingiz mumkin.

                        Eskirgan endpointlar uchun menyudan **Legacy** guruhini tanlang. To‘liq JSON tavsifi `/v3/api-docs/0-all` manzilida.
                        Vazifa, doska va admin amallarining alohida JSON tavsiflari `/v3/api-docs/task-workflow`, `/v3/api-docs/board-read` va `/v3/api-docs/admin` manzillarida.
                        """)))
                .build();
    }

    @Bean
    public org.springdoc.core.models.GroupedOpenApi legacyOpenApi(OpenApiCustomizer customizer) {
        return org.springdoc.core.models.GroupedOpenApi.builder()
                .group("legacy")
                .displayName("Legacy (Eskirgan API lar)")
                .pathsToMatch("/**")
                .addOpenApiMethodFilter(this::isDeprecated)
                .addOpenApiCustomizer(customizer)
                .build();
    }

    private boolean isDeprecated(Method method) {
        return method.isAnnotationPresent(Deprecated.class)
                || method.getDeclaringClass().isAnnotationPresent(Deprecated.class);
    }

    @Bean
    public org.springdoc.core.models.GroupedOpenApi authOpenApi(OpenApiCustomizer customizer) {
        return org.springdoc.core.models.GroupedOpenApi.builder()
                .group("1-auth-users")
                .displayName("1. Autentifikatsiya va Profil (Auth & Users)")
                .addOpenApiMethodFilter(method ->
                        method.getDeclaringClass().equals(com.taskcenter.controller.AuthController.class) ||
                        method.getDeclaringClass().equals(com.taskcenter.controller.AuthV1LegacyController.class) ||
                        method.getDeclaringClass().equals(com.taskcenter.controller.RegistrationVerificationController.class) ||
                        method.getDeclaringClass().equals(com.taskcenter.controller.SessionController.class) ||
                        method.getDeclaringClass().equals(com.taskcenter.controller.UserController.class) ||
                        method.getDeclaringClass().equals(com.taskcenter.controller.TelegramAuthController.class) ||
                        method.getDeclaringClass().equals(com.taskcenter.controller.TelegramLoginController.class))
                .addOpenApiCustomizer(customizer)
                .build();
    }

    @Bean
    public org.springdoc.core.models.GroupedOpenApi workspaceOpenApi(OpenApiCustomizer customizer) {
        return org.springdoc.core.models.GroupedOpenApi.builder()
                .group("2-workspaces")
                .displayName("2. Ishchi maydonlar (Workspaces & Members)")
                .addOpenApiMethodFilter(method ->
                        method.getDeclaringClass().equals(com.taskcenter.controller.WorkspaceController.class) ||
                        method.getDeclaringClass().equals(com.taskcenter.controller.WorkspaceMemberController.class) ||
                        method.getDeclaringClass().equals(com.taskcenter.controller.WorkspaceInvitationController.class))
                .addOpenApiCustomizer(customizer)
                .build();
    }

    @Bean
    public org.springdoc.core.models.GroupedOpenApi taskBoardOpenApi(OpenApiCustomizer customizer) {
        return org.springdoc.core.models.GroupedOpenApi.builder()
                .group("3-tasks-board")
                .displayName("3. Tasks & Kanban Board")
                .addOpenApiMethodFilter(method ->
                        method.getDeclaringClass().equals(com.taskcenter.controller.BoardController.class) ||
                        method.getDeclaringClass().equals(com.taskcenter.controller.ColumnController.class) ||
                        method.getDeclaringClass().equals(com.taskcenter.controller.TaskController.class) ||
                        method.getDeclaringClass().equals(com.taskcenter.controller.TaskControllerV2.class) ||
                        method.getDeclaringClass().equals(com.taskcenter.controller.TaskDirectController.class) ||
                        method.getDeclaringClass().equals(com.taskcenter.controller.CommentController.class) ||
                        method.getDeclaringClass().equals(com.taskcenter.controller.AttachmentController.class) ||
                        method.getDeclaringClass().equals(com.taskcenter.controller.TaskActivityController.class) ||
                        method.getDeclaringClass().equals(com.taskcenter.controller.TaskChecklistDirectController.class) ||
                        method.getDeclaringClass().equals(com.taskcenter.controller.LabelController.class) ||
                        method.getDeclaringClass().equals(com.taskcenter.controller.DirectionController.class))
                .addOpenApiCustomizer(customizer)
                .build();
    }

    @Bean
    public org.springdoc.core.models.GroupedOpenApi sprintOpenApi(OpenApiCustomizer customizer) {
        return org.springdoc.core.models.GroupedOpenApi.builder()
                .group("4-sprints")
                .displayName("4. Sprints (Agile / Scrum)")
                .addOpenApiMethodFilter(method ->
                        method.getDeclaringClass().equals(com.taskcenter.controller.SprintController.class) ||
                        method.getDeclaringClass().equals(com.taskcenter.controller.ReportController.class) ||
                        method.getDeclaringClass().equals(com.taskcenter.controller.ExportController.class))
                .addOpenApiCustomizer(customizer)
                .build();
    }

    @Bean
    public org.springdoc.core.models.GroupedOpenApi chatOpenApi(OpenApiCustomizer customizer) {
        return org.springdoc.core.models.GroupedOpenApi.builder()
                .group("5-chat-more")
                .displayName("5. Chat, Bildirishnomalar va Fayllar (Chat & Notifications)")
                .addOpenApiMethodFilter(method ->
                        method.getDeclaringClass().equals(com.taskcenter.controller.ChatController.class) ||
                        method.getDeclaringClass().equals(com.taskcenter.controller.NotificationController.class) ||
                        method.getDeclaringClass().equals(com.taskcenter.controller.FileController.class) ||
                        method.getDeclaringClass().equals(com.taskcenter.controller.ConfigController.class))
                .addOpenApiCustomizer(customizer)
                .build();
    }
}
