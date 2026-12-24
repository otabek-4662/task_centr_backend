package com.taskcenter.service;

import com.taskcenter.dto.ColumnCreateRequest;
import com.taskcenter.dto.ColumnDto;
import com.taskcenter.dto.TaskDto;
import com.taskcenter.model.Task;
import com.taskcenter.dto.ColumnPatchRequest;
import com.taskcenter.dto.ColumnReorderItem;
import com.taskcenter.exception.ResourceNotFoundException;
import com.taskcenter.model.BoardColumn;
import com.taskcenter.model.User;
import com.taskcenter.repository.ColumnRepository;
import com.taskcenter.repository.TaskRepository;
import com.taskcenter.dto.WebSocketEvent;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Service
public class ColumnService {

    private final ColumnRepository columnRepository;
    private final TaskRepository taskRepository;
    private final WorkspaceAuthorizationService authorizationService;
    private final WebSocketNotifier webSocketNotifier;

    public ColumnService(ColumnRepository columnRepository,
                         TaskRepository taskRepository,
                         WorkspaceAuthorizationService authorizationService,
                         WebSocketNotifier webSocketNotifier) {
        this.columnRepository = columnRepository;
        this.taskRepository = taskRepository;
        this.authorizationService = authorizationService;
        this.webSocketNotifier = webSocketNotifier;
    }

    @Transactional(readOnly = true)
    public List<ColumnDto> getColumns(String workspaceId, User currentUser) {
        authorizationService.checkAccess(workspaceId, currentUser);
        List<BoardColumn> columns = columnRepository.findByWorkspaceIdOrderByOrderAsc(workspaceId);
        if (columns.isEmpty()) return List.of();
        Map<String, List<Task>> byColumn = BoardTasks.groupByColumn(taskRepository.findVisibleBoardTasks(workspaceId, null));
        return columns.stream().map(column -> ColumnDto.fromEntity(column,
                byColumn.getOrDefault(column.getId(), List.of()).stream().map(TaskDto::fromEntity).toList()))
                .toList();
    }

    @Transactional
    @CacheEvict(value = "columns", key = "#workspaceId")
    public ColumnDto createColumn(String workspaceId, ColumnCreateRequest request, User currentUser) {
        authorizationService.checkAdmin(workspaceId, currentUser);
        authorizationService.lockForMutation(workspaceId);

        Integer order = request.getOrder();
        if (order == null || order <= 0) {
            order = columnRepository.findMaxOrderByWorkspaceId(workspaceId) + 1;
        }

        Boolean isDone = request.getIsDone() != null ? request.getIsDone() : false;
        Integer wipLimit = (request.getWipLimit() != null && request.getWipLimit() > 0) ? request.getWipLimit() : null;

        BoardColumn column = BoardColumn.builder()
                .workspaceId(workspaceId)
                .title(request.getTitle())
                .order(order)
                .isDone(isDone)
                .wipLimit(wipLimit)
                .build();

        BoardColumn saved = columnRepository.save(column);
        ColumnDto dto = ColumnDto.fromEntity(saved);
        
        webSocketNotifier.notifyWorkspace(workspaceId, WebSocketEvent.builder()
                .type("COLUMN_CREATED")
                .workspaceId(workspaceId)
                .data(dto)
                .build());
                
        return dto;
    }

    private BoardColumn getColumnAndValidateWorkspace(String id, String workspaceId) {
        return columnRepository.findByIdAndWorkspaceId(id, workspaceId)
                .or(() -> columnRepository.findById(id).filter(c -> workspaceId.equals(c.getWorkspaceId())))
                .orElseThrow(() -> new ResourceNotFoundException("Column topilmadi: " + id));
    }

    @Transactional
    @CacheEvict(value = "columns", key = "#workspaceId")
    public ColumnDto updateColumn(String workspaceId, String id, ColumnCreateRequest request, User currentUser) {
        authorizationService.checkAdmin(workspaceId, currentUser);
        authorizationService.lockForMutation(workspaceId);

        BoardColumn column = getColumnAndValidateWorkspace(id, workspaceId);

        if (request.getTitle() != null) {
            if (Boolean.TRUE.equals(column.getIsDefault()) && !column.getTitle().equals(request.getTitle())) {
                throw new com.taskcenter.exception.BadRequestException("Standart (isDefault) ustunlar nomini o'zgartirish mumkin emas");
            }
            column.setTitle(request.getTitle());
        }
        if (request.getOrder() != null) {
            column.setOrder(request.getOrder());
        }
        if (request.getIsDone() != null) {
            column.setIsDone(request.getIsDone());
        }
        if (request.getWipLimit() != null) {
            column.setWipLimit(request.getWipLimit() > 0 ? request.getWipLimit() : null);
        }

        BoardColumn saved = columnRepository.save(column);
        ColumnDto dto = ColumnDto.fromEntity(saved);
        
        webSocketNotifier.notifyWorkspace(workspaceId, WebSocketEvent.builder()
                .type("COLUMN_UPDATED")
                .workspaceId(workspaceId)
                .data(dto)
                .build());
                
        return dto;
    }

    @Transactional
    @CacheEvict(value = "columns", key = "#workspaceId")
    public ColumnDto patchColumn(String workspaceId, String id, ColumnPatchRequest request, User currentUser) {
        authorizationService.checkAdmin(workspaceId, currentUser);
        authorizationService.lockForMutation(workspaceId);

        BoardColumn column = getColumnAndValidateWorkspace(id, workspaceId);

        if (request.getTitle() != null) {
            if (Boolean.TRUE.equals(column.getIsDefault()) && !column.getTitle().equals(request.getTitle())) {
                throw new com.taskcenter.exception.BadRequestException("Standart (isDefault) ustunlar nomini o'zgartirish mumkin emas");
            }
            column.setTitle(request.getTitle());
        }
        if (request.getOrder() != null) {
            column.setOrder(request.getOrder());
        }
        if (request.getIsDone() != null) {
            column.setIsDone(request.getIsDone());
        }
        if (request.getWipLimit() != null) {
            column.setWipLimit(request.getWipLimit() > 0 ? request.getWipLimit() : null);
        }

        BoardColumn saved = columnRepository.save(column);
        ColumnDto dto = ColumnDto.fromEntity(saved);
        
        webSocketNotifier.notifyWorkspace(workspaceId, WebSocketEvent.builder()
                .type("COLUMN_UPDATED")
                .workspaceId(workspaceId)
                .data(dto)
                .build());
                
        return dto;
    }

    @Transactional
    @CacheEvict(value = "columns", key = "#workspaceId")
    public List<ColumnDto> reorderColumns(String workspaceId, List<ColumnReorderItem> items, User currentUser) {
        authorizationService.checkAdmin(workspaceId, currentUser);
        authorizationService.lockForMutation(workspaceId);
        // Legacy PATCH allows sparse positions. Validate the final order including untouched columns.
        if (items == null || items.isEmpty()) throw invalidOrder();
        var updates = new java.util.HashMap<String, Integer>();
        for (var item : items) {
            if (item == null || item.getId() == null || item.getId().isBlank() || item.getOrder() == null
                    || item.getOrder() < 0 || updates.put(item.getId(), item.getOrder()) != null) throw invalidOrder();
        }
        List<BoardColumn> allColumns = columnRepository.findByWorkspaceIdOrderByOrderAsc(workspaceId);
        Map<String, BoardColumn> byId = allColumns.stream()
                .collect(java.util.stream.Collectors.toMap(BoardColumn::getId, c -> c));
        var positions = new java.util.HashSet<Integer>();
        for (var column : allColumns) {
            Integer order = updates.getOrDefault(column.getId(), column.getOrder());
            if (!positions.add(order)) throw invalidOrder();
        }
        if (!byId.keySet().containsAll(updates.keySet())) {
            throw new ResourceNotFoundException("Column topilmadi");
        }

        List<BoardColumn> changed = new ArrayList<>();
        for (ColumnReorderItem item : items) {
            BoardColumn column = byId.get(item.getId());
            column.setOrder(item.getOrder());
            changed.add(column);
        }
        List<ColumnDto> result = reorderedColumnDtos(workspaceId, changed);

        webSocketNotifier.notifyWorkspace(workspaceId, WebSocketEvent.builder()
                .type("COLUMNS_REORDERED")
                .workspaceId(workspaceId)
                .data(result)
                .build());
                
        return result;
    }

    @Transactional
    @CacheEvict(value = "columns", key = "#workspaceId")
    public List<ColumnDto> reorderColumnsByIds(String workspaceId, List<String> columnIds, User currentUser) {
        authorizationService.checkAdmin(workspaceId, currentUser);
        authorizationService.lockForMutation(workspaceId);
        List<BoardColumn> allColumns = columnRepository.findByWorkspaceIdOrderByOrderAsc(workspaceId);
        Map<String, BoardColumn> byId = validatePermutation(allColumns, columnIds);

        List<BoardColumn> changed = new ArrayList<>();
        for (int i = 0; i < columnIds.size(); i++) {
            BoardColumn column = byId.get(columnIds.get(i));
            column.setOrder(i + 1);
            changed.add(column);
        }
        List<ColumnDto> result = reorderedColumnDtos(workspaceId, changed);

        webSocketNotifier.notifyWorkspace(workspaceId, WebSocketEvent.builder()
                .type("COLUMNS_REORDERED")
                .workspaceId(workspaceId)
                .data(result)
                .build());
                
        return result;
    }

    @Transactional
    @CacheEvict(value = "columns", key = "#workspaceId")
    public void deleteColumn(String workspaceId, String id, User currentUser) {
        authorizationService.checkAdmin(workspaceId, currentUser);
        authorizationService.lockForMutation(workspaceId);

        BoardColumn column = getColumnAndValidateWorkspace(id, workspaceId);

        if (Boolean.TRUE.equals(column.getIsDefault())) {
            throw new com.taskcenter.exception.BadRequestException("Standart (isDefault) ustunlarni o'chirish mumkin emas");
        }

        // Archiving does not make a column empty. Never cascade-delete tasks via this endpoint.
        if (taskRepository.existsByWorkspaceIdAndColumnId(workspaceId, id)) {
            throw new com.taskcenter.exception.BadRequestException("Ustunda vazifalar bor. Avval ularni boshqa ustunga ko‘chiring.");
        }
        columnRepository.deleteById(id);
        
        webSocketNotifier.notifyWorkspace(workspaceId, WebSocketEvent.builder()
                .type("COLUMN_DELETED")
                .workspaceId(workspaceId)
                .data(java.util.Map.of("id", id))
                .build());
    }

    private Map<String, BoardColumn> validatePermutation(List<BoardColumn> columns, List<String> ids) {
        if (ids == null || ids.isEmpty()) throw invalidOrder();
        Map<String, BoardColumn> byId = columns.stream()
                .collect(java.util.stream.Collectors.toMap(BoardColumn::getId, c -> c));
        var supplied = new java.util.HashSet<>(ids);
        if (columns.size() != ids.size() || ids.size() != supplied.size()
                || !byId.keySet().equals(supplied)) throw invalidOrder();
        return byId;
    }

    // Save/flush after validating all items, then hydrate cards in one scoped read.
    // The legacy REST and COLUMNS_REORDERED payload still contain the same full task arrays.
    private List<ColumnDto> reorderedColumnDtos(String workspaceId, List<BoardColumn> changed) {
        List<BoardColumn> saved = columnRepository.saveAll(changed);
        List<String> changedIds = saved.stream().map(BoardColumn::getId).toList();
        Map<String, List<Task>> tasksByColumn = BoardTasks.groupByColumn(
                taskRepository.findVisibleTasksForColumns(workspaceId, changedIds));
        return saved.stream().map(column -> ColumnDto.fromEntity(column,
                tasksByColumn.getOrDefault(column.getId(), List.of()).stream().map(TaskDto::fromEntity).toList()))
                .toList();
    }

    private com.taskcenter.exception.BadRequestException invalidOrder() {
        return new com.taskcenter.exception.BadRequestException("Ustunlar yoki ularning tartibi noto‘g‘ri");
    }
}
