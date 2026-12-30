package com.taskcenter.config;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.*;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class OpenApiDocumentationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    @DisplayName("OpenAPI JSON v3/api-docs muvaffaqiyatli generatsiya bo'lishi va barcha talablarga mosligi")
    void testOpenApiDocumentationIntegrity() throws Exception {
        MvcResult result = mockMvc.perform(get("/v3/api-docs/0-all"))
                .andExpect(status().isOk())
                .andReturn();

        String content = result.getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
        assertThat(content).isNotBlank();

        JsonNode root = objectMapper.readTree(content);

        // 1. Info va OpenAPI versiyasi
        assertThat(root.has("openapi")).isTrue();
        assertThat(root.path("info").path("title").asText()).isEqualTo("Task Center API");
        assertThat(root.path("info").path("version").asText()).isEqualTo("2.0.0");

        // 2. Components xavfsizlik va sxemalar
        JsonNode components = root.path("components");
        assertThat(components.has("securitySchemes")).isTrue();
        assertThat(components.path("securitySchemes").has("bearerAuth")).isTrue();
        JsonNode schemas = components.path("schemas");
        assertThat(schemas.at("/ChatMessageDto/properties/type/enum").toString()).isEqualTo("[\"PUBLIC\",\"DIRECT\"]");
        assertThat(schemas.at("/RoomMessage/properties/type/enum").toString()).isEqualTo("[\"GROUP\",\"WORKSPACE\"]");
        JsonNode errorResponse = schemas.path("ErrorResponse");
        assertThat(errorResponse.isObject()).isTrue();
        assertThat(errorResponse).isEqualTo(schemas.path("ApiError"));
        assertThat(errorResponse.at("/properties/timestamp/format").asText()).isEqualTo("date-time");
        assertThat(errorResponse.at("/properties/maskedReceiverEmail/type").asText()).isEqualTo("string");
        assertThat(errorResponse.at("/properties/retryAfterSeconds/format").asText()).isEqualTo("int64");
        assertThat(errorResponse.at("/properties/data/type").asText()).isEqualTo("object");
        assertThat(errorResponse.at("/properties/fieldErrors/items/$ref").asText())
                .isEqualTo("#/components/schemas/FieldErrorItem");
        assertThat(schemas.at("/FieldErrorItem/properties/field/type").asText()).isEqualTo("string");
        assertThat(schemas.at("/FieldErrorItem/properties/message/type").asText()).isEqualTo("string");
        assertThat(components.path("schemas").has("PageResponse")).isTrue();
        for (String name : List.of("TaskDto", "TaskCreateRequest", "TaskUpdateRequest",
                "TaskCreateRequestV2", "TaskResponseV2")) {
            JsonNode properties = components.path("schemas").path(name).path("properties");
            assertThat(properties.isObject()).as(name).isTrue();
            assertThat(properties.has("issueType")).as(name).isFalse();
            assertThat(properties.has("storyPoints")).as(name).isFalse();
        }

        // 3. Paths tekshiruvi: operationId unikal bo'lishi va kamida 1 ta response bo'lishi
        JsonNode paths = root.path("paths");
        assertThat(paths.isObject()).isTrue();
        var notificationParams = paths.path("/api/notifications").at("/get/parameters");
        var unreadOnly = new ArrayList<JsonNode>();
        notificationParams.forEach(parameter -> {
            if (parameter.path("name").asText().equals("unreadOnly")) unreadOnly.add(parameter);
        });
        assertThat(unreadOnly).hasSize(1);
        assertThat(unreadOnly.get(0).path("required").asBoolean()).isFalse();
        assertThat(unreadOnly.get(0).at("/schema/type").asText()).isEqualTo("boolean");
        JsonNode directionPost = paths.path("/api/workspaces/{workspaceId}/directions").path("post");
        assertThat(directionPost.at("/requestBody/content/application~1json/schema/$ref").asText())
                .isEqualTo("#/components/schemas/CreateDirectionRequest");
        JsonNode directionRequest = schemas.path("CreateDirectionRequest");
        assertThat(directionRequest.path("properties").size()).isEqualTo(2);
        assertThat(directionRequest.path("properties").has("name")).isTrue();
        assertThat(directionRequest.path("properties").has("color")).isTrue();
        assertThat(directionRequest.path("required").toString()).contains("name");
        assertThat(schemas.path("DirectionDto").path("properties").has("id")).isTrue();
        assertThat(schemas.path("DirectionDto").path("properties").has("workspaceId")).isTrue();
        JsonNode directionPut = paths.path("/api/workspaces/{workspaceId}/directions/{id}").path("put");
        assertThat(directionPut.at("/requestBody/content/application~1json/schema/$ref").asText())
                .isEqualTo("#/components/schemas/UpdateDirectionRequest");
        JsonNode directionUpdate = schemas.path("UpdateDirectionRequest");
        assertThat(directionUpdate.path("properties").size()).isEqualTo(2);
        assertThat(directionUpdate.path("properties").has("name")).isTrue();
        assertThat(directionUpdate.path("properties").has("color")).isTrue();
        assertThat(directionUpdate.path("required").toString()).contains("name");
        assertThat(paths.size()).isGreaterThan(10);
        for (String path : List.of("/api/admin/users/{userId}/restore",
                "/api/admin/users/{userId}/delete-with-transfer", "/api/admin/email-delivery")) {
            var operation = paths.path(path).path(path.endsWith("email-delivery") ? "get" : "post");
            assertThat(operation.at("/security/0").has("bearerAuth")).isTrue();
            assertThat(operation.path("responses").has("200")).isTrue();
        }
        assertThat(schemas.at("/DeliveryGroup/properties").size()).isEqualTo(4);
        assertThat(schemas.at("/DeliveryGroup/properties").toString()).contains("category","status","errorCode","count");
        for (String purpose : List.of("login", "reset")) {
            for (String step : List.of("", "/{flowId}/verify", "/{flowId}/complete")) {
                var operation = paths.path("/api/v2/auth/gmail/" + purpose + step).path("post");
                assertThat(operation.path("security").isArray() && operation.path("security").isEmpty()).isTrue();
                assertThat(operation.path("responses").has(step.isEmpty() ? "202" : "200")).isTrue();
            }
        }
        for (String flow : List.of("gmail/change", "password/setup")) {
            for (String step : List.of("", "/{flowId}/verify")) {
                var operation = paths.path("/api/v2/auth/" + flow + step).path("post");
                assertThat(operation.has("security")).isFalse(); // inherits the global bearer requirement
                assertThat(operation.path("responses").has(step.isEmpty() ? "202" : "200")).isTrue();
            }
        }
        assertThat(root.at("/security/0/bearerAuth").isArray()).isTrue();
        var optionFields = new ArrayList<String>();
        schemas.path("GmailOption").path("properties").fieldNames().forEachRemaining(optionFields::add);
        assertThat(optionFields).containsExactlyInAnyOrder("userId", "name", "accountNumber", "selectionToken");
        assertThat(paths.path("/api/v2/auth/password/setup").at("/post/summary").asText()).contains("bog‘langan");
        for (String action : List.of("send", "verify")) {
            var operation = paths.path("/api/v2/auth/login/{flowId}/" + action).path("post");
            assertThat(operation.path("security").isArray()).isTrue();
            assertThat(operation.path("responses").has(action.equals("send") ? "202" : "200")).isTrue();
        }
        assertThat(paths.path("/api/v2/auth/2fa").has("put")).isTrue();
        assertThat(paths.path("/api/v2/auth/sessions").has("get")).isTrue();
        assertThat(paths.path("/api/v2/auth/sessions/{id}").has("delete")).isTrue();
        assertThat(paths.path("/api/v2/auth/sessions/others").has("delete")).isTrue();
        var sessionFields = new ArrayList<String>();
        components.path("schemas").path("SessionView").path("properties").fieldNames().forEachRemaining(sessionFields::add);
        assertThat(sessionFields).containsExactlyInAnyOrder("id", "deviceName", "os", "browser", "location", "lastActiveAt", "current");
        for (String prefix : List.of("/api/auth", "/api/v1/auth")) {
            for (String action : List.of("/register", "/telegram", "/telegram/pending-invite")) {
                String path = prefix + action;
                JsonNode responses = paths.path(path).path("post").path("responses");
                assertThat(responses.at("/503/content/application~1json/schema/$ref").asText())
                        .as(path).isEqualTo("#/components/schemas/ErrorResponse");
                if (action.equals("/register")) {
                    assertThat(responses.has("200")).as(path).isFalse();
                    assertThat(responses.at("/201/content/*~1*/schema/$ref").asText())
                            .as(path).isEqualTo("#/components/schemas/ApiResponseAuthResponse");
                } else {
                    assertThat(responses.has("200")).as(path).isTrue();
                }
            }
        }
        assertThat(paths.path("/api/tasks/{id}").path("get").path("deprecated").asBoolean()).isTrue();
        JsonNode taskDetails = paths.path("/api/tasks/{id}/details").path("get");
        assertThat(taskDetails.isObject()).isTrue();
        assertThat(taskDetails.path("deprecated").asBoolean()).isFalse();
        assertThat(taskDetails.at("/responses/401/content/application~1json/schema/$ref").asText())
                .isEqualTo("#/components/schemas/ErrorResponse");
        assertThat(paths.path("/api/invitations/{token}").path("get")
                .at("/responses/429/headers/Retry-After/schema/format").asText()).isEqualTo("int64");
        assertThat(paths.path("/api/files/upload").path("post").at("/tags/0").asText()).isEqualTo("Files");
        assertThat(paths.path("/api/v1/config/public").path("get").at("/tags/0").asText()).isEqualTo("Config");
        List<String> tagNames = new ArrayList<>();
        root.path("tags").forEach(tag -> tagNames.add(tag.path("name").asText()));
        assertThat(tagNames).containsOnlyOnce("Files", "Config")
                .doesNotContain("Fayllar (Files)", "Konfiguratsiya (Config)");

        paths.path("/api/chat/public").path("get").path("parameters").forEach(parameter -> {
            if (List.of("size", "sort").contains(parameter.path("name").asText())) {
                assertThat(parameter.has("example")).isFalse();
            }
        });

        Set<String> operationIds = new HashSet<>();
        List<String> duplicateOperationIds = new ArrayList<>();
        List<String> missingOperationIds = new ArrayList<>();
        List<String> operationsWithoutResponse = new ArrayList<>();

        Iterator<Map.Entry<String, JsonNode>> fields = paths.fields();
        while (fields.hasNext()) {
            Map.Entry<String, JsonNode> pathEntry = fields.next();
            String path = pathEntry.getKey();
            JsonNode pathNode = pathEntry.getValue();

            Iterator<Map.Entry<String, JsonNode>> methodFields = pathNode.fields();
            while (methodFields.hasNext()) {
                Map.Entry<String, JsonNode> methodEntry = methodFields.next();
                String httpMethod = methodEntry.getKey().toUpperCase();

                // Faqat HTTP metodlar (parameters, $ref va h.k. emas)
                if (!List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS", "HEAD").contains(httpMethod)) {
                    continue;
                }

                JsonNode operation = methodEntry.getValue();

                // operationId tekshiruvi
                if (!operation.has("operationId") || operation.path("operationId").asText().isBlank()) {
                    missingOperationIds.add(httpMethod + " " + path);
                } else {
                    String opId = operation.path("operationId").asText();
                    if (!operationIds.add(opId)) {
                        duplicateOperationIds.add(opId + " at " + httpMethod + " " + path);
                    }
                }

                // Responses tekshiruvi (kamida bitta response bo'lishi kerak)
                JsonNode responses = operation.path("responses");
                if (responses.isMissingNode() || responses.isEmpty()) {
                    operationsWithoutResponse.add(httpMethod + " " + path);
                }
            }
        }

        assertThat(missingOperationIds)
                .as("Barcha endpointlarda operationId ko'rsatilgan bo'lishi shart")
                .isEmpty();

        assertThat(duplicateOperationIds)
                .as("operationId lar takrorlanmas va unikal bo'lishi shart")
                .isEmpty();

        assertThat(operationsWithoutResponse)
                .as("Har bir endpointda kamida bitta response sxemasi bo'lishi shart")
                .isEmpty();

        // docs/openapi.json va docs/endpoints_summary.md fayliga saqlash
        try {
            java.nio.file.Path docsDir = java.nio.file.Paths.get("docs");
            if (!java.nio.file.Files.exists(docsDir)) {
                java.nio.file.Files.createDirectories(docsDir);
            }
            java.nio.file.Files.writeString(docsDir.resolve("openapi.json"), content, java.nio.charset.StandardCharsets.UTF_8);

            StringBuilder md = new StringBuilder();
            md.append("# OpenAPI Hujjati — Barcha Endpointlar va OperationId lar Ro'yxati\n\n");
            md.append("| # | Tag | HTTP Metod | Endpoint URL | OperationId | Tavsif | Holati |\n");
            md.append("|---|---|---|---|---|---|---|\n");

            int idx = 1;
            Iterator<Map.Entry<String, JsonNode>> pFields = paths.fields();
            List<String[]> rows = new ArrayList<>();
            while (pFields.hasNext()) {
                Map.Entry<String, JsonNode> pEntry = pFields.next();
                String path = pEntry.getKey();
                JsonNode pNode = pEntry.getValue();

                Iterator<Map.Entry<String, JsonNode>> mFields = pNode.fields();
                while (mFields.hasNext()) {
                    Map.Entry<String, JsonNode> mEntry = mFields.next();
                    String method = mEntry.getKey().toUpperCase();
                    if (!List.of("GET", "POST", "PUT", "PATCH", "DELETE").contains(method)) continue;

                    JsonNode op = mEntry.getValue();
                    String tag = op.path("tags").isArray() && op.path("tags").size() > 0 ? op.path("tags").get(0).asText() : "-";
                    String opId = op.path("operationId").asText("-");
                    String summary = op.path("summary").asText("-");
                    boolean deprecated = op.path("deprecated").asBoolean(false);
                    String status = deprecated ? "⚠️ Deprecated" : "✅ Faol";

                    rows.add(new String[]{tag, method, path, opId, summary, status});
                }
            }

            // Tag va Path bo'yicha tartiblash
            rows.sort(Comparator.comparing((String[] r) -> r[0]).thenComparing(r -> r[2]));

            for (String[] r : rows) {
                md.append(String.format("| %d | %s | `%s` | `%s` | `%s` | %s | %s |\n",
                        idx++, r[0], r[1], r[2], r[3], r[4], r[5]));
            }

            java.nio.file.Files.writeString(docsDir.resolve("endpoints_summary.md"), md.toString(), java.nio.charset.StandardCharsets.UTF_8);
        } catch (Exception e) {
            // e.printStackTrace();
        }
    }

    @Test
    @DisplayName("App guruhidagi OpenAPI JSON faol endpointlarni o'z ichiga oladi va @Deprecated larni inkor etadi")
    void testAppOpenApiExcludesDeprecated() throws Exception {
        MvcResult result = mockMvc.perform(get("/v3/api-docs/app"))
                .andExpect(status().isOk())
                .andReturn();

        String content = result.getResponse().getContentAsString();
        assertThat(content).isNotBlank();

        JsonNode root = objectMapper.readTree(content);
        JsonNode paths = root.path("paths");
        assertThat(paths.isObject()).isTrue();
        assertThat(paths.size()).isGreaterThan(0);
        assertThat(paths.path("/api/tasks/{id}/details").has("get")).isTrue();
        assertThat(paths.path("/api/tasks/{id}").has("get")).isFalse();

        Iterator<Map.Entry<String, JsonNode>> pFields = paths.fields();
        while (pFields.hasNext()) {
            JsonNode pathNode = pFields.next().getValue();
            Iterator<Map.Entry<String, JsonNode>> mFields = pathNode.fields();
            while (mFields.hasNext()) {
                JsonNode op = mFields.next().getValue();
                assertThat(op.path("deprecated").asBoolean(false))
                        .as("App guruhida @Deprecated endpoint bo'lmasligi kerak")
                        .isFalse();
            }
        }
    }

    @Test
    @DisplayName("Task sinovi guruhida joriy server, bosqichlar va tayyor request namunalari bor")
    void testTaskWorkflowPublishesCanonicalCallsAndExamples() throws Exception {
        JsonNode workflow = objectMapper.readTree(mockMvc.perform(get("/v3/api-docs/task-workflow"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        JsonNode paths = workflow.path("paths");
        String tasks = "/api/workspaces/{workspaceId}/tasks";
        String task = tasks + "/{id}";

        assertThat(workflow.at("/servers/0/url").asText()).isEqualTo("/");
        JsonNode register = paths.path("/api/auth/register").path("post");
        assertThat(register.path("responses").has("201")).isTrue();
        assertThat(register.path("security").isArray()).isTrue();
        assertThat(register.path("security").isEmpty()).isTrue();
        assertThat(paths.path("/api/auth/login").path("post").path("security").isArray()).isTrue();
        assertThat(paths.path("/api/workspaces").has("post")).isTrue();
        assertThat(paths.path("/api/workspaces/{workspaceId}/columns").has("get")).isTrue();
        assertThat(paths.path("/api/workspaces/{workspaceId}/members").has("get")).isTrue();
        assertThat(paths.path("/api/workspaces/{workspaceId}/directions").has("get")).isTrue();
        assertThat(paths.path("/api/workspaces/{workspaceId}/labels").has("get")).isTrue();
        assertThat(paths.path(tasks).has("post")).isTrue();

        JsonNode patch = paths.path(task).path("patch");
        assertThat(patch.at("/tags/0").asText()).isEqualTo("2. Task yaratish va tahrirlash");
        assertThat(patch.at("/requestBody/required").asBoolean()).isTrue();
        assertThat(patch.at("/requestBody/content/application~1json/examples/titleOnly/value/title").isTextual()).isTrue();
        assertThat(patch.at("/requestBody/content/application~1json/examples/clearDueDate/value/dueDate").isNull()).isTrue();
        assertThat(paths.path(task).has("put")).isFalse();
        assertThat(paths.path(task + "/assign").path("post")
                .at("/requestBody/content/application~1json/examples").size()).isEqualTo(2);
        assertThat(paths.path(task + "/watch").path("post").at("/tags/0").asText()).isEqualTo("3. Ijrochilar va kuzatuv");
        assertThat(paths.path(task + "/worklogs").path("get").at("/tags/0").asText()).isEqualTo("4. Worklogs");
        assertThat(paths.path(task + "/worklogs").path("post").at("/tags/0").asText()).isEqualTo("4. Worklogs");
        assertThat(workflow.at("/components/schemas/TaskWorklogCreateRequest/properties/hours/exclusiveMinimum").asBoolean()).isTrue();
        assertThat(paths.path(task + "/subtasks").path("get").at("/tags/0").asText()).isEqualTo("5. Subtasks");
        assertThat(paths.path(tasks + "/columns/{columnId}/rebalance").path("post").at("/tags/0").asText()).isEqualTo("6. Kanban tartibi");
        assertThat(paths.path("/api/v2/workspaces/{workspaceId}/tasks").path("post").at("/tags/0").asText()).isEqualTo("7. V2 create");
    }

    @Test
    @DisplayName("Swagger menyusida faqat app va legacy bor, boshqa guruhlarning JSON manzillari ochiq")
    void testSwaggerMenuKeepsOtherGroupJsonUrls() throws Exception {
        JsonNode settings = objectMapper.readTree(mockMvc.perform(get("/v3/api-docs/swagger-config"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        List<String> groupUrls = new ArrayList<>();
        settings.path("urls").forEach(group -> groupUrls.add(group.path("url").asText()));
        assertThat(groupUrls).containsExactlyInAnyOrder("/v3/api-docs/app", "/v3/api-docs/legacy");
        assertThat(settings.path("filter").asBoolean()).isTrue();
        for (String group : List.of("1-auth-users", "2-workspaces", "3-tasks-board", "4-sprints",
                "5-chat-more", "admin", "task-workflow", "board-read")) {
            mockMvc.perform(get("/v3/api-docs/{group}", group)).andExpect(status().isOk());
        }

        JsonNode full = objectMapper.readTree(mockMvc.perform(get("/v3/api-docs/0-all"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        JsonNode task = full.path("paths").path("/api/workspaces/{workspaceId}/tasks/{id}");
        assertThat(task.has("put")).isTrue();
        assertThat(task.has("patch")).isTrue();
        assertThat(task.path("patch").at("/tags/0").asText()).isEqualTo("Tasks");
    }

    @Test
    void appQuickstartLinksPointToOperationsInTheSameSpec() throws Exception {
        JsonNode spec = objectMapper.readTree(mockMvc.perform(get("/v3/api-docs/app"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        var links = java.util.regex.Pattern.compile("\\]\\(#/([^/]+)/([^)]+)\\)")
                .matcher(spec.at("/info/description").asText());
        var targets = new java.util.HashSet<String>();
        spec.path("paths").elements().forEachRemaining(path -> path.elements().forEachRemaining(operation ->
                operation.path("tags").forEach(tag ->
                        targets.add(tag.asText() + "/" + operation.path("operationId").asText()))));
        var quickstart = new ArrayList<String>();
        while (links.find()) quickstart.add(links.group(1) + "/" + links.group(2));
        assertThat(quickstart).hasSize(4);
        assertThat(targets).containsAll(quickstart);
    }

    @Test
    void boardReadGroupShowsOnlyTheReadingFlow() throws Exception {
        mockMvc.perform(get("/swagger"))
                .andExpect(status().is3xxRedirection())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl("/swagger-ui.html"));
        JsonNode spec = objectMapper.readTree(mockMvc.perform(get("/v3/api-docs/board-read"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        assertThat(spec.at("/servers/0/url").asText()).isEqualTo("/");
        assertThat(spec.at("/info/description").asText()).contains("doneLimit", "tasks", "cards");
        JsonNode paths = spec.path("paths");
        assertThat(paths.size()).isEqualTo(5);
        assertThat(paths.path("/api/workspaces/{workspaceId}/board/init").has("get")).isTrue();
        assertThat(paths.path("/api/workspaces/{workspaceId}/tasks/{id}").has("patch")).isFalse();
    }

    @Test
    @DisplayName("Legacy guruhidagi har bir operatsiya deprecated")
    void testLegacyOpenApiContainsOnlyDeprecatedOperations() throws Exception {
        MvcResult result = mockMvc.perform(get("/v3/api-docs/legacy"))
                .andExpect(status().isOk())
                .andReturn();

        String content = result.getResponse().getContentAsString();
        assertThat(content).isNotBlank();

        JsonNode root = objectMapper.readTree(content);
        JsonNode paths = root.path("paths");
        assertThat(paths.isObject()).isTrue();
        assertThat(paths.path("/api/tasks/{id}").has("get")).isTrue();
        assertThat(paths.path("/api/tasks/{id}/details").has("get")).isFalse();
        paths.forEach(path -> path.fields().forEachRemaining(entry -> {
            if (List.of("get", "post", "put", "patch", "delete", "head", "options", "trace").contains(entry.getKey())) {
                JsonNode operation = entry.getValue();
                assertThat(operation.path("deprecated").asBoolean())
                        .as(operation.path("operationId").asText()).isTrue();
            }
        }));
    }
}
