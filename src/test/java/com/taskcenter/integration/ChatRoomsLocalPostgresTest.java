package com.taskcenter.integration;

import com.taskcenter.dto.SendPublicMessageRequest;
import com.taskcenter.dto.SendDirectMessageRequest;
import com.taskcenter.exception.ForbiddenException;
import com.taskcenter.model.*;
import com.taskcenter.repository.UserRepository;
import com.taskcenter.service.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;
import org.flywaydb.core.Flyway;
import static org.assertj.core.api.Assertions.*;

/** Local isolated Postgres acceptance, never connects to configured production URL. */
@SpringBootTest(properties={
    "spring.datasource.url=jdbc:postgresql://127.0.0.1:55432/postgres",
    "spring.datasource.username=agent","spring.datasource.password=",
    "spring.datasource.driver-class-name=org.postgresql.Driver",
    "spring.jpa.database-platform=org.hibernate.dialect.PostgreSQLDialect",
    "spring.jpa.properties.hibernate.dialect=org.hibernate.dialect.PostgreSQLDialect",
    "spring.jpa.hibernate.ddl-auto=validate","spring.flyway.enabled=true",
    "spring.autoconfigure.exclude=","app.seed.enabled=false"})
@ActiveProfiles("test") @Transactional
@EnabledIfEnvironmentVariable(named="LOCAL_CHAT_POSTGRES",matches="true")
class ChatRoomsLocalPostgresTest {
    @Autowired Flyway flyway;
    @Autowired ChatModerationHistory moderation;
    @Autowired AccountLifecycleService accounts;
    @Autowired UserRepository users;
    @Autowired ChatRoomService rooms;
    @Autowired ChatRoomMessageService messages;
    @Autowired ChatRoomStateService states;
    @Autowired ChatBlockService blocks;
    @Autowired ChatService legacy;
    @Autowired ChatConversationListService list;
    @Autowired ChatMessageToolsService tools;
    @Autowired com.taskcenter.repository.NotificationRepository notifications;
    User user(String name) {return users.saveAndFlush(User.builder().name(name).password("synthetic").role(User.Role.USER).build());}

    @Test void migrationsAndGroupReadCursorWorkWithRealPostgres() {
        assertThat(flyway.info().current().getVersion().getVersion()).isGreaterThanOrEqualTo("78");
        var a=user("pg-chat-a");var b=user("pg-chat-b");
        var group=rooms.create(a.getId(),new ChatRoomService.Settings("Private","",false,false,false,true,true,true,false,false));
        rooms.invite(group.id(),a.getId(),b.getId());rooms.acceptInvitation(group.id(),b.getId());
        var message=messages.send(ChatMessageType.GROUP,group.id(),a.getId(),new SendPublicMessageRequest("PG message @pg-chat-b",null,null));
        assertThat(messages.history(ChatMessageType.GROUP,group.id(),b.getId(),"PG",PageRequest.of(0,20))).hasSize(1);
        assertThat(list.list(b.getId(),"GROUP",false,false,0,20).items()).extracting(ChatConversationListService.Row::key).containsExactly(group.id());
        assertThat(notifications.findByUserId(b.getId(),PageRequest.of(0,20))).hasSize(1);
        states.markRead(ChatMessageType.GROUP,group.id(),b.getId(),message.getId());
        states.markRead(ChatMessageType.GROUP,group.id(),b.getId(),message.getId());
        assertThat(states.readers(ChatMessageType.GROUP,group.id(),a.getId(),message.getId(),PageRequest.of(0,20))).extracting(ChatRoomStateService.Reader::id).containsExactly(b.getId());
        tools.pin(ChatMessageType.GROUP,group.id(),a.getId(),message.getId(),false);
        assertThat(tools.pinned(ChatMessageType.GROUP,group.id(),b.getId())).isEqualTo(message.getId());
        tools.report(ChatMessageType.GROUP,group.id(),b.getId(),message.getId(),"Synthetic report");
        var report=tools.reports(ChatMessageType.GROUP,group.id(),a.getId(),PageRequest.of(0,10)).getContent().get(0);
        assertThat(report.evidence()).contains("PG message");
        tools.resolve(ChatMessageType.GROUP,group.id(),a.getId(),report.id(),ChatReport.Status.RESOLVED,"Reviewed");
        assertThat(tools.reports(ChatMessageType.GROUP,group.id(),a.getId(),PageRequest.of(0,10)).getContent().get(0).status()).isEqualTo(ChatReport.Status.RESOLVED);
        var dm=legacy.sendDirectMessage(a.getId(),new SendDirectMessageRequest(b.getId(),"Private",null,null));
        states.markRead(ChatMessageType.DIRECT,a.getId(),b.getId(),dm.getId());
        assertThat(states.readers(ChatMessageType.DIRECT,b.getId(),a.getId(),dm.getId(),PageRequest.of(0,20))).extracting(ChatRoomStateService.Reader::id).containsExactly(b.getId());
        tools.hideDirect(a.getId(),dm.getId());
        assertThat(legacy.getDirectMessages(a.getId(),b.getId(),PageRequest.of(0,20))).isEmpty();
        assertThat(legacy.getDirectMessages(b.getId(),a.getId(),PageRequest.of(0,20))).hasSize(1);
        blocks.block(b.getId(),a.getId());blocks.block(b.getId(),a.getId());
        assertThatThrownBy(()->legacy.sendDirectMessage(a.getId(),new SendDirectMessageRequest(b.getId(),"Blocked",null,null))).isInstanceOf(ForbiddenException.class);
    }

    @Test void keyedRetryAndTransferAndPrivateModerationAreScoped() {
        var a=user("pg-hard-a");var b=user("pg-hard-b");var c=user("pg-hard-c");
        var g=rooms.create(a.getId(),new ChatRoomService.Settings("Hardening","",false,false,true,true,true,true,false,false));
        rooms.invite(g.id(),a.getId(),b.getId());rooms.acceptInvitation(g.id(),b.getId());
        var request=new SendPublicMessageRequest("one",null,null,"unique-key");
        var sent=messages.send(ChatMessageType.GROUP,g.id(),b.getId(),request);
        assertThat(messages.send(ChatMessageType.GROUP,g.id(),b.getId(),request).getId()).isEqualTo(sent.getId());
        assertThat(messages.history(ChatMessageType.GROUP,g.id(),b.getId(),"one",PageRequest.of(0,20))).hasSize(1);
        rooms.transferOwner(g.id(),a.getId(),b.getId());
        assertThat(rooms.requireGroupMember(g.id(),b.getId()).owner()).isTrue();
        assertThat(rooms.requireGroupMember(g.id(),a.getId()).owner()).isFalse();
        rooms.remove(g.id(),b.getId(),a.getId());
        var entries=moderation.scoped(ChatMessageType.GROUP,g.id(),b.getId(),PageRequest.of(0,20));
        assertThat(entries).extracting(ChatModerationHistory.Entry::action).contains("OWNER_TRANSFERRED","MEMBER_REMOVED");
        var pub=new SendPublicMessageRequest("public",null,null,"public-key");
        assertThat(legacy.sendPublicMessage(c.getId(),pub).getId()).isEqualTo(legacy.sendPublicMessage(c.getId(),pub).getId());
        var dm=new SendDirectMessageRequest(b.getId(),"private",null,null,"dm-key");
        assertThat(legacy.sendDirectMessage(c.getId(),dm).getId()).isEqualTo(legacy.sendDirectMessage(c.getId(),dm).getId());
    }

    @Test
    @Transactional(propagation=org.springframework.transaction.annotation.Propagation.NOT_SUPPORTED)
    void concurrentRetriedSendCommitsOnlyOnceAndOwnerCannotRetire() throws Exception {
        var a=user("pg-concurrent-a");var b=user("pg-concurrent-b");var c=user("pg-concurrent-c");
        var group=rooms.create(a.getId(),new ChatRoomService.Settings("Concurrent","",false,false,true,true,true,true,false,false));
        rooms.invite(group.id(),a.getId(),b.getId());rooms.acceptInvitation(group.id(),b.getId());
        var request=new SendPublicMessageRequest("parallel",null,null,"one-retry");
        var start=new java.util.concurrent.CountDownLatch(1);
        var pool=java.util.concurrent.Executors.newFixedThreadPool(2);
        try {
            var f1=pool.submit(()->{start.await();return messages.send(ChatMessageType.GROUP,group.id(),a.getId(),request).getId();});
            var f2=pool.submit(()->{start.await();return messages.send(ChatMessageType.GROUP,group.id(),a.getId(),request).getId();});
            start.countDown();
            String id=f1.get(20,java.util.concurrent.TimeUnit.SECONDS);
            assertThat(f2.get(20,java.util.concurrent.TimeUnit.SECONDS)).isEqualTo(id);
            assertThat(messages.history(ChatMessageType.GROUP,group.id(),b.getId(),"parallel",PageRequest.of(0,20))).hasSize(1);
            assertThatThrownBy(()->messages.send(ChatMessageType.GROUP,group.id(),a.getId(),new SendPublicMessageRequest("changed",null,null,"one-retry")))
                .isInstanceOf(com.taskcenter.exception.ConflictException.class);
            assertThatThrownBy(()->accounts.delete(a.getId(),java.util.Map.of(),c))
                .isInstanceOf(com.taskcenter.exception.ConflictException.class);
            assertThatThrownBy(()->rooms.transferOwner(group.id(),b.getId(),c.getId())).isInstanceOf(ForbiddenException.class);
            assertThatThrownBy(()->rooms.transferOwner(group.id(),a.getId(),c.getId())).isInstanceOf(ForbiddenException.class);
            assertThatThrownBy(()->messages.delete(ChatMessageType.GROUP,group.id(),b.getId(),id)).isInstanceOf(ForbiddenException.class);
            // Member's delete was rejected. Owner removes the message; retry cannot resurrect it.
            var original=messages.history(ChatMessageType.GROUP,group.id(),a.getId(),"parallel",PageRequest.of(0,20)).getContent().get(0);
            messages.delete(ChatMessageType.GROUP,group.id(),a.getId(),original.getId());
            assertThatThrownBy(()->messages.send(ChatMessageType.GROUP,group.id(),a.getId(),request))
                .isInstanceOf(com.taskcenter.exception.ConflictException.class);
            rooms.transferOwner(group.id(),a.getId(),b.getId());
            accounts.delete(a.getId(),java.util.Map.of(),c);
            assertThat(users.findById(a.getId())).isEmpty();
            assertThatThrownBy(()->moderation.scoped(ChatMessageType.GROUP,group.id(),a.getId(),PageRequest.of(0,20))).isInstanceOf(ForbiddenException.class);
        } finally {pool.shutdownNow();}
    }
}
