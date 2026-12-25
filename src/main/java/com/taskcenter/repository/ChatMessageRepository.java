package com.taskcenter.repository;

import com.taskcenter.model.ChatMessage;
import com.taskcenter.model.ChatMessageType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface ChatMessageRepository extends JpaRepository<ChatMessage, String> {

    @EntityGraph(attributePaths = {"sender", "replyTo"})
    @Query("select m from ChatMessage m where m.type = :type order by m.createdAt desc, m.id desc")
    Page<ChatMessage> findByTypeOrderByCreatedAtDesc(@Param("type") ChatMessageType type, Pageable pageable);

    @EntityGraph(attributePaths = {"sender", "recipient", "replyTo"})
    @Query("SELECT m FROM ChatMessage m WHERE m.type = :type AND " +
           "((m.senderId = :user1 AND m.recipientId = :user2) OR (m.senderId = :user2 AND m.recipientId = :user1)) " +
           "AND NOT EXISTS (SELECT 1 FROM ChatHiddenMessage h WHERE h.messageId=m.id AND h.userId=:user1) " +
           "ORDER BY m.createdAt DESC, m.id DESC")
    Page<ChatMessage> findDirectMessages(
            @Param("user1") String user1,
            @Param("user2") String user2,
            @Param("type") ChatMessageType type,
            Pageable pageable
    );

    @EntityGraph(attributePaths = {"sender", "recipient", "replyTo", "attachments", "reactions"})
    Optional<ChatMessage> findWithDetailsById(String id);

    @EntityGraph(attributePaths = {"sender", "replyTo"})
    @Query("SELECT m FROM ChatMessage m WHERE m.type = :type AND " +
           "LOWER(m.content) LIKE LOWER(CONCAT('%', :query, '%')) " +
           "ORDER BY m.createdAt DESC, m.id DESC")
    Page<ChatMessage> searchPublicMessages(
            @Param("query") String query,
            @Param("type") ChatMessageType type,
            Pageable pageable
    );

    @EntityGraph(attributePaths = {"sender", "recipient", "replyTo"})
    @Query("SELECT m FROM ChatMessage m WHERE m.type = :type AND " +
           "((m.senderId = :user1 AND m.recipientId = :user2) OR (m.senderId = :user2 AND m.recipientId = :user1)) " +
           "AND NOT EXISTS (SELECT 1 FROM ChatHiddenMessage h WHERE h.messageId=m.id AND h.userId=:user1) " +
           "AND LOWER(m.content) LIKE LOWER(CONCAT('%', :query, '%')) " +
           "ORDER BY m.createdAt DESC, m.id DESC")
    Page<ChatMessage> searchDirectMessages(
            @Param("user1") String user1,
            @Param("user2") String user2,
            @Param("query") String query,
            @Param("type") ChatMessageType type,
            Pageable pageable
    );

    @EntityGraph(attributePaths = {"sender", "recipient", "replyTo"})
    @Query("SELECT m FROM ChatMessage m WHERE " +
           "(m.type = 'PUBLIC' OR (m.type = 'DIRECT' AND (m.senderId = :userId OR m.recipientId = :userId))) " +
           "AND NOT EXISTS (SELECT 1 FROM ChatHiddenMessage h WHERE h.messageId=m.id AND h.userId=:userId) " +
           "AND LOWER(m.content) LIKE LOWER(CONCAT('%', :query, '%')) " +
           "ORDER BY m.createdAt DESC, m.id DESC")
    Page<ChatMessage> searchAllMessages(
            @Param("userId") String userId,
            @Param("query") String query,
            Pageable pageable
    );

    // Page-like two-step fetch: first select only the latest message per partner, then
    // load those messages with to-one relations. Never materialize the whole DM history.
    @Query(value = "SELECT latest.id FROM (" +
           "  SELECT DISTINCT ON (LEAST(m.sender_id, m.recipient_id), GREATEST(m.sender_id, m.recipient_id)) m.id, m.created_at " +
           "  FROM chat_messages m " +
           "  WHERE m.type = 'DIRECT' AND m.deleted_at IS NULL " +
           "    AND (m.sender_id = :userId OR m.recipient_id = :userId) " +
           "    AND NOT EXISTS (SELECT 1 FROM chat_hidden_messages h WHERE h.message_id=m.id AND h.user_id=:userId) " +
           "  ORDER BY LEAST(m.sender_id, m.recipient_id), GREATEST(m.sender_id, m.recipient_id), m.created_at DESC, m.id DESC" +
           ") latest ORDER BY latest.created_at DESC, latest.id DESC",
           nativeQuery = true)
    List<String> findLatestDirectMessageIdsPerConversation(@Param("userId") String userId);

    @EntityGraph(attributePaths = {"sender", "recipient", "replyTo"})
    @Query("SELECT m FROM ChatMessage m WHERE m.id IN :ids AND m.type = 'DIRECT' " +
           "AND (m.senderId = :userId OR m.recipientId = :userId) AND NOT EXISTS (SELECT 1 FROM ChatHiddenMessage h WHERE h.messageId=m.id AND h.userId=:userId)")
    List<ChatMessage> findConversationMessagesByIds(@Param("userId") String userId,
                                                      @Param("ids") List<String> ids);

    // Two explicit collection fetches warm the managed page without a
    // reactions x attachments Cartesian product or per-message selects.
    @Query("select distinct m from ChatMessage m left join fetch m.attachments where m.id in :ids")
    List<ChatMessage> fetchAttachmentsForMessages(@Param("ids") List<String> ids);

    @Query("select distinct m from ChatMessage m left join fetch m.reactions where m.id in :ids")
    List<ChatMessage> fetchReactionsForMessages(@Param("ids") List<String> ids);

    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @Query("select m from ChatMessage m where m.id = :id")
    Optional<ChatMessage> lockForReaction(@Param("id") String id);

    // DM da o'qilmagan xabarlarni hisoblash
    @Query("SELECT COUNT(m) FROM ChatMessage m WHERE m.type = 'DIRECT' " +
           "AND m.recipientId = :userId AND m.senderId = :otherUserId " +
           "AND NOT EXISTS (SELECT 1 FROM ChatHiddenMessage h WHERE h.messageId=m.id AND h.userId=:userId) " +
           "AND m.id NOT IN (SELECT rs.messageId FROM MessageReadStatus rs WHERE rs.userId = :userId)")
    long countUnreadDirectMessages(
            @Param("userId") String userId,
            @Param("otherUserId") String otherUserId
    );

    // Barcha suhbatdoshlar bo'yicha o'qilmagan DM xabarlarni bitta GROUP BY so'rovda hisoblash
    @Query("SELECT m.senderId, COUNT(m) FROM ChatMessage m WHERE m.type = 'DIRECT' " +
           "AND m.recipientId = :userId " +
           "AND NOT EXISTS (SELECT 1 FROM ChatHiddenMessage h WHERE h.messageId=m.id AND h.userId=:userId) " +
           "AND m.id NOT IN (SELECT rs.messageId FROM MessageReadStatus rs WHERE rs.userId = :userId) " +
           "GROUP BY m.senderId")
    List<Object[]> countUnreadDirectMessagesGroupedBySender(@Param("userId") String userId);
    @EntityGraph(attributePaths = {"sender","replyTo"})
    @Query("""
        select m from ChatMessage m where m.type=:type and m.roomId=:room
          and m.createdAt>=:since and lower(m.content) like lower(concat('%',:query,'%'))
          and ((m.type='GROUP' and exists (select 1 from ChatGroupMember gm,ChatGroup g
            where gm.groupId=g.id and g.id=m.roomId and gm.userId=:actor and gm.state='ACTIVE'
            and (gm.role='OWNER' or g.fullHistory=true or m.createdAt>=gm.joinedAt)))
          or (m.type='WORKSPACE' and exists (select 1 from Workspace w where w.id=m.roomId
            and (w.ownerId=:actor or exists (select 1 from WorkspaceMember wm
              where wm.workspaceId=w.id and wm.userId=:actor)))))
        order by m.createdAt desc,m.id desc
        """)
    Page<ChatMessage> roomHistory(@Param("type") ChatMessageType type,@Param("room") String room,
        @Param("actor") String actor,@Param("since") java.time.LocalDateTime since,
        @Param("query") String query,Pageable page);
    @Query("select count(m)>0 from ChatMessage m where m.type='DIRECT' and ((m.senderId=:a and m.recipientId=:b) or (m.senderId=:b and m.recipientId=:a))")
    boolean existsDirectPair(@Param("a") String a,@Param("b") String b);
    @Query("select count(h)>0 from ChatHiddenMessage h where h.userId=:actor and h.messageId=:msg")
    boolean isHidden(@Param("actor") String actor,@Param("msg") String msg);
    @Query("select h.messageId from ChatHiddenMessage h where h.userId=:actor and h.messageId in :ids")
    java.util.Set<String> hiddenIds(@Param("actor") String actor,@Param("ids") java.util.Collection<String> ids);
}
