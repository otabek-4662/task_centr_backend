package com.taskcenter.service;

import com.taskcenter.dto.TelegramReminderTaskDto;
import com.taskcenter.model.ChatMessage;
import com.taskcenter.model.ChatMessageType;
import com.taskcenter.model.TelegramReminderLog;
import com.taskcenter.model.User;
import com.taskcenter.repository.*;
import jakarta.persistence.EntityManager;
import org.hibernate.SessionFactory;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.test.context.ActiveProfiles;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

@DataJpaTest(showSql = false, properties = {
        "logging.level.org.hibernate.engine.internal.StatisticalLoggingSessionEventListener=OFF",
        "spring.jpa.properties.hibernate.generate_statistics=true"})
@ActiveProfiles("test")
class IntegrationQueryBudgetTest {
    @Autowired EntityManager em;
    @Autowired ChatMessageRepository messages;
    @Autowired UserRepository users;
    @Autowired MessageReadStatusRepository reads;
    @Autowired TelegramReminderLogRepository reminders;

    private User user(String name) {
        User u = User.builder().name(name).password("synthetic").role(User.Role.USER).build();
        em.persist(u);
        return u;
    }

    @Test
    void latestConversationReplyQueriesStayBounded() {
        User owner = user("conversation-owner");
        LocalDateTime now = LocalDateTime.of(2026, 12, 25, 3, 0);
        for (int i = 0; i < 24; i++) {
            User partner = user("conversation-peer-" + i);
            ChatMessage older = ChatMessage.builder().senderId(partner.getId()).recipientId(owner.getId())
                    .type(ChatMessageType.DIRECT).content("older-" + i).createdAt(now.minusMinutes(1)).build();
            em.persist(older);
            ChatMessage newest = ChatMessage.builder().senderId(owner.getId()).recipientId(partner.getId())
                    .type(ChatMessageType.DIRECT).content("newest-" + i).replyToId(older.getId()).createdAt(now).build();
            em.persist(newest);
        }
        em.flush();
        em.clear();
        var stats = em.getEntityManagerFactory().unwrap(SessionFactory.class).getStatistics();
        stats.clear();
        ChatPresenceService presence = mock(ChatPresenceService.class);
        when(presence.getOnlineUsers()).thenReturn(Set.of());
        ChatService service = new ChatService(null, messages, reads, users, null, presence, null, null);
        var result = service.getConversations(owner.getId());
        long statements = stats.getPrepareStatementCount();
        assertThat(result).hasSize(24);
        assertThat(result).allSatisfy(row -> {
            assertThat(row.getLastMessage().getContent()).startsWith("newest-");
            assertThat(row.getLastMessage().getReplyTo().getContent()).startsWith("older-");
            assertThat(row.getUnreadCount()).isEqualTo(1);
        });
        System.out.println("AUDIT_CONVERSATION_STATEMENTS=" + statements);
        assertThat(statements).isLessThanOrEqualTo(10);
    }

    @Test
    void dueTomorrowDedupReadDoesNotScalePerRecipient() {
        LocalDateTime now = LocalDateTime.of(2026, 12, 25, 18, 0);
        List<TelegramReminderTaskDto> tasks = new ArrayList<>();
        List<User> recipients = new ArrayList<>();
        for (int i = 0; i < 24; i++) {
            String id = "reminder-user-" + i;
            String taskId = "reminder-task-" + i;
            recipients.add(User.builder().id(id).telegramChatId(10000L + i).build());
            tasks.add(TelegramReminderTaskDto.builder().taskId(taskId).title("synthetic")
                    .workspaceId("synthetic").dueDate(now.toLocalDate().plusDays(1))
                    .userId(id).telegramChatId(10000L + i).build());
            em.persist(TelegramReminderLog.builder().taskId(taskId).userId(id)
                    .type(TelegramReminderLog.ReminderType.DUE_TOMORROW).build());
        }
        em.flush();
        em.clear();
        var stats = em.getEntityManagerFactory().unwrap(SessionFactory.class).getStatistics();
        stats.clear();
        TaskRepository taskRepo = mock(TaskRepository.class);
        UserRepository userRepo = mock(UserRepository.class);
        when(taskRepo.findTasksWithAssigneesForTelegramReminder(any(), any())).thenReturn(tasks);
        when(userRepo.findByIdIn(anySet())).thenReturn(recipients);
        ApplicationEventPublisher publisher = mock(ApplicationEventPublisher.class);
        TelegramSchedulerService service = new TelegramSchedulerService(taskRepo, reminders, userRepo,
                null, publisher, Clock.systemUTC(), "https://example.test", true);
        service.sendDueTomorrowReminders(now);
        long statements = stats.getPrepareStatementCount();
        verifyNoInteractions(publisher);
        System.out.println("AUDIT_REMINDER_STATEMENTS=" + statements);
        assertThat(statements).isLessThanOrEqualTo(2);
    }
}
