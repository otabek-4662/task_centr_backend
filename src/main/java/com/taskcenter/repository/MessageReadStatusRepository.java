package com.taskcenter.repository;

import com.taskcenter.model.MessageReadStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;

@Repository
public interface MessageReadStatusRepository extends JpaRepository<MessageReadStatus, String> {

    boolean existsByMessageIdAndUserId(String messageId, String userId);

    long countByMessageId(String messageId);

    @Query("SELECT rs.messageId, COUNT(rs) FROM MessageReadStatus rs WHERE rs.messageId IN :messageIds GROUP BY rs.messageId")
    List<Object[]> countByMessageIds(@Param("messageIds") Collection<String> messageIds);

    // Atomic idempotent receipt. The SQL also rechecks current visibility in
    // case the message was deleted after the service read.
    @Modifying
    @Query(value = "INSERT INTO message_read_status (id, message_id, user_id, read_at) " +
           "SELECT :id, m.id, :userId, CURRENT_TIMESTAMP FROM chat_messages m " +
           "WHERE m.id = :messageId AND m.deleted_at IS NULL AND m.sender_id <> :userId " +
           "AND (m.type = 'PUBLIC' OR (m.type = 'DIRECT' AND m.recipient_id = :userId)) " +
           "ON CONFLICT DO NOTHING", nativeQuery = true)
    int insertIfAbsent(@Param("id") String id, @Param("messageId") String messageId,
                       @Param("userId") String userId);

    // Belgilangan foydalanuvchining barcha DM xabarlarini o'qilgan deb belgilash
    @Modifying
    @Query(value = "INSERT INTO message_read_status (id, message_id, user_id, read_at) " +
           "SELECT gen_random_uuid(), m.id, :userId, CURRENT_TIMESTAMP " +
           "FROM chat_messages m " +
           "WHERE m.type = 'DIRECT' AND m.sender_id = :senderId AND m.recipient_id = :userId " +
           "AND m.deleted_at IS NULL " +
           "AND m.id NOT IN (SELECT rs.message_id FROM message_read_status rs WHERE rs.user_id = :userId) " +
           "ON CONFLICT DO NOTHING",
           nativeQuery = true)
    int markAllAsRead(@Param("userId") String userId, @Param("senderId") String senderId);
    @Modifying
    @Query(value="""
        INSERT INTO message_read_status(id,message_id,user_id,read_at)
        SELECT gen_random_uuid(),m.id,:actor,CURRENT_TIMESTAMP FROM chat_messages m
        WHERE m.type='DIRECT' AND m.sender_id=:peer AND m.recipient_id=:actor AND m.deleted_at IS NULL
        AND (m.created_at<:time OR (m.created_at=:time AND m.id<=:messageId))
        AND NOT EXISTS(SELECT 1 FROM chat_hidden_messages h WHERE h.message_id=m.id AND h.user_id=:actor)
        ON CONFLICT DO NOTHING
        """,nativeQuery=true)
    int markDirectThrough(@Param("actor") String actor,@Param("peer") String peer,@Param("time") java.time.LocalDateTime time,@Param("messageId") String messageId);
}
