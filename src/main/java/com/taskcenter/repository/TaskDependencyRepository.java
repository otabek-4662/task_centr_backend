package com.taskcenter.repository;

import com.taskcenter.model.TaskDependency;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface TaskDependencyRepository extends JpaRepository<TaskDependency, String> {
    List<TaskDependency> findByTaskId(String taskId);
    List<TaskDependency> findByDependsOnTaskId(String dependsOnTaskId);
    Optional<TaskDependency> findByTaskIdAndDependsOnTaskId(String taskId, String dependsOnTaskId);
    void deleteByTaskIdAndDependsOnTaskId(String taskId, String dependsOnTaskId);

    @org.springframework.data.jpa.repository.Query(value = """
            WITH RECURSIVE path(id) AS (
                SELECT depends_on_task_id FROM task_dependencies WHERE task_id = :startId
                UNION
                SELECT d.depends_on_task_id FROM task_dependencies d JOIN path p ON d.task_id = p.id
            )
            SELECT EXISTS (SELECT 1 FROM path WHERE id = :targetId)
            """, nativeQuery = true)
    boolean reaches(@org.springframework.data.repository.query.Param("startId") String startId,
                    @org.springframework.data.repository.query.Param("targetId") String targetId);
}
