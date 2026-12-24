package com.taskcenter.repository;

import com.taskcenter.model.BoardColumn;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;
import java.util.List;

public interface ColumnRepository extends JpaRepository<BoardColumn, String> {
    List<BoardColumn> findByWorkspaceIdOrderByOrderAsc(String workspaceId);

    @Query("select c from BoardColumn c where c.workspaceId in :ids and c.isDone = true order by c.workspaceId, c.order, c.id")
    List<BoardColumn> findDoneColumnsByWorkspaceIds(@Param("ids") java.util.Collection<String> ids);

    java.util.Optional<BoardColumn> findByIdAndWorkspaceId(String id, String workspaceId);

    @Query("SELECT COALESCE(MAX(c.order), 0) FROM BoardColumn c WHERE c.workspaceId = :workspaceId")
    Integer findMaxOrderByWorkspaceId(@Param("workspaceId") String workspaceId);

    @Transactional
    void deleteByWorkspaceId(String workspaceId);
}
