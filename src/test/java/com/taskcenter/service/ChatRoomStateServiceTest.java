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

@DataJpaTest(showSql=false)
@ActiveProfiles("test") @AutoConfigureTestDatabase(replace=AutoConfigureTestDatabase.Replace.NONE)
@Import({ChatRoomService.class,ChatRoomStateService.class})
class ChatRoomStateServiceTest {
    @Autowired ChatRoomStateService states;
    @Autowired ChatRoomService rooms;
    @Autowired ChatMessageRepository messages;
    @Autowired MessageReadStatusRepository reads;
    @Autowired UserRepository users;
    @Autowired MessageReactionRepository reactions;
    @Autowired EntityManager em;
    User user(String name) {var u=User.builder().name(name).password("synthetic").role(User.Role.USER).build();em.persist(u);return u;}
    ChatRoomService.GroupView group(User owner) {return rooms.create(owner.getId(),new ChatRoomService.Settings("Group","",true,false,true,true,true,true,false,false));}
    ChatRoomMessageService svc() {return new ChatRoomMessageService(rooms,messages,new ChatService(null,messages,reads,users,null,null,null,reactions),null,reactions);}
    @Test void cursorIsMonotoneAndReadersAreCurrentMembers() {
        var owner=user("read-cursor-owner");var peer=user("read-cursor-peer");var group=group(owner);
        rooms.requestJoin(group.id(),peer.getId());var service=svc();
        var first=service.send(ChatMessageType.GROUP,group.id(),owner.getId(),new SendPublicMessageRequest("first",null,null));
        var second=service.send(ChatMessageType.GROUP,group.id(),owner.getId(),new SendPublicMessageRequest("second",null,null));
        states.markRead(ChatMessageType.GROUP,group.id(),peer.getId(),second.getId());
        states.markRead(ChatMessageType.GROUP,group.id(),peer.getId(),first.getId());
        assertThat(states.get(ChatMessageType.GROUP,group.id(),peer.getId()).lastReadId()).isEqualTo(second.getId());
        assertThat(states.readers(ChatMessageType.GROUP,group.id(),owner.getId(),first.getId(),PageRequest.of(0,20)))
            .extracting(ChatRoomStateService.Reader::id).containsExactly(peer.getId());
        rooms.remove(group.id(),owner.getId(),peer.getId());
        assertThat(states.readers(ChatMessageType.GROUP,group.id(),owner.getId(),first.getId(),PageRequest.of(0,20))).isEmpty();
    }
    @Test void preferencesBelongOnlyToViewerAndOutsiderCannotCreateState() {
        var owner=user("prefs-owner");var peer=user("prefs-peer");var outsider=user("prefs-outsider");var group=group(owner);
        rooms.requestJoin(group.id(),peer.getId());
        states.preferences(ChatMessageType.GROUP,group.id(),peer.getId(),new ChatRoomStateService.Preferences(true,true,ChatRoomState.NotificationMode.MUTED));
        assertThat(states.get(ChatMessageType.GROUP,group.id(),peer.getId()).preferences().pinned()).isTrue();
        assertThat(states.get(ChatMessageType.GROUP,group.id(),owner.getId()).preferences().pinned()).isFalse();
        assertThatThrownBy(()->states.preferences(ChatMessageType.GROUP,group.id(),outsider.getId(),new ChatRoomStateService.Preferences(true,false,ChatRoomState.NotificationMode.ALL))).isInstanceOf(ForbiddenException.class);
    }
}
