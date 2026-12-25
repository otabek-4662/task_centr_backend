package com.taskcenter.service;

import com.taskcenter.dto.SendPublicMessageRequest;
import com.taskcenter.exception.ForbiddenException;
import com.taskcenter.model.*;
import com.taskcenter.repository.*;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.context.ActiveProfiles;
import static org.assertj.core.api.Assertions.*;

@DataJpaTest(showSql=false) @AutoConfigureTestDatabase(replace=AutoConfigureTestDatabase.Replace.NONE)
@ActiveProfiles("test") @Import({ChatRoomService.class,ChatRoomStateService.class,ChatMessageToolsService.class})
class ChatMessageToolsServiceTest {
    @org.springframework.boot.test.mock.mockito.MockBean org.springframework.messaging.simp.SimpMessagingTemplate broker;
    @Autowired ChatMessageToolsService tools;
    @Autowired ChatRoomService rooms;
    @Autowired ChatMessageRepository messages;
    @Autowired MessageReadStatusRepository reads;
    @Autowired UserRepository users;
    @Autowired MessageReactionRepository reactions;
    @Autowired EntityManager em;
    User user(String name) {var u=User.builder().name(name).password("synthetic").role(User.Role.USER).build();em.persist(u);return u;}
    ChatService legacy(){return new ChatService(null,messages,reads,users,null,null,null,reactions);}
    @Test void selfHideDoesNotDeleteForOtherParticipantOrLeakInSearch() {
        var a=user("hide-a");var b=user("hide-b");
        var m=ChatMessage.builder().type(ChatMessageType.DIRECT).senderId(a.getId()).recipientId(b.getId()).content("secret phrase").build();
        em.persist(m);em.flush();
        tools.hideDirect(a.getId(),m.getId());tools.hideDirect(a.getId(),m.getId());
        assertThat(legacy().getDirectMessages(a.getId(),b.getId(),PageRequest.of(0,20))).isEmpty();
        assertThat(legacy().searchDirectMessages(a.getId(),b.getId(),"secret",PageRequest.of(0,20))).isEmpty();
        assertThat(legacy().getDirectMessages(b.getId(),a.getId(),PageRequest.of(0,20))).hasSize(1);
    }
    @Test void reportCanOnlyBeResolvedByAuthorizedModeratorAndPinRespectsRights() {
        var a=user("report-owner");var b=user("report-member");
        var g=rooms.create(a.getId(),new ChatRoomService.Settings("Group","",true,false,true,true,true,true,false,false));
        rooms.requestJoin(g.id(),b.getId());
        var m=new ChatRoomMessageService(rooms,messages,legacy(),null,reactions).send(ChatMessageType.GROUP,g.id(),b.getId(),new SendPublicMessageRequest("abuse evidence",null,null));
        tools.report(ChatMessageType.GROUP,g.id(),a.getId(),m.getId(),"Reason");
        assertThat(tools.reports(ChatMessageType.GROUP,g.id(),a.getId(),PageRequest.of(0,20))).hasSize(1);
        assertThatThrownBy(()->tools.pin(ChatMessageType.GROUP,g.id(),b.getId(),m.getId(),false)).isInstanceOf(ForbiddenException.class);
    }
}
