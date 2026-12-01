package com.taskcenter.config;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.servers.Server;
import io.swagger.v3.oas.models.tags.Tag;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springdoc.core.models.GroupedOpenApi;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.List;
import java.util.Map;

@Configuration
public class TaskWorkflowOpenApiConfig {

    private static final String SETUP = "1. Boshlash";
    private static final String TASKS = "2. Task yaratish va tahrirlash";
    private static final String PEOPLE = "3. Ijrochilar va kuzatuv";
    private static final String WORKLOGS = "4. Worklogs";
    private static final String SUBTASKS = "5. Subtasks";
    private static final String KANBAN = "6. Kanban tartibi";
    private static final String V2_CREATE = "7. V2 create";

    private static final Map<String, String> WORKFLOW_TAGS = Map.ofEntries(
            Map.entry("registerUser", SETUP),
            Map.entry("loginUser", SETUP),
            Map.entry("createWorkspace", SETUP),
            Map.entry("getWorkspaceColumns", SETUP),
            Map.entry("getWorkspaceMembers", SETUP),
            Map.entry("getWorkspaceDirections", SETUP),
            Map.entry("getWorkspaceLabels", SETUP),
            Map.entry("createWorkspaceTask", TASKS),
            Map.entry("getWorkspaceTaskById", TASKS),
            Map.entry("patchWorkspaceTask", TASKS),
            Map.entry("toggleTaskAssignee", PEOPLE),
            Map.entry("toggleTaskWatch", PEOPLE),
            Map.entry("getTaskWorklogs", WORKLOGS),
            Map.entry("addTaskWorklog", WORKLOGS),
            Map.entry("getTaskSubtasks", SUBTASKS),
            Map.entry("reorderWorkspaceTask", KANBAN),
            Map.entry("rebalanceColumnLexoRanks", KANBAN),
            Map.entry("createTaskV2", V2_CREATE)
    );

    @Bean
    public GroupedOpenApi taskWorkflowOpenApi(OpenApiCustomizer globalErrorResponsesCustomizer) {
        return GroupedOpenApi.builder()
                .group("task-workflow")
                .displayName("Task sinovi")
                .addOpenApiMethodFilter(method -> {
                    Operation operation = method.getAnnotation(Operation.class);
                    return operation != null && WORKFLOW_TAGS.containsKey(operation.operationId());
                })
                .addOpenApiCustomizer(globalErrorResponsesCustomizer)
                .addOpenApiCustomizer(this::describeWorkflow)
                .build();
    }

    private void describeWorkflow(OpenAPI openApi) {
        openApi.setInfo(new Info()
                .title("Task sinovi")
                .version(openApi.getInfo().getVersion())
                .description("""
                        1. Register yoki login javobidagi `data.token` qiymatini **Authorize** oynasiga kiriting.
                        2. Workspace yarating va javobdagi `data.id`ni `workspaceId` sifatida oling.
                        3. Ustunlar ro‘yxatidan `columnId`, task yaratish javobidan `id`ni oling.
                        4. Olingan ID’lar bilan PATCH, worklog, watch yoki subtasks amallarini sinang.

                        Ijrochi, yo‘nalish va teg ID’larini tegishli workspace ro‘yxatlaridan oling.
                        ID namunalari o‘rniga joriy test muhitidagi haqiqiy ID’lardan foydalaning.
                        Barcha endpointlar uchun Swagger menyusida **0. Barchasi (All APIs)**ni tanlang.
                        """));
        openApi.setServers(List.of(new Server().url("/").description("Swagger ochilgan server")));
        openApi.setTags(List.of(
                new Tag().name(SETUP).description("JWT, workspace, ustun, ijrochi, yo‘nalish va teg ID’larini olish."),
                new Tag().name(TASKS).description("Asosiy task create, read va PATCH amallari."),
                new Tag().name(PEOPLE).description("Ijrochilar ro‘yxati va shaxsiy kuzatuv."),
                new Tag().name(WORKLOGS).description("Vaqt qaydi tarixi va yangi qayd."),
                new Tag().name(SUBTASKS).description("Taskning bevosita bolalari."),
                new Tag().name(KANBAN).description("Bitta kartani ko‘chirish va butun ustunni qayta tartiblash."),
                new Tag().name(V2_CREATE).description("V2 bilan ishlayotgan klientlar uchun alohida create shartnomasi.")
        ));
        openApi.getPaths().values().forEach(path -> path.readOperations().forEach(operation ->
                operation.setTags(List.of(WORKFLOW_TAGS.get(operation.getOperationId())))));
    }
}
