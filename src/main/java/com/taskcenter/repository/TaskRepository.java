package com.taskcenter.repository;

import com.taskcenter.dto.ColumnTaskCountProjection;
import com.taskcenter.dto.SprintStatsProjection;
import com.taskcenter.dto.TaskFilterRequest;
import com.taskcenter.dto.TelegramReminderTaskDto;
import com.taskcenter.dto.UserTaskStatsProjection;
import com.taskcenter.dto.UserWorkloadProjection;
import com.taskcenter.model.Task;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface TaskRepository extends JpaRepository<Task, String> {
    List<Task> findByColumnIdOrderByLexoRankAsc(String columnId);
    List<Task> findByWorkspaceId(String workspaceId);

    @Query("""
            SELECT t.columnId AS columnId, COUNT(t) AS taskCount,
                   COALESCE(SUM(t.storyPoints), 0) AS storyPoints
            FROM Task t
            WHERE t.workspaceId = :workspaceId AND t.sprintId = :sprintId
              AND (t.isArchived = false OR t.isArchived IS NULL)
            GROUP BY t.columnId
            """)
    List<com.taskcenter.dto.SprintColumnAggregateProjection> getActiveSprintColumnAggregates(
            @Param("workspaceId") String workspaceId, @Param("sprintId") String sprintId);


    @EntityGraph(attributePaths = "assignees")
    List<Task> findByParentIdOrderByLexoRankAsc(String parentId);

    @EntityGraph(attributePaths = "assignees")
    @Query("SELECT t FROM Task t WHERE t.workspaceId = :workspaceId " +
           "AND (:sprintId IS NULL OR t.sprintId = :sprintId) " +
           "AND (t.isArchived = false OR t.isArchived IS NULL) ORDER BY t.columnId, t.lexoRank")
    List<Task> findVisibleBoardTasks(@Param("workspaceId") String workspaceId,
                                     @Param("sprintId") String sprintId);

    // Limit completed columns before loading entities/collections. Keep all unfinished columns.
    @Query(value = """
            SELECT id FROM (
                SELECT t.id, c.is_done AS done,
                       ROW_NUMBER() OVER (PARTITION BY t.column_id ORDER BY t.task_order ASC, t.id ASC) AS pos
                FROM tasks t
                JOIN board_columns c ON c.id = t.column_id AND c.workspace_id = t.workspace_id
                                      AND c.deleted_at IS NULL
                WHERE t.workspace_id = :workspaceId AND t.deleted_at IS NULL
                  AND (t.is_archived = false OR t.is_archived IS NULL)
                  AND (CAST(:sprintId AS varchar) IS NULL OR t.sprint_id = :sprintId)
            ) visible
            WHERE done = false OR done IS NULL OR pos <= :doneLimit
            """, nativeQuery = true)
    List<String> findVisibleBoardTaskIdsWithDoneLimit(@Param("workspaceId") String workspaceId,
                                                     @Param("sprintId") String sprintId,
                                                     @Param("doneLimit") int doneLimit);

    @EntityGraph(attributePaths = "assignees")
    @Query("SELECT t FROM Task t WHERE t.workspaceId = :workspaceId AND t.columnId IN :columnIds " +
           "AND (t.isArchived = false OR t.isArchived IS NULL) ORDER BY t.columnId, t.lexoRank, t.id")
    List<Task> findVisibleTasksForColumns(@Param("workspaceId") String workspaceId,
                                          @Param("columnIds") java.util.Collection<String> columnIds);

    // All downstream tasks that have no remaining unfinished, non-deleted blocker.
    // This single fetch also initializes assignees for the notification fan-out.
    @EntityGraph(attributePaths = "assignees")
    @Query("SELECT DISTINCT t FROM Task t WHERE t.workspaceId = :workspaceId " +
           "AND EXISTS (SELECT 1 FROM TaskDependency edge WHERE edge.taskId = t.id AND edge.dependsOnTaskId = :blockerId) " +
           "AND NOT EXISTS (SELECT 1 FROM Task blocker WHERE " +
           "EXISTS (SELECT 1 FROM TaskDependency edge WHERE edge.taskId = t.id AND edge.dependsOnTaskId = blocker.id) " +
           "AND NOT EXISTS (SELECT 1 FROM BoardColumn c WHERE c.id = blocker.columnId AND c.isDone = true))")
    List<Task> findUnblockedDownstreamTasks(@Param("workspaceId") String workspaceId,
                                            @Param("blockerId") String blockerId);

    @Query("SELECT t FROM Task t WHERE EXISTS (SELECT d.id FROM TaskDependency d " +
           "WHERE d.taskId = :taskId AND d.dependsOnTaskId = t.id) " +
           "AND NOT EXISTS (SELECT c.id FROM BoardColumn c WHERE c.id = t.columnId AND c.isDone = true)")
    List<Task> findUnfinishedBlockers(@Param("taskId") String taskId);

    @Query("SELECT COUNT(t) FROM Task t WHERE t.workspaceId = :workspaceId")
    long countAllByWorkspaceId(@Param("workspaceId") String workspaceId);

    @Query("select t.workspaceId, count(t) from Task t where t.workspaceId in :ids group by t.workspaceId")
    List<Object[]> countGroupedByWorkspaceIds(@Param("ids") java.util.Collection<String> ids);

    @Query("SELECT COUNT(t) FROM Task t JOIN BoardColumn c ON t.columnId = c.id WHERE c.isDone = true")
    long countCompletedTasks();

    @Query("SELECT COUNT(t) FROM Task t JOIN BoardColumn c ON t.columnId = c.id WHERE c.isDone = false OR c.isDone IS NULL")
    long countOpenTasks();

    @EntityGraph(attributePaths = "assignees")
    Optional<Task> findByPublicId(String publicId);

    @EntityGraph(attributePaths = "assignees")
    List<Task> findByPublicIdIn(java.util.Collection<String> publicIds);

    boolean existsByPublicId(String publicId);

    @EntityGraph(attributePaths = "assignees")
    @Query("SELECT t FROM Task t WHERE t.id = :id")
    Optional<Task> findByIdWithDetails(@Param("id") String id);

    @EntityGraph(attributePaths = "assignees")
    @Query("SELECT t FROM Task t WHERE t.id = :id AND t.workspaceId = :workspaceId")
    Optional<Task> findByIdAndWorkspaceIdWithDetails(@Param("id") String id, @Param("workspaceId") String workspaceId);

    Optional<Task> findByIdAndWorkspaceId(String id, String workspaceId);

    @EntityGraph(attributePaths = "assignees")
    @Query("SELECT t FROM Task t WHERE t.id = :id")
    Optional<Task> findByIdWithAssigneesAndWatchers(@Param("id") String id);

    @Query("SELECT t.workspaceId FROM Task t WHERE t.id = :taskId")
    Optional<String> findWorkspaceIdById(@Param("taskId") String taskId);

    @EntityGraph(attributePaths = "assignees")
    @Query("SELECT DISTINCT t FROM Task t WHERE t.workspaceId = :workspaceId ORDER BY t.lexoRank ASC, t.id ASC")
    List<Task> findByWorkspaceIdWithDetails(@Param("workspaceId") String workspaceId);

    @EntityGraph(attributePaths = "assignees")
    @Query("SELECT DISTINCT t FROM Task t WHERE t.workspaceId = :workspaceId")
    List<Task> findByWorkspaceIdWithAssignees(@Param("workspaceId") String workspaceId);

    @Query("SELECT t FROM Task t WHERE t.workspaceId = :workspaceId")
    Page<Task> findByWorkspaceIdPaginated(@Param("workspaceId") String workspaceId, Pageable pageable);

    @Query("SELECT t.id FROM Task t WHERE t.workspaceId = :workspaceId " +
           "AND (:#{#filter.columnId} IS NULL OR t.columnId = :#{#filter.columnId}) " +
           "AND (:#{#filter.priority} IS NULL OR t.priority = :#{#filter.priority}) " +
           "AND (:#{#filter.sprintId} IS NULL OR t.sprintId = :#{#filter.sprintId}) " +
           "AND (:#{#filter.status} IS NULL OR t.columnId = :#{#filter.status}) " +
           "AND (:#{#filter.assigneeId} IS NULL OR EXISTS (SELECT 1 FROM t.assignees a WHERE a.id = :#{#filter.assigneeId})) " +
           "AND (:#{#filter.assignedToMe} IS NULL OR (:#{#filter.assignedToMe} = true AND EXISTS (SELECT 1 FROM t.assignees a2 WHERE a2.id = :#{#filter.currentUserId}))) " +
           "AND (:#{#filter.isOverdue} IS NULL OR (:#{#filter.isOverdue} = true AND t.dueDate < :#{#filter.today})) " +
           "AND (:#{#filter.dueToday} IS NULL OR (:#{#filter.dueToday} = true AND t.dueDate = :#{#filter.today})) " +
           "AND (:#{#filter.dueThisWeek} IS NULL OR (:#{#filter.dueThisWeek} = true AND t.dueDate >= :#{#filter.today} AND t.dueDate <= :#{#filter.endOfWeek})) " +
           "AND ((:#{#filter.archivedOnly} = true AND t.isArchived = true) OR " +
           "(:#{#filter.archivedOnly} = false AND (:#{#filter.includeArchived} = true OR t.isArchived = false))) " +
           "AND (:#{#filter.search} IS NULL OR (" +
           "  LOWER(t.title) LIKE LOWER(CONCAT('%', :#{#filter.search}, '%')) OR " +
           "  (t.publicId IS NOT NULL AND LOWER(t.publicId) LIKE LOWER(CONCAT('%', :#{#filter.search}, '%'))) OR " +
           "  (t.description IS NOT NULL AND LOWER(t.description) LIKE LOWER(CONCAT('%', :#{#filter.search}, '%')))" +
           "))")
    Page<String> findIdsByWorkspaceIdFiltered(@Param("workspaceId") String workspaceId, @Param("filter") TaskFilterRequest filter, Pageable pageable);

    @Query("SELECT t.id FROM Task t JOIN t.assignees a WHERE a.id = :userId " +
           "AND t.deletedAt IS NULL AND a.blocked = false AND a.deletedAt IS NULL " +
           "AND EXISTS (SELECT 1 FROM Workspace w WHERE w.id = t.workspaceId AND " +
           "(w.ownerId = :userId OR EXISTS (SELECT 1 FROM WorkspaceMember wm WHERE wm.workspaceId = w.id AND wm.userId = :userId))) " +
           "AND (:#{#filter.workspaceId} IS NULL OR t.workspaceId = :#{#filter.workspaceId}) " +
           "AND (:#{#filter.columnId} IS NULL OR t.columnId = :#{#filter.columnId}) " +
           "AND (:#{#filter.priority} IS NULL OR t.priority = :#{#filter.priority}) " +
           "AND (:#{#filter.sprintId} IS NULL OR t.sprintId = :#{#filter.sprintId}) " +
           "AND (:#{#filter.status} IS NULL OR t.columnId = :#{#filter.status}) " +
           "AND (:#{#filter.isOverdue} IS NULL OR (:#{#filter.isOverdue} = true AND t.dueDate < :#{#filter.today})) " +
           "AND (:#{#filter.dueToday} IS NULL OR (:#{#filter.dueToday} = true AND t.dueDate = :#{#filter.today})) " +
           "AND (:#{#filter.dueThisWeek} IS NULL OR (:#{#filter.dueThisWeek} = true AND t.dueDate >= :#{#filter.today} AND t.dueDate <= :#{#filter.endOfWeek})) " +
           "AND ((:#{#filter.archivedOnly} = true AND t.isArchived = true) OR " +
           "(:#{#filter.archivedOnly} = false AND (:#{#filter.includeArchived} = true OR t.isArchived = false))) " +
           "AND (:#{#filter.search} IS NULL OR (" +
           "  LOWER(t.title) LIKE LOWER(CONCAT('%', :#{#filter.search}, '%')) OR " +
           "  (t.publicId IS NOT NULL AND LOWER(t.publicId) LIKE LOWER(CONCAT('%', :#{#filter.search}, '%'))) OR " +
           "  (t.description IS NOT NULL AND LOWER(t.description) LIKE LOWER(CONCAT('%', :#{#filter.search}, '%')))" +
           "))")
    Page<String> findAssignedTaskIdsByUserIdFiltered(@Param("userId") String userId, @Param("filter") TaskFilterRequest filter, Pageable pageable);

    @Query("SELECT t FROM Task t WHERE t.workspaceId = :workspaceId " +
           "AND (:#{#filter.columnId} IS NULL OR t.columnId = :#{#filter.columnId}) " +
           "AND (:#{#filter.priority} IS NULL OR t.priority = :#{#filter.priority}) " +
           "AND (:#{#filter.sprintId} IS NULL OR t.sprintId = :#{#filter.sprintId}) " +
           "AND (:#{#filter.status} IS NULL OR t.columnId = :#{#filter.status}) " +
           "AND (:#{#filter.assigneeId} IS NULL OR EXISTS (SELECT 1 FROM t.assignees a WHERE a.id = :#{#filter.assigneeId})) " +
           "AND (:#{#filter.assignedToMe} IS NULL OR (:#{#filter.assignedToMe} = true AND EXISTS (SELECT 1 FROM t.assignees a2 WHERE a2.id = :#{#filter.currentUserId}))) " +
           "AND (:#{#filter.isOverdue} IS NULL OR (:#{#filter.isOverdue} = true AND t.dueDate < :#{#filter.today})) " +
           "AND (:#{#filter.dueToday} IS NULL OR (:#{#filter.dueToday} = true AND t.dueDate = :#{#filter.today})) " +
           "AND (:#{#filter.dueThisWeek} IS NULL OR (:#{#filter.dueThisWeek} = true AND t.dueDate >= :#{#filter.today} AND t.dueDate <= :#{#filter.endOfWeek})) " +
           "AND ((:#{#filter.archivedOnly} = true AND t.isArchived = true) OR " +
           "(:#{#filter.archivedOnly} = false AND (:#{#filter.includeArchived} = true OR t.isArchived = false))) " +
           "AND (:#{#filter.search} IS NULL OR (" +
           "  LOWER(t.title) LIKE LOWER(CONCAT('%', :#{#filter.search}, '%')) OR " +
           "  (t.publicId IS NOT NULL AND LOWER(t.publicId) LIKE LOWER(CONCAT('%', :#{#filter.search}, '%'))) OR " +
           "  (t.description IS NOT NULL AND LOWER(t.description) LIKE LOWER(CONCAT('%', :#{#filter.search}, '%')))" +
           "))")
    Page<Task> findByWorkspaceIdFiltered(@Param("workspaceId") String workspaceId, @Param("filter") TaskFilterRequest filter, Pageable pageable);

    @Query("SELECT MAX(t.lexoRank) FROM Task t WHERE t.columnId = :columnId")
    String findMaxLexoRankByColumnId(@Param("columnId") String columnId);

    @EntityGraph(attributePaths = "assignees")
    List<Task> findBySprintIdOrderByLexoRankAsc(String sprintId);

    @EntityGraph(attributePaths = "assignees")
    List<Task> findBySprintId(String sprintId);

    @Query("SELECT t.id FROM Task t WHERE t.workspaceId = :workspaceId AND t.sprintId IS NULL AND t.isArchived = false ORDER BY t.lexoRank ASC, t.id ASC")
    Page<String> findBacklogTaskIds(@Param("workspaceId") String workspaceId, Pageable pageable);

    @Query("SELECT t FROM Task t WHERE t.workspaceId = :workspaceId AND t.sprintId IS NULL AND t.isArchived = false ORDER BY t.lexoRank ASC, t.id ASC")
    Page<Task> findBacklogTasks(@Param("workspaceId") String workspaceId, Pageable pageable);

    @EntityGraph(attributePaths = "assignees")
    List<Task> findByIdIn(List<String> ids);

    long countBySprintId(String sprintId);

    @Query("SELECT COUNT(t) FROM Task t JOIN t.assignees a WHERE a.id = :userId " +
           "AND a.blocked = false AND a.deletedAt IS NULL AND (t.isArchived = false OR t.isArchived IS NULL) " +
           "AND EXISTS (SELECT 1 FROM Workspace w WHERE w.id = t.workspaceId AND " +
           "(w.ownerId = :userId OR EXISTS (SELECT 1 FROM WorkspaceMember wm WHERE wm.workspaceId = w.id AND wm.userId = :userId)))")
    long countAssignedTasksByUserId(@Param("userId") String userId);

    @Query("SELECT COALESCE(SUM(t.storyPoints), 0) FROM Task t WHERE t.sprintId = :sprintId")
    Integer sumStoryPointsBySprintId(@Param("sprintId") String sprintId);

    @Query("SELECT COALESCE(SUM(t.storyPoints), 0) FROM Task t WHERE t.workspaceId = :workspaceId AND t.sprintId IS NULL")
    Integer sumStoryPointsInBacklog(@Param("workspaceId") String workspaceId);

    @Query("SELECT t.sprintId as sprintId, COUNT(t) as taskCount, COALESCE(SUM(t.storyPoints), 0) as totalStoryPoints " +
           "FROM Task t WHERE t.workspaceId = :workspaceId AND t.sprintId IS NOT NULL GROUP BY t.sprintId")
    List<SprintStatsProjection> findSprintStatsByWorkspaceId(@Param("workspaceId") String workspaceId);

    @Query("SELECT t.columnId AS columnId, COUNT(t.id) AS taskCount " +
           "FROM Task t WHERE t.workspaceId = :workspaceId AND (t.isArchived=false OR t.isArchived IS NULL) " +
           "GROUP BY t.columnId")
    List<ColumnTaskCountProjection> getWorkspaceTaskCountsByColumn(@Param("workspaceId") String workspaceId);

    @Query("SELECT u.id AS userId, u.name AS userName, u.fullName AS userFullName, " +
           "COUNT(t.id) AS totalTasks, " +
           "SUM(CASE WHEN c.isDone = true THEN 1 ELSE 0 END) AS completedTasks, " +
           "SUM(CASE WHEN c.isDone = true THEN 0 ELSE 1 END) AS activeTasks " +
           "FROM Task t JOIN t.assignees u " +
           "LEFT JOIN BoardColumn c ON c.id = t.columnId AND c.workspaceId = t.workspaceId " +
           "WHERE t.workspaceId = :workspaceId AND (t.isArchived=false OR t.isArchived IS NULL) " +
           "GROUP BY u.id, u.name, u.fullName")
    List<UserWorkloadProjection> getWorkspaceWorkloadStats(@Param("workspaceId") String workspaceId);

    // Includes archived tasks; @Where excludes only soft-deleted rows.
    boolean existsByWorkspaceIdAndColumnId(String workspaceId, String columnId);

    @Transactional
    void deleteByColumnId(String columnId);

    @Transactional
    void deleteByWorkspaceId(String workspaceId);

    @Query("SELECT t FROM Task t JOIN t.assignees a WHERE a.id = :userId AND t.isArchived = false " +
           "AND a.blocked = false AND a.deletedAt IS NULL " +
           "AND exists (SELECT 1 FROM Workspace w WHERE w.id = t.workspaceId AND (w.ownerId = a.id OR exists (SELECT 1 FROM WorkspaceMember wm WHERE wm.workspaceId = t.workspaceId AND wm.userId = a.id)))")
    List<Task> findActiveTasksByUserId(@Param("userId") String userId);

    interface CalendarEventRow {
        String getId();
        String getPublicId();
        String getTitle();
        String getDescription();
        LocalDate getDueDate();
        LocalDate getNextOccurrenceDate();
    }

    // Keep the same active assignment and workspace access predicate as findActiveTasksByUserId.
    @Query("SELECT t.id AS id, t.publicId AS publicId, t.title AS title, " +
           "t.description AS description, t.dueDate AS dueDate, t.nextOccurrenceDate AS nextOccurrenceDate " +
           "FROM Task t JOIN t.assignees a WHERE a.id = :userId AND t.isArchived = false " +
           "AND (t.dueDate IS NOT NULL OR t.nextOccurrenceDate IS NOT NULL) " +
           "AND a.blocked = false AND a.deletedAt IS NULL " +
           "AND exists (SELECT 1 FROM Workspace w WHERE w.id = t.workspaceId AND (w.ownerId = a.id OR exists (SELECT 1 FROM WorkspaceMember wm WHERE wm.workspaceId = t.workspaceId AND wm.userId = a.id)))")
    List<CalendarEventRow> findCalendarEventsByUserId(@Param("userId") String userId);

    interface PdfTaskCounts {
        long getTotal();
        long getCompleted();
    }

    // The legacy PDF includes archived tasks, but excludes soft-deleted tasks and columns.
    @Query("SELECT COUNT(t.id) AS total, COALESCE(SUM(CASE WHEN c.isDone = true THEN 1 ELSE 0 END), 0) AS completed " +
           "FROM Task t LEFT JOIN BoardColumn c ON c.id = t.columnId AND c.workspaceId = t.workspaceId " +
           "WHERE t.workspaceId = :workspaceId")
    PdfTaskCounts findPdfTaskCounts(@Param("workspaceId") String workspaceId);

    interface PdfTaskRow {
        String getPublicId();
        String getTitle();
        LocalDate getDueDate();
    }

    // The original PDF had no task ordering contract; bound the same selection at the database.
    @Query("SELECT t.publicId AS publicId, t.title AS title, t.dueDate AS dueDate " +
           "FROM Task t WHERE t.workspaceId = :workspaceId")
    List<PdfTaskRow> findPdfTaskRows(@Param("workspaceId") String workspaceId, Pageable page);


    @Query("SELECT new com.taskcenter.dto.TelegramReminderTaskDto(" +
           "t.id, t.title, t.workspaceId, t.dueDate, u.id, u.telegramChatId) " +
           "FROM Task t " +
           "JOIN t.assignees u " +
           "JOIN BoardColumn bc ON bc.id = t.columnId " +
           "WHERE t.deletedAt IS NULL " +
           "AND (t.isArchived = false OR t.isArchived IS NULL) " +
           "AND t.dueDate >= :startDate AND t.dueDate <= :endDate " +
           "AND bc.isDone = false " +
           "AND u.deletedAt IS NULL AND u.blocked = false " +
           "AND exists (SELECT 1 FROM Workspace w WHERE w.id = t.workspaceId AND (w.ownerId = u.id OR exists (SELECT 1 FROM WorkspaceMember wm WHERE wm.workspaceId = t.workspaceId AND wm.userId = u.id))) " +
           "AND u.telegramChatId IS NOT NULL " +
           "AND u.telegramNotifyDeadlines = true")
    List<TelegramReminderTaskDto> findTasksWithAssigneesForTelegramReminder(
            @Param("startDate") LocalDate startDate,
            @Param("endDate") LocalDate endDate);

    @Query("SELECT new com.taskcenter.dto.TelegramReminderTaskDto(" +
           "t.id, t.title, t.workspaceId, t.dueDate, u.id, u.telegramChatId) " +
           "FROM Task t " +
           "JOIN t.assignees u " +
           "JOIN BoardColumn bc ON bc.id = t.columnId " +
           "WHERE t.deletedAt IS NULL " +
           "AND (t.isArchived = false OR t.isArchived IS NULL) " +
           "AND t.dueDate <= :today " +
           "AND bc.isDone = false " +
           "AND u.deletedAt IS NULL AND u.blocked = false " +
           "AND exists (SELECT 1 FROM Workspace w WHERE w.id = t.workspaceId AND (w.ownerId = u.id OR exists (SELECT 1 FROM WorkspaceMember wm WHERE wm.workspaceId = t.workspaceId AND wm.userId = u.id))) " +
           "AND u.telegramChatId IS NOT NULL " +
           "AND u.telegramDailyDigest = true")
    List<TelegramReminderTaskDto> findTasksForTelegramDigest(
            @Param("today") LocalDate today);

    @Query("SELECT " +
           "COUNT(t.id) AS totalAssigned, " +
           "COALESCE(SUM(CASE WHEN bc.isDone = true THEN 1L ELSE 0L END), 0L) AS completedCount, " +
           "COALESCE(SUM(CASE WHEN bc.isDone = false THEN 1L ELSE 0L END), 0L) AS activeCount, " +
           "COALESCE(SUM(CASE WHEN bc.isDone = false AND t.dueDate IS NOT NULL AND t.dueDate < :today THEN 1L ELSE 0L END), 0L) AS overdueCount, " +
           "COALESCE(SUM(CASE WHEN bc.isDone = false AND t.dueDate IS NOT NULL AND t.dueDate = :today THEN 1L ELSE 0L END), 0L) AS dueTodayCount " +
           "FROM Task t " +
           "JOIN t.assignees a " +
           "JOIN BoardColumn bc ON bc.id = t.columnId " +
           "WHERE a.id = :userId AND t.deletedAt IS NULL AND (t.isArchived = false OR t.isArchived IS NULL) " +
           "AND a.blocked = false AND a.deletedAt IS NULL " +
           "AND exists (SELECT 1 FROM Workspace w WHERE w.id = t.workspaceId AND (w.ownerId = a.id OR exists (SELECT 1 FROM WorkspaceMember wm WHERE wm.workspaceId = t.workspaceId AND wm.userId = a.id)))")
    UserTaskStatsProjection getUserTaskStats(@Param("userId") String userId, @Param("today") LocalDate today);

    @Query("SELECT t FROM Task t " +
           "JOIN t.assignees a " +
           "JOIN BoardColumn bc ON bc.id = t.columnId " +
           "WHERE a.id = :userId AND t.deletedAt IS NULL AND (t.isArchived = false OR t.isArchived IS NULL) " +
           "AND a.blocked = false AND a.deletedAt IS NULL " +
           "AND exists (SELECT 1 FROM Workspace w WHERE w.id = t.workspaceId AND (w.ownerId = a.id OR exists (SELECT 1 FROM WorkspaceMember wm WHERE wm.workspaceId = t.workspaceId AND wm.userId = a.id))) " +
           "AND bc.isDone = false AND t.dueDate IS NOT NULL AND t.dueDate < :today ORDER BY t.dueDate ASC")
    List<Task> findOverdueTasksByUserId(@Param("userId") String userId, @Param("today") LocalDate today);

    @Query("SELECT t FROM Task t " +
           "JOIN t.assignees a " +
           "JOIN BoardColumn bc ON bc.id = t.columnId " +
           "WHERE a.id = :userId AND t.deletedAt IS NULL AND (t.isArchived = false OR t.isArchived IS NULL) " +
           "AND a.blocked = false AND a.deletedAt IS NULL " +
           "AND exists (SELECT 1 FROM Workspace w WHERE w.id = t.workspaceId AND (w.ownerId = a.id OR exists (SELECT 1 FROM WorkspaceMember wm WHERE wm.workspaceId = t.workspaceId AND wm.userId = a.id))) " +
           "AND bc.isDone = false AND t.dueDate IS NOT NULL AND t.dueDate = :today ORDER BY t.priority DESC")
    List<Task> findDueTodayTasksByUserId(@Param("userId") String userId, @Param("today") LocalDate today);

    @Query("SELECT DISTINCT t FROM Task t LEFT JOIN FETCH t.assignees LEFT JOIN FETCH t.labels LEFT JOIN FETCH t.directions " +
           "WHERE t.deletedAt IS NULL AND (t.isArchived = false OR t.isArchived IS NULL) " +
           "AND t.recurrenceRule IS NOT NULL AND t.recurrenceRule <> com.taskcenter.model.RecurrenceRule.NONE " +
           "AND t.nextOccurrenceDate IS NOT NULL AND t.nextOccurrenceDate <= :today")
    List<Task> findDueRecurringTasks(@Param("today") LocalDate today);
}
