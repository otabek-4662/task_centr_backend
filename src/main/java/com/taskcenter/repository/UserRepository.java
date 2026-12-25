package com.taskcenter.repository;

import com.taskcenter.model.User;
import com.taskcenter.dto.ChatUserDto;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.Set;

public interface UserRepository extends JpaRepository<User, String> {
    @Query("SELECT new com.taskcenter.dto.ChatUserDto(u.id, u.name, u.fullName, u.email, false, u.lastSeenAt) " +
           "FROM User u WHERE u.id <> :currentUserId AND u.blocked = false")
    List<ChatUserDto> findChatUsers(@Param("currentUserId") String currentUserId);

    @Query(value="""
            SELECT new com.taskcenter.dto.ChatUserDto(u.id,u.name,COALESCE(u.fullName,u.name),'',COALESCE(p.online,false),u.lastSeenAt)
            FROM User u LEFT JOIN UserPresence p ON p.userId=u.id
            WHERE u.id<>:actor AND u.blocked=false AND u.deletedAt IS NULL AND
              (lower(u.name) LIKE :pattern ESCAPE '!' OR lower(COALESCE(u.fullName,'')) LIKE :pattern ESCAPE '!')
            ORDER BY u.name,u.id
            """,countQuery="""
            SELECT COUNT(u) FROM User u WHERE u.id<>:actor AND u.blocked=false AND u.deletedAt IS NULL AND
              (lower(u.name) LIKE :pattern ESCAPE '!' OR lower(COALESCE(u.fullName,'')) LIKE :pattern ESCAPE '!')
            """)
    Page<ChatUserDto> searchChatPeople(@Param("actor") String actor,@Param("pattern") String pattern,Pageable page);

    @Query("select u.id from User u where u.blocked = false and u.id > :afterId order by u.id")
    List<String> findBroadcastRecipientIds(@Param("afterId") String afterId, Pageable pageable);

    @Query("select count(b)>0 from ChatBlock b where (b.blockerId=:a and b.blockedId=:b) or (b.blockerId=:b and b.blockedId=:a)")
    boolean chatBlocked(@Param("a") String a,@Param("b") String b);

    @Query("select s.notificationMode from ChatRoomState s where s.userId=:recipient and s.kind='DIRECT' and s.scopeKey=:sender")
    Optional<com.taskcenter.model.ChatRoomState.NotificationMode> directNotificationMode(@Param("recipient") String recipient,@Param("sender") String sender);
    Optional<User> findByName(String name);
    Optional<User> findByEmail(String email);
    boolean existsByName(String name);
    boolean existsByIdAndDeletedAtIsNull(String userId);
    boolean existsByIdAndDeletedAtIsNullAndBlockedFalseAndAuthEpoch(String userId, long authEpoch);

    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from User u where u.id = :id")
    Optional<User> findForSecurityChange(@Param("id") String id);

    @org.springframework.data.jpa.repository.Modifying(flushAutomatically = true)
    @Query(value = "UPDATE users SET blocked = :blocked, auth_epoch = :epoch WHERE id = :id", nativeQuery = true)
    void updateSecurityState(@Param("id") String id, @Param("blocked") boolean blocked, @Param("epoch") long epoch);
    Optional<User> findByTelegramLinkToken(String token);
    // A header or a bot command without an explicit choice must never pick an arbitrary account.
    @Query("select u from User u where u.telegramChatId = :chatId and u.blocked = false " +
           "and not exists (select v.id from User v where v.telegramChatId = :chatId and v.id <> u.id)")
    Optional<User> findByTelegramChatId(@Param("chatId") Long chatId);

    List<User> findAllByTelegramChatIdOrderById(Long chatId);

    @Query(value = "select count(*) from users where telegram_chat_id = :chatId", nativeQuery = true)
    long countTelegramSlots(@Param("chatId") long chatId);

    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from User u where u.telegramLinkToken = :token")
    Optional<User> lockTelegramToken(@Param("token") String token);
    boolean existsByTelegramChatIdAndBlockedTrue(Long chatId);

    @Query(value = "SELECT EXISTS (SELECT 1 FROM users WHERE telegram_chat_id = :chatId AND deleted_at IS NOT NULL)",
            nativeQuery = true)
    boolean existsDeletedTelegramAccount(@Param("chatId") Long chatId);
    Optional<User> findByCalendarToken(String calendarToken);

    @Query("SELECT u FROM User u WHERE LOWER(u.name) = LOWER(:query) OR LOWER(u.email) = LOWER(:query)")
    Optional<User> findByNameOrEmail(@Param("query") String query);
    
    @Query("SELECT u FROM User u WHERE u.id IN :ids")
    List<User> findByIdIn(@Param("ids") Set<String> ids);

    // Assignment lookup is scoped in SQL so no foreign-user identifiers or data can enter a task.
    @Query("SELECT DISTINCT u FROM User u WHERE u.blocked = false AND u.deletedAt IS NULL " +
           "AND (u.id IN :ids OR LOWER(u.name) IN :names OR LOWER(u.email) IN :names) " +
           "AND EXISTS (SELECT 1 FROM Workspace w WHERE w.id = :workspaceId AND " +
           "(w.ownerId = u.id OR EXISTS (SELECT 1 FROM WorkspaceMember wm WHERE wm.workspaceId = w.id AND wm.userId = u.id)))")
    List<User> findAssignableUsers(@Param("workspaceId") String workspaceId,
                                   @Param("ids") java.util.Collection<String> ids,
                                   @Param("names") java.util.Collection<String> names);

    List<User> findByNameIn(java.util.Collection<String> names);

    @Query("""
            select u from User u where u.name in :names and u.id <> :actorId and u.blocked = false
              and exists (select 1 from Workspace w where w.id = :workspaceId
                  and (w.ownerId = u.id or exists (select 1 from WorkspaceMember m
                       where m.workspaceId = w.id and m.userId = u.id)))
            """)
    List<User> findWorkspaceMentionRecipients(@Param("workspaceId") String workspaceId,
                                               @Param("actorId") String actorId,
                                               @Param("names") java.util.Collection<String> names);

    long countByTelegramChatIdIsNotNull();

    List<User> findAllByTelegramChatIdIsNotNull();

    @Query("SELECT u FROM User u WHERE :search IS NULL OR :search = '' OR " +
           "LOWER(u.name) LIKE LOWER(CONCAT('%', :search, '%')) OR " +
           "LOWER(u.email) LIKE LOWER(CONCAT('%', :search, '%')) OR " +
           "LOWER(u.fullName) LIKE LOWER(CONCAT('%', :search, '%'))")
    Page<User> searchUsers(@Param("search") String search, Pageable pageable);

    @Query("SELECT DISTINCT u FROM User u WHERE u.id = (" +
           "SELECT w.ownerId FROM Workspace w WHERE w.id = :workspaceId" +
           ") OR u.id IN (" +
           "SELECT wm.userId FROM WorkspaceMember wm WHERE wm.workspaceId = :workspaceId" +
           ")")
    Page<User> findByWorkspaceId(@Param("workspaceId") String workspaceId, Pageable pageable);
}
