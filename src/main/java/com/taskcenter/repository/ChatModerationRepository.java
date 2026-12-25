package com.taskcenter.repository;
import com.taskcenter.model.*;
import java.time.LocalDateTime;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.repository.JpaRepository;
public interface ChatModerationRepository extends JpaRepository<ChatModerationEntry,String> {
    Page<ChatModerationEntry> findByKindAndScopeKeyAndCreatedAtGreaterThanEqualAndTargetAtGreaterThanEqual(ChatMessageType kind,String scopeKey,LocalDateTime createdAt,LocalDateTime targetAt,Pageable p);
    Page<ChatModerationEntry> findByKind(ChatMessageType kind,Pageable p);
}
