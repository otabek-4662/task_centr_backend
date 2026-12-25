package com.taskcenter.repository;

import com.taskcenter.model.ChatGroup;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.domain.*;
import org.springframework.data.repository.query.Param;
import jakarta.persistence.LockModeType;
import java.util.Optional;

public interface ChatGroupRepository extends JpaRepository<ChatGroup,String> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select g from ChatGroup g where g.id=:id")
    Optional<ChatGroup> lock(@Param("id") String id);
    @Query("select g from ChatGroup g where g.publicGroup=true and lower(g.title) like lower(concat('%',:query,'%')) order by g.createdAt desc,g.id")
    Page<ChatGroup> discover(@Param("query") String query, Pageable page);
    @Query("select g from ChatGroup g where exists (select 1 from ChatGroupMember m where m.groupId=g.id and m.userId=:userId and m.state='INVITED') order by g.createdAt desc,g.id")
    Page<ChatGroup> invitations(@Param("userId") String userId, Pageable page);
    @Query("select g from ChatGroup g where exists (select 1 from ChatGroupMember m where m.groupId=g.id and m.userId=:userId and m.state='ACTIVE') order by g.createdAt desc,g.id")
    Page<ChatGroup> mine(@Param("userId") String userId, Pageable page);
}
