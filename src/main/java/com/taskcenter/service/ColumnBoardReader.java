package com.taskcenter.service;

import com.taskcenter.dto.ColumnDto;
import com.taskcenter.dto.TaskDto;
import com.taskcenter.model.BoardColumn;
import com.taskcenter.model.Task;
import com.taskcenter.model.User;
import com.taskcenter.repository.ColumnRepository;
import com.taskcenter.repository.TaskChecklistItemRepository;
import com.taskcenter.repository.TaskChecklistItemRepository.Progress;
import com.taskcenter.repository.TaskRepository;
import jakarta.persistence.EntityManager;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.hibernate.Hibernate;
import org.hibernate.Session;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class ColumnBoardReader {
    private static final int CHECKLIST_BATCH_SIZE = 1_000;
    private final ColumnRepository columns;
    private final TaskRepository tasks;
    private final TaskChecklistItemRepository checklists;
    private final WorkspaceAuthorizationService authorization;
    private final EntityManager entityManager;

    @Transactional(readOnly = true)
    public Snapshot read(String workspaceId, User user) {
        authorization.checkAccess(workspaceId, user);
        List<BoardColumn> orderedColumns = columns.findByWorkspaceIdOrderByOrderAsc(workspaceId);
        if (orderedColumns.isEmpty()) return new Snapshot(List.of(), List.of(), Map.of());

        List<Task> visibleTasks = loadVisibleTasks(workspaceId);

        Map<String, TaskDto.ChecklistProgress> progress = new HashMap<>();
        List<String> ids = visibleTasks.stream().map(Task::getId).toList();
        for (int start = 0; start < ids.size(); start += CHECKLIST_BATCH_SIZE) {
            var batch = ids.subList(start, Math.min(start + CHECKLIST_BATCH_SIZE, ids.size()));
            for (Progress row : checklists.countProgress(batch)) {
                progress.put(row.getTaskId(), new TaskDto.ChecklistProgress(
                        Math.toIntExact(row.getTotal()), Math.toIntExact(row.getCompleted())));
            }
        }
        return new Snapshot(orderedColumns, visibleTasks, progress);
    }

    private List<Task> loadVisibleTasks(String workspaceId) {
        Session session = entityManager.unwrap(Session.class);
        boolean previous = session.isSubselectFetchingEnabled();
        session.setSubselectFetchingEnabled(true);
        try {
            // Load each collection using the workspace-scoped task selection.
            List<Task> visibleTasks = tasks.findVisibleBoardTasks(workspaceId, null);
            for (Task task : visibleTasks) {
                Hibernate.initialize(task.getLabels());
                Hibernate.initialize(task.getDirections());
                Hibernate.initialize(task.getWatchers());
            }
            return visibleTasks;
        } finally {
            session.setSubselectFetchingEnabled(previous);
        }
    }

    public record Snapshot(List<BoardColumn> columns, List<Task> visibleTasks,
                           Map<String, TaskDto.ChecklistProgress> progress) {
        public List<ColumnDto> toColumns() {
            Map<String, List<Task>> byColumn = BoardTasks.groupByColumn(visibleTasks);
            return columns.stream().map(column -> ColumnDto.fromEntity(column,
                    byColumn.getOrDefault(column.getId(), List.of()).stream()
                            .map(task -> TaskDto.fromEntity(task, null,
                                    progress.getOrDefault(task.getId(), TaskDto.ChecklistProgress.EMPTY)))
                            .toList())).toList();
        }
    }
}
