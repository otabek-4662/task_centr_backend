package com.taskcenter.repository;
import com.taskcenter.model.*;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import org.springframework.data.domain.*;
import java.time.LocalDateTime;
import java.util.Optional;
import jakarta.persistence.LockModeType;
public interface ChatReportRepository extends JpaRepository<ChatReport,String> {
    @Modifying
    @Query(value="insert into chat_reports(id,kind,scope_key,message_id,reporter_id,author_id,evidence,reason,message_created_at,created_at,status) values(:id,:kind,:scope,:message,:reporter,:author,:evidence,:reason,:messageTime,:now,'OPEN') on conflict do nothing",nativeQuery=true)
    int report(@Param("id") String id,@Param("kind") String kind,@Param("scope") String scope,@Param("message") String message,
        @Param("reporter") String reporter,@Param("author") String author,@Param("evidence") String evidence,@Param("reason") String reason,
        @Param("messageTime") LocalDateTime messageTime,@Param("now") LocalDateTime now);
    @Query("select r from ChatReport r where r.kind=:kind and r.scopeKey=:scope and r.messageCreatedAt>=:since order by r.createdAt desc,r.id")
    Page<ChatReport> scoped(@Param("kind") ChatMessageType kind,@Param("scope") String scope,@Param("since") LocalDateTime since,Pageable page);
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from ChatReport r where r.id=:id")
    Optional<ChatReport> lock(@Param("id") String id);
}
