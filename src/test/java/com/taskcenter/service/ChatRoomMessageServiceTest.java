package com.taskcenter.service;

import com.taskcenter.dto.SendPublicMessageRequest;
import com.taskcenter.dto.EditMessageRequest;
import com.taskcenter.exception.ForbiddenException;
import com.taskcenter.model.User;
import com.taskcenter.model.ChatMessage;
import com.taskcenter.model.ChatMessageType;
import com.taskcenter.repository.*;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.context.ActiveProfiles;
import java.time.LocalDateTime;
import java.util.Set;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

@DataJpaTest(showSql=false,properties={"spring.jpa.properties.hibernate.generate_statistics=true","logging.level.org.hibernate.engine.internal.StatisticalLoggingSessionEventListener=OFF"})
@ActiveProfiles("test")
@Import(ChatRoomService.class)
class ChatRoomMessageServiceTest {
    @Autowired ChatRoomService rooms;
    @Autowired ChatMessageRepository messages;
    @Autowired MessageReadStatusRepository reads;
    @Autowired UserRepository users;
    @Autowired MessageReactionRepository reactions;
    @Autowired EntityManager em;
    @Autowired org.springframework.jdbc.core.JdbcTemplate db;
    User user(String name) {
        User u=User.builder().name(name).password("synthetic").role(User.Role.USER).build();
        em.persist(u); return u;
    }
    ChatRoomMessageService svc() {
        ChatService legacy=new ChatService(null,messages,reads,users,null,null,null,reactions);
        return new ChatRoomMessageService(rooms,messages,legacy,null,reactions);
    }
    ChatRoomService.GroupView group(User owner,boolean history) {
        return rooms.create(owner.getId(),new ChatRoomService.Settings("Group","",true,false,history,true,true,true,false,false));
    }
    @Test void historyAndSearchAreScopedAndOldReplyIsRedacted() {
        var owner=user("messages-owner"); var peer=user("messages-peer");
        var g=group(owner,false); var other=group(owner,true); var service=svc();
        var old=service.send(ChatMessageType.GROUP,g.id(),owner.getId(),new SendPublicMessageRequest("old-secret",null,null));
        // Make the history boundary deterministic, independent of timestamp precision.
        var oldEntity=messages.findById(old.getId()).orElseThrow();
        em.createNativeQuery("update chat_messages set created_at=? where id=?").setParameter(1,LocalDateTime.of(2026,1,1,0,0)).setParameter(2,old.getId()).executeUpdate();
        em.clear();
        rooms.requestJoin(g.id(),peer.getId());
        service.send(ChatMessageType.GROUP,g.id(),owner.getId(),new SendPublicMessageRequest("new-visible",null,old.getId()));
        service.send(ChatMessageType.GROUP,other.id(),owner.getId(),new SendPublicMessageRequest("other-secret",null,null));
        var list=service.history(ChatMessageType.GROUP,g.id(),peer.getId(),"",PageRequest.of(0,30));
        assertThat(list).hasSize(1);
        assertThat(list.getContent().get(0).getContent()).isEqualTo("new-visible");
        assertThat(list.getContent().get(0).getReplyTo()).isNull();
        assertThat(service.history(ChatMessageType.GROUP,g.id(),peer.getId(),"secret",PageRequest.of(0,30))).isEmpty();
        assertThatThrownBy(()->service.history(ChatMessageType.GROUP,other.id(),peer.getId(),"",PageRequest.of(0,30))).isInstanceOf(ForbiddenException.class);
    }

    @Test void legacyReactionCannotBypassNewRoomMembership() {
        var owner=user("reaction-owner"); var outsider=user("reaction-outsider");var g=group(owner,true);
        var created=svc().send(ChatMessageType.GROUP,g.id(),owner.getId(),new SendPublicMessageRequest("private",null,null));
        var legacy=new ChatService(null,messages,reads,users,null,null,null,reactions);
        assertThatThrownBy(()->legacy.toggleReaction(created.getId(),outsider.getId(),"👍")).isInstanceOf(ForbiddenException.class);
    }
    @Test void removedMemberCannotReadEvenOwnMessage() {
        var owner=user("remove-msg-owner"); var peer=user("remove-msg-peer"); var g=group(owner,true); var service=svc();
        rooms.requestJoin(g.id(),peer.getId());
        service.send(ChatMessageType.GROUP,g.id(),peer.getId(),new SendPublicMessageRequest("mine",null,null));
        rooms.remove(g.id(),owner.getId(),peer.getId());
        assertThatThrownBy(()->service.history(ChatMessageType.GROUP,g.id(),peer.getId(),"",PageRequest.of(0,30)))
                .isInstanceOf(ForbiddenException.class);
    }

    @Test void fileAccessChecksCurrentMembershipAndHistory() {
        db.execute("create table if not exists chat_uploads (file_url varchar(300) primary key, thumbnail_url varchar(300),owner_id varchar(255),file_type varchar(100),file_size bigint,claimed boolean)");
        var owner=user("file-room-owner");var peer=user("file-room-peer");var outsider=user("file-room-outsider");
        var group=group(owner,false);var service=svc();
        var old=service.send(ChatMessageType.GROUP,group.id(),owner.getId(),new SendPublicMessageRequest("old",null,null));
        em.flush();
        em.createNativeQuery("update chat_messages set created_at=? where id=?").setParameter(1,LocalDateTime.of(2026,1,1,0,0)).setParameter(2,old.getId()).executeUpdate();
        em.clear();rooms.requestJoin(group.id(),peer.getId());
        var newer=service.send(ChatMessageType.GROUP,group.id(),owner.getId(),new SendPublicMessageRequest("new",null,null));
        for(var entry:java.util.Map.of("old-file.pdf",old.getId(),"new-file.pdf",newer.getId()).entrySet()) {
            var url="/api/files/chat-attachments/"+entry.getKey();
            db.update("insert into chat_uploads(file_url,owner_id,file_type,file_size,claimed) values(?,?,?,?,true)",url,owner.getId(),"application/pdf",8);
            em.persist(com.taskcenter.model.MessageAttachment.builder().message(messages.findById(entry.getValue()).orElseThrow()).fileUrl(url).fileType("application/pdf").fileSize(8L).build());
        }
        em.flush();var files=new ChatFiles(db,null);
        files.requireRead("new-file.pdf",peer.getId());
        assertThatThrownBy(()->files.requireRead("old-file.pdf",peer.getId())).isInstanceOf(com.taskcenter.exception.ResourceNotFoundException.class);
        assertThatThrownBy(()->files.requireRead("new-file.pdf",outsider.getId())).isInstanceOf(com.taskcenter.exception.ResourceNotFoundException.class);
        rooms.remove(group.id(),owner.getId(),peer.getId());em.flush();
        assertThatThrownBy(()->files.requireRead("new-file.pdf",peer.getId())).isInstanceOf(com.taskcenter.exception.ResourceNotFoundException.class);
    }

    @Test void groupHistoryQueryBudgetDoesNotGrowWithMessages() {
        var owner=user("budget-room-owner");var peer=user("budget-room-peer");var group=group(owner,true);
        rooms.requestJoin(group.id(),peer.getId());
        for(int i=0;i<105;i++) {
            var m=ChatMessage.builder().senderId(owner.getId()).roomId(group.id()).type(ChatMessageType.GROUP)
                    .content("number "+i).createdAt(LocalDateTime.of(2026,12,25,0,0).plusSeconds(i)).build();
            em.persist(m);em.persist(com.taskcenter.model.MessageAttachment.builder().message(m)
                    .fileUrl("/api/files/chat-attachments/budget-"+i).fileType("text/plain").fileSize(2L).build());
            em.persist(com.taskcenter.model.MessageReaction.builder().messageId(m.getId()).userId(peer.getId()).emoji("👍").build());
        }
        em.flush();long[] counts=new long[2];
        for(int i=0;i<2;i++) {
            em.clear();var stat=em.getEntityManagerFactory().unwrap(org.hibernate.SessionFactory.class).getStatistics();stat.clear();
            var page=svc().history(ChatMessageType.GROUP,group.id(),peer.getId(),"",PageRequest.of(0,i==0?10:100));
            assertThat(page).hasSize(i==0?10:100);counts[i]=stat.getPrepareStatementCount();
            assertThat(page).allSatisfy(m->{assertThat(m.getAttachments()).hasSize(1);assertThat(m.getReactions()).hasSize(1);});
        }
        System.out.println("ROOM_HISTORY_SQL_10="+counts[0]+" ROOM_HISTORY_SQL_100="+counts[1]);
        assertThat(counts[1]).isLessThanOrEqualTo(counts[0]+1).isLessThanOrEqualTo(12);
    }
}
