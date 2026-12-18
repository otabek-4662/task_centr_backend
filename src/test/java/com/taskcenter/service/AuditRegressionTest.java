package com.taskcenter.service;

import com.taskcenter.model.*;
import com.taskcenter.repository.FocusTimerRepository;
import com.taskcenter.repository.TaskRepository;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Optional;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class AuditRegressionTest {
    @Test
    void noBrokerEventForRollback() {
        var source = new DriverManagerDataSource("jdbc:h2:mem:commit-test");
        var tx = new TransactionTemplate(new DataSourceTransactionManager(source));
        var notify = mock(Runnable.class);
        tx.executeWithoutResult(status -> {
            AfterCommit.publish(notify);
            status.setRollbackOnly();
        });
        verifyNoInteractions(notify);
        tx.executeWithoutResult(status -> {
            AfterCommit.publish(notify);
            verifyNoInteractions(notify);
        });
        verify(notify).run();
    }

    @Test
    void timerDoesNotWriteOrRevealTaskAfterMembershipLoss() {
        var timers = mock(FocusTimerRepository.class);
        var tasks = mock(TaskRepository.class);
        var roles = mock(WorkspaceAuthorizationService.class);
        var service = new FocusTimerService(timers, tasks, roles, Clock.systemUTC());
        var user = User.builder().id("ex-member").build();
        var timer = FocusTimer.builder().id("timer").userId(user.getId()).taskId("private")
                .startedAt(LocalDateTime.now(Clock.systemUTC()).minusHours(1)).isActive(true).build();
        when(timers.findActiveForUpdate(user.getId())).thenReturn(Optional.of(timer));
        when(tasks.findById("private")).thenReturn(Optional.of(Task.builder().id("private").workspaceId("w").build()));
        when(timers.save(timer)).thenReturn(timer);
        var stopped = service.stopTimer(user);
        assertThat(stopped.getTaskId()).isNull();
        assertThat(stopped.getLoggedHoursAdded()).isZero();
        verify(tasks, never()).save(any());
    }

    @Test
    void directReplyCanOnlyReverseTheSameParticipants() {
        var original = ChatMessage.builder().type(ChatMessageType.DIRECT).senderId("a").recipientId("b").build();
        var reply = ChatMessage.builder().type(ChatMessageType.DIRECT).senderId("b").recipientId("a").build();
        assertThat(ChatService.sameConversation(reply, original)).isTrue();
        reply.setRecipientId("c");
        assertThat(ChatService.sameConversation(reply, original)).isFalse();
    }
}
