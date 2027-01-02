package com.taskcenter.repository;

import com.taskcenter.model.TaskChecklistItem;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface TaskChecklistItemRepository extends JpaRepository<TaskChecklistItem, String> {
    interface Progress {
        String getTaskId();
        long getTotal();
        long getCompleted();
    }

    @Query("""
            select c.taskId as taskId, count(c) as total,
                   sum(case when c.isCompleted = true then 1L else 0L end) as completed
            from TaskChecklistItem c where c.taskId in :taskIds
            group by c.taskId
            """)
    List<Progress> countProgress(@Param("taskIds") List<String> taskIds);

    List<TaskChecklistItem> findByTaskIdOrderByOrderIndexAsc(String taskId);

    boolean existsByTaskIdAndIsCompletedFalse(String taskId);

    @Query("SELECT COALESCE(MAX(c.orderIndex), 0) FROM TaskChecklistItem c WHERE c.taskId = :taskId")
    Integer findMaxOrderIndexByTaskId(@Param("taskId") String taskId);
}
