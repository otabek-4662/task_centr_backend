package com.taskcenter.repository;

import com.taskcenter.model.WorkspaceMember;
import com.taskcenter.model.WorkspaceMemberId;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;
import java.util.List;
import java.util.Optional;

public interface WorkspaceMemberRepository extends JpaRepository<WorkspaceMember, WorkspaceMemberId> {
    interface RosterEntry {
        String getId();
        String getName();
        String getFullName();
        String getEmail();
        String getRole();
    }

    // Owners need not have a membership row. Exclude it when present so OWNER wins.
    @Query(value = """
            SELECT u.id, u.name, coalesce(u.full_name, u.name) AS "fullName", u.email, roster.role
            FROM (
                SELECT user_id, role FROM workspace_members
                WHERE workspace_id = :workspaceId AND user_id <> :ownerId
                UNION ALL
                SELECT CAST(:ownerId AS varchar), 'OWNER'
            ) roster
            JOIN users u ON u.id = roster.user_id AND u.deleted_at IS NULL
            """, nativeQuery = true)
    List<RosterEntry> findRoster(@Param("workspaceId") String workspaceId, @Param("ownerId") String ownerId);

    List<WorkspaceMember> findByWorkspaceId(String workspaceId);
    List<WorkspaceMember> findByWorkspaceIdAndUserIdIn(String workspaceId, java.util.Collection<String> userIds);
    List<WorkspaceMember> findByUserId(String userId);
    boolean existsByWorkspaceIdAndUserId(String workspaceId, String userId);
    Optional<WorkspaceMember> findByWorkspaceIdAndUserId(String workspaceId, String userId);
    int countByWorkspaceId(String workspaceId);
    int countByUserId(String userId);

    @Query("select m.userId, count(m) from WorkspaceMember m where m.userId in :ids group by m.userId")
    List<Object[]> countGroupedByUserIds(@Param("ids") java.util.Collection<String> ids);

    @Query("select m.workspaceId, count(m) from WorkspaceMember m where m.workspaceId in :ids group by m.workspaceId")
    List<Object[]> countGroupedByWorkspaceIds(@Param("ids") java.util.Collection<String> ids);

    @Transactional
    void deleteByWorkspaceId(String workspaceId);
    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @Query("select m from WorkspaceMember m where m.workspaceId=:workspaceId and m.userId=:userId")
    Optional<WorkspaceMember> lockForChat(@Param("workspaceId") String workspaceId,@Param("userId") String userId);
}
