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
           "FROM User u WHERE u.id <> :currentUserId")
    List<ChatUserDto> findChatUsers(@Param("currentUserId") String currentUserId);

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
    Optional<User> findByTelegramChatId(Long chatId);
    boolean existsByTelegramChatIdAndBlockedTrue(Long chatId);

    @Query(value = "SELECT EXISTS (SELECT 1 FROM users WHERE telegram_chat_id = :chatId AND deleted_at IS NOT NULL)",
            nativeQuery = true)
    boolean existsDeletedTelegramAccount(@Param("chatId") Long chatId);
    Optional<User> findByCalendarToken(String calendarToken);

    @Query("SELECT u FROM User u WHERE LOWER(u.name) = LOWER(:query) OR LOWER(u.email) = LOWER(:query)")
    Optional<User> findByNameOrEmail(@Param("query") String query);
    
    @Query("SELECT u FROM User u WHERE u.id IN :ids")
    List<User> findByIdIn(@Param("ids") Set<String> ids);

    List<User> findByNameIn(java.util.Collection<String> names);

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
