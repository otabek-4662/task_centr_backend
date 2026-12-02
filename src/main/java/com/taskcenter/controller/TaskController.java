package com.taskcenter.controller;

import com.taskcenter.dto.ApiResponse;
import com.taskcenter.dto.TaskAssignRequest;
import com.taskcenter.dto.TaskCreateRequest;
import com.taskcenter.dto.TaskDto;
import com.taskcenter.dto.TaskFilterRequest;
import com.taskcenter.dto.TaskReorderRequest;
import com.taskcenter.dto.TaskUpdateRequest;
import com.taskcenter.dto.TaskWorklogCreateRequest;
import com.taskcenter.dto.TaskWorklogDto;
import com.taskcenter.exception.BadRequestException;
import com.taskcenter.model.User;
import com.taskcenter.service.TaskService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@Tag(name = "Tasks", description = "Vazifalar (Tasks) bilan ishlash API lari")
@SecurityRequirement(name = "bearerAuth")
@RestController
@RequestMapping("/api/workspaces/{workspaceId}/tasks")
public class TaskController {

    private final TaskService taskService;

    public TaskController(TaskService taskService) {
        this.taskService = taskService;
    }

    @Operation(
            operationId = "listWorkspaceTasks",
            summary = "Workspace ga tegishli vazifalar ro'yxatini olish (qidiruv, filter va pagination bilan)",
            description = "Vazifalarni columnId, priority, assigneeId va search orqali filtrlash mumkin. archivedOnly=true faqat arxivni, includeArchived=true faol va arxivdagi vazifalarni qaytaradi. Sahifalash uchun page, size, sort ishlatiladi."
    )
    @GetMapping
    public ApiResponse<Page<TaskDto>> getTasks(
            @Parameter(description = "Ishchi maydon (workspace) ID si", example = "550e8400-e29b-41d4-a716-446655440000")
            @PathVariable String workspaceId,
            @AuthenticationPrincipal User currentUser,
            @ParameterObject @ModelAttribute TaskFilterRequest filter,
            @ParameterObject @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable) {
        Page<TaskDto> tasks = taskService.getTasksByWorkspace(workspaceId, currentUser, filter, pageable);
        return ApiResponse.success("ok", tasks);
    }

    @Operation(
            operationId = "getWorkspaceTaskById",
            summary = "Bitta vazifani ID orqali olish (batafsil ma'lumotlari bilan)",
            description = "Vazifaning barcha maydonlari, biriktirilgan yo'nalishlari (directions), teglari (labels), ijrochilari (assignees) va sharhlari sonini qaytaradi."
    )
    @GetMapping("/{id}")
    public ApiResponse<TaskDto> getTaskById(
            @Parameter(description = "Ishchi maydon (workspace) ID si", example = "550e8400-e29b-41d4-a716-446655440000")
            @PathVariable String workspaceId,
            @Parameter(description = "Vazifa (task) ID si", example = "task-uuid-123")
            @PathVariable String id,
            @AuthenticationPrincipal User currentUser) {
        TaskDto task = taskService.getTaskById(workspaceId, id, currentUser);
        return ApiResponse.success("ok", task);
    }

    @Operation(
            operationId = "getTaskSubtasks",
            summary = "Ota vazifaga biriktirilgan ostki vazifalar (Subtasks) ro'yxatini olish",
            description = "Bevosita farzandlarni LexoRank bo'yicha o'sish tartibida qaytaradi. Arxivdagi farzandlar ham kiradi. Farzandlar bo'lmasa data bo'sh massiv."
    )
    @GetMapping("/{id}/subtasks")
    public ApiResponse<List<TaskDto>> getSubtasks(
            @Parameter(description = "Ishchi maydon (workspace) ID si", example = "550e8400-e29b-41d4-a716-446655440000")
            @PathVariable String workspaceId,
            @Parameter(description = "Ota vazifa (parent task) ID si", example = "task-uuid-123")
            @PathVariable String id,
            @AuthenticationPrincipal User currentUser) {
        List<TaskDto> subtasks = taskService.getSubtasks(workspaceId, id, currentUser);
        return ApiResponse.success("ok", subtasks);
    }

    @Operation(
            operationId = "getTaskWorklogs",
            summary = "Vazifa bo'yicha sarflangan ish vaqti (Worklogs) tarixini olish",
            description = "Vaqt qaydlarini createdAt bo'yicha yangidan eskiga qaytaradi. Qaydlar bo'lmasa data bo'sh massiv."
    )
    @GetMapping("/{id}/worklogs")
    public ApiResponse<List<TaskWorklogDto>> getWorklogs(
            @Parameter(description = "Ishchi maydon (workspace) ID si", example = "550e8400-e29b-41d4-a716-446655440000")
            @PathVariable String workspaceId,
            @Parameter(description = "Vazifa (task) ID si", example = "task-uuid-123")
            @PathVariable String id,
            @AuthenticationPrincipal User currentUser) {
        List<TaskWorklogDto> worklogs = taskService.getWorklogs(workspaceId, id, currentUser);
        return ApiResponse.success("ok", worklogs);
    }

    @Operation(
            operationId = "addTaskWorklog",
            summary = "Vazifaga sarflangan ish vaqtini (Worklog) qo'shish",
            description = "Musbat soatni yuboring, masalan 1.5. Sana berilmasa Toshkentdagi bugungi sana olinadi. Javobda yangi qayd keladi. Jami loggedHours uchun taskni qayta o'qing."
    )
    @PostMapping("/{id}/worklogs")
    public ApiResponse<TaskWorklogDto> addWorklog(
            @Parameter(description = "Ishchi maydon (workspace) ID si", example = "550e8400-e29b-41d4-a716-446655440000")
            @PathVariable String workspaceId,
            @Parameter(description = "Vazifa (task) ID si", example = "task-uuid-123")
            @PathVariable String id,
            @Valid @RequestBody TaskWorklogCreateRequest request,
            @AuthenticationPrincipal User currentUser) {
        TaskWorklogDto worklog = taskService.addWorklog(workspaceId, id, request, currentUser);
        return ApiResponse.success("Ish vaqti muvaffaqiyatli qayd etildi", worklog);
    }

    @Operation(
            operationId = "createWorkspaceTask",
            summary = "Yangi vazifa yaratish",
            description = "columnId va title majburiy. Ijrochilar uchun assigneeIds, yo'nalishlar uchun directionIds, teglar uchun labelIds yuborish mumkin. Javobdagi data.id keyingi task amallarida ishlatiladi."
    )
    @PostMapping
    public ApiResponse<TaskDto> createTask(
            @Parameter(description = "Ishchi maydon (workspace) ID si", example = "550e8400-e29b-41d4-a716-446655440000")
            @PathVariable String workspaceId,
            @Valid @RequestBody TaskCreateRequest request,
            @AuthenticationPrincipal User currentUser) {
        TaskDto task = taskService.createTask(workspaceId, request, currentUser);
        return ApiResponse.success("Bosh og'riq yaratildi", task);
    }

    @Operation(
            operationId = "updateWorkspaceTask",
            summary = "Vazifani yangilash (PUT moslik yo'li)",
            deprecated = true,
            description = "PATCH bilan bir xil yangilash qoidalari ishlaydi. Yangi integratsiyalarda shu manzilga PATCH yuboring."
    )
    @PutMapping("/{id}")
    @Deprecated
    public ApiResponse<TaskDto> updateTask(
            @Parameter(description = "Ishchi maydon (workspace) ID si", example = "550e8400-e29b-41d4-a716-446655440000")
            @PathVariable String workspaceId,
            @Parameter(description = "Vazifa (task) ID si", example = "task-uuid-123")
            @PathVariable String id,
            @Valid @RequestBody TaskUpdateRequest request,
            @AuthenticationPrincipal User currentUser) {
        ApiResponse<TaskDto> updated = patchTask(workspaceId, id, request, currentUser);
        return ApiResponse.success("Bosh og'riq yangilandi", updated.getData());
    }

    @Operation(
            operationId = "patchWorkspaceTask",
            summary = "Vazifani qisman yangilash",
            description = """
                    Berilmagan maydonlar saqlanadi. parentId, dueDate va estimatedHours qiymatini tozalash uchun null yuboring.
                    assigneeIds, directionIds yoki labelIds berilsa, tegishli ro'yxat almashtiriladi. Boshqa alias yuborilmagan bo'lsa, bo'sh massiv ro'yxatni tozalaydi.
                    """
    )
    @PatchMapping("/{id}")
    public ApiResponse<TaskDto> patchTask(
            @Parameter(description = "Ishchi maydon (workspace) ID si", example = "550e8400-e29b-41d4-a716-446655440000")
            @PathVariable String workspaceId,
            @Parameter(description = "Vazifa (task) ID si", example = "task-uuid-123")
            @PathVariable String id,
            @io.swagger.v3.oas.annotations.parameters.RequestBody(required = true, content = @Content(
                    mediaType = MediaType.APPLICATION_JSON_VALUE,
                    schema = @Schema(implementation = TaskUpdateRequest.class),
                    examples = {
                            @ExampleObject(name = "titleOnly", summary = "Faqat sarlavhani yangilash",
                                    value = "{\"title\":\"Yangilangan vazifa\"}"),
                            @ExampleObject(name = "clearDueDate", summary = "Muddatni tozalash",
                                    value = "{\"dueDate\":null}"),
                            @ExampleObject(name = "replaceAssignees", summary = "Ijrochilarni almashtirish",
                                    description = "Namuna ID o'rniga workspace a'zosining haqiqiy ID sini kiriting.",
                                    value = "{\"assigneeIds\":[\"550e8400-e29b-41d4-a716-446655440000\"]}")
                    }))
            @Valid @RequestBody TaskUpdateRequest request,
            @AuthenticationPrincipal User currentUser) {
        TaskDto task = taskService.updateTask(workspaceId, id, request, currentUser);
        return ApiResponse.success("Task yangilandi", task);
    }

    @Operation(
            operationId = "reorderWorkspaceTask",
            summary = "Vazifaning o'rnini (rank) va ustunini yangilash (Lexorank)",
            description = "Kanban doskasida kartochkani sudrab ko'chirish (drag-and-drop) natijasida uning yangi ustunini va prevRank/nextRank asosida LexoRank tartibini yangilaydi. Agar rank uzunligi chegaradan oshsa, ustun avtomatik rebalance qilinadi."
    )
    @PatchMapping("/{id}/reorder")
    public ApiResponse<TaskDto> reorderTask(
            @Parameter(description = "Ishchi maydon (workspace) ID si", example = "550e8400-e29b-41d4-a716-446655440000")
            @PathVariable String workspaceId,
            @Parameter(description = "Vazifa (task) ID si", example = "task-uuid-123")
            @PathVariable String id,
            @Valid @RequestBody TaskReorderRequest request,
            @AuthenticationPrincipal User currentUser) {
        TaskDto task = taskService.reorderTask(workspaceId, id, request, currentUser);
        return ApiResponse.success("Vazifa tartibi yangilandi", task);
    }

    @Operation(
            operationId = "rebalanceColumnLexoRanks",
            deprecated = true,
            summary = "Ustundagi barcha vazifalar LexoRank tartibini qayta muvozanatlash (Rebalance)",
            description = "Butun ustundagi, shu jumladan arxivdagi vazifalarning LexoRank qiymatlarini qayta taqsimlaydi. Body yuborilmaydi. Bo'sh ustunda data bo'sh massiv."
    )
    @PostMapping("/columns/{columnId}/rebalance")
    @Deprecated
    public ApiResponse<List<TaskDto>> rebalanceColumnRanks(
            @Parameter(description = "Ishchi maydon (workspace) ID si", example = "550e8400-e29b-41d4-a716-446655440000")
            @PathVariable String workspaceId,
            @Parameter(description = "Ustun (column) ID si", example = "col-uuid-123")
            @PathVariable String columnId,
            @AuthenticationPrincipal User currentUser) {
        List<TaskDto> tasks = taskService.rebalanceColumnRanks(workspaceId, columnId, currentUser);
        return ApiResponse.success("Ustun vazifalari tartibi qayta muvozanatlandi", tasks);
    }

    @Operation(
            operationId = "toggleTaskWatch",
            summary = "Vazifani kuzatish / kuzatishni to'xtatish (Watch)",
            description = "Joriy foydalanuvchining kuzatuv holatini teskarisiga o'zgartiradi. Body yuborilmaydi. 200 javobida data null. Yangi holatni GET task javobidagi watchers dan oling."
    )
    @PostMapping("/{id}/watch")
    public ApiResponse<Void> watchTask(
            @Parameter(description = "Ishchi maydon (workspace) ID si", example = "550e8400-e29b-41d4-a716-446655440000")
            @PathVariable String workspaceId,
            @Parameter(description = "Vazifa (task) ID si", example = "task-uuid-123")
            @PathVariable String id,
            @AuthenticationPrincipal User currentUser) {
        taskService.toggleWatch(workspaceId, id, currentUser);
        return ApiResponse.success("Kuzatuv holati o'zgartirildi", null);
    }

    @Operation(
            operationId = "deleteWorkspaceTask",
            summary = "Vazifani o'chirish",
            description = "Vazifani soft-delete qiladi. Faqat ruxsatga ega a'zolar bajara oladi."
    )
    @DeleteMapping("/{id}")
    public ApiResponse<Void> deleteTask(
            @Parameter(description = "Ishchi maydon (workspace) ID si", example = "550e8400-e29b-41d4-a716-446655440000")
            @PathVariable String workspaceId,
            @Parameter(description = "Vazifa (task) ID si", example = "task-uuid-123")
            @PathVariable String id,
            @AuthenticationPrincipal User currentUser) {
        taskService.deleteTask(workspaceId, id, currentUser);
        return ApiResponse.success("Bosh og'riq o'chirildi", null);
    }

    @Operation(
            operationId = "archiveWorkspaceTask",
            summary = "Vazifani arxivga olish",
            description = "Vazifani faol doskadan yashirib, arxivlanganlar ro'yxatiga o'tkazadi."
    )
    @PostMapping("/{id}/archive")
    public ApiResponse<TaskDto> archiveTask(
            @Parameter(description = "Ishchi maydon (workspace) ID si", example = "550e8400-e29b-41d4-a716-446655440000")
            @PathVariable String workspaceId,
            @Parameter(description = "Vazifa (task) ID si", example = "task-uuid-123")
            @PathVariable String id,
            @AuthenticationPrincipal User currentUser) {
        TaskDto task = taskService.toggleArchive(workspaceId, id, true, currentUser);
        return ApiResponse.success("Vazifa arxivlandi", task);
    }

    @Operation(
            operationId = "unarchiveWorkspaceTask",
            summary = "Vazifani arxivdan chiqarish",
            description = "Arxivlangan vazifani qaytadan faol doskaga qaytaradi."
    )
    @PostMapping("/{id}/unarchive")
    public ApiResponse<TaskDto> unarchiveTask(
            @Parameter(description = "Ishchi maydon (workspace) ID si", example = "550e8400-e29b-41d4-a716-446655440000")
            @PathVariable String workspaceId,
            @Parameter(description = "Vazifa (task) ID si", example = "task-uuid-123")
            @PathVariable String id,
            @AuthenticationPrincipal User currentUser) {
        TaskDto task = taskService.toggleArchive(workspaceId, id, false, currentUser);
        return ApiResponse.success("Vazifa arxivdan chiqarildi", task);
    }

    @Operation(
            operationId = "toggleTaskAssignee",
            summary = "Vazifaga foydalanuvchini biriktirish / olib tashlash",
            description = """
                    Bitta ijrochini qo'shish yoki olib tashlash uchun query yoki body orqali userId yuboring. Query qiymati ustun.
                    Body'da null bo'lmagan assigneeIds kelsa, ro'yxat almashtiriladi va userId ishlatilmaydi. Bo'sh massiv ro'yxatni tozalaydi.
                    Yangi integratsiyalarda ro'yxatni almashtirishni asosiy task PATCH orqali bajaring.
                    """
    )
    @PostMapping("/{id}/assign")
    public ApiResponse<TaskDto> assignTask(
            @Parameter(description = "Ishchi maydon (workspace) ID si", example = "550e8400-e29b-41d4-a716-446655440000")
            @PathVariable String workspaceId,
            @Parameter(description = "Vazifa (task) ID si", example = "task-uuid-123")
            @PathVariable String id,
            @Parameter(description = "Toggle qilinadigan foydalanuvchi ID si. Body'da selektor bo'lmasa yuborish kerak.", example = "user-uuid-123")
            @RequestParam(required = false) String userId,
            @io.swagger.v3.oas.annotations.parameters.RequestBody(content = @Content(
                    mediaType = MediaType.APPLICATION_JSON_VALUE,
                    schema = @Schema(implementation = TaskAssignRequest.class),
                    examples = {
                            @ExampleObject(name = "toggleUser", summary = "Bitta ijrochini qo'shish yoki olib tashlash",
                                    description = "Namuna ID o'rniga foydalanuvchining haqiqiy ID sini kiriting.",
                                    value = "{\"userId\":\"550e8400-e29b-41d4-a716-446655440000\"}"),
                            @ExampleObject(name = "replaceAssignees", summary = "Moslik uchun to'liq ro'yxat",
                                    description = "Namuna ID o'rniga workspace a'zolarining haqiqiy ID larini kiriting.",
                                    value = "{\"assigneeIds\":[\"550e8400-e29b-41d4-a716-446655440000\"]}")
                    }))
            @RequestBody(required = false) TaskAssignRequest request,
            @AuthenticationPrincipal User currentUser) {
        String targetUserId = userId;
        if (targetUserId == null && request != null) {
            targetUserId = request.getUserId();
        }

        if (request != null && request.getAssigneeIds() != null) {
            TaskUpdateRequest updateReq = new TaskUpdateRequest();
            updateReq.setAssigneeIds(request.getAssigneeIds());
            TaskDto task = taskService.updateTask(workspaceId, id, updateReq, currentUser);
            return ApiResponse.success("Biriktirilgan foydalanuvchilar yangilandi", task);
        }

        if (targetUserId == null || targetUserId.isBlank()) {
            throw new BadRequestException("userId yoki assigneeIds ko'rsatilishi shart");
        }

        TaskDto task = taskService.toggleAssignee(workspaceId, id, targetUserId, currentUser);
        return ApiResponse.success("Biriktirilgan foydalanuvchilar yangilandi", task);
    }
}
