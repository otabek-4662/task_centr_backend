package com.taskcenter.repository;
import com.taskcenter.model.*;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.domain.*;
import org.springframework.data.repository.query.Param;
import java.time.LocalDateTime;
import java.util.Optional;
import jakarta.persistence.LockModeType;

public interface ChatRoomStateRepository extends JpaRepository<ChatRoomState,String> {
    Optional<ChatRoomState> findByUserIdAndKindAndScopeKey(String userId,ChatMessageType kind,String scopeKey);
    @Modifying
    @Query(value="insert into chat_room_states(id,user_id,kind,scope_key,pinned,archived,notification_mode) values(:id,:actor,:kind,:scope,false,false,:mode) on conflict do nothing",nativeQuery=true)
    int ensure(@Param("id") String id,@Param("actor") String actor,@Param("kind") String kind,@Param("scope") String scope,@Param("mode") String mode);
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from ChatRoomState s where s.userId=:actor and s.kind=:kind and s.scopeKey=:scope")
    Optional<ChatRoomState> lock(@Param("actor") String actor,@Param("kind") ChatMessageType kind,@Param("scope") String scope);

    @Query("""
        select s.userId from ChatRoomState s where s.kind=:kind and s.scopeKey=:scope and s.userId<>:sender
        and (s.lastReadAt>:time or (s.lastReadAt=:time and s.lastReadId>=:messageId))
        and exists (select 1 from User u where u.id=s.userId and u.blocked=false)
        and ((s.kind='GROUP' and exists (select 1 from ChatGroupMember gm,ChatGroup g
            where gm.groupId=g.id and g.id=s.scopeKey and gm.userId=s.userId and gm.state='ACTIVE'
            and (gm.role='OWNER' or g.fullHistory=true or gm.joinedAt<=:time)))
          or (s.kind='WORKSPACE' and exists (select 1 from Workspace w where w.id=s.scopeKey
             and (w.ownerId=s.userId or exists (select 1 from WorkspaceMember wm where wm.workspaceId=w.id and wm.userId=s.userId)))))
        order by s.userId
        """)
    Page<String> readerIds(@Param("kind") ChatMessageType kind,@Param("scope") String scope,@Param("sender") String sender,
                          @Param("time") LocalDateTime time,@Param("messageId") String messageId,Pageable page);
}
