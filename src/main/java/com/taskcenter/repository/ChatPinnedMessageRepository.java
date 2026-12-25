package com.taskcenter.repository;
import com.taskcenter.model.*;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import jakarta.persistence.LockModeType;
import java.util.Optional;
public interface ChatPinnedMessageRepository extends JpaRepository<ChatPinnedMessage,String> {
    Optional<ChatPinnedMessage> findByKindAndScopeKey(ChatMessageType kind,String scopeKey);
    @Modifying
    @Query(value="insert into chat_pinned_messages(id,kind,scope_key,message_id,pinned_by) values(:id,:kind,:key,:msg,:actor) on conflict do nothing",nativeQuery=true)
    int ensure(@Param("id") String id,@Param("kind") String kind,@Param("key") String key,@Param("msg") String msg,@Param("actor") String actor);
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from ChatPinnedMessage p where p.kind=:kind and p.scopeKey=:key")
    Optional<ChatPinnedMessage> lock(@Param("kind") ChatMessageType kind,@Param("key") String key);
    @Modifying
    @Query("delete from ChatPinnedMessage p where p.kind=:kind and p.scopeKey=:key")
    void clear(@Param("kind") ChatMessageType kind,@Param("key") String key);
}
