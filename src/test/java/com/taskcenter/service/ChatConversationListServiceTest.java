package com.taskcenter.service;

import com.taskcenter.model.*;
import com.taskcenter.repository.*;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import java.time.LocalDateTime;
import static org.assertj.core.api.Assertions.*;

@DataJpaTest(showSql=false)
@ActiveProfiles("test") @AutoConfigureTestDatabase(replace=AutoConfigureTestDatabase.Replace.NONE)
@Import({ChatRoomService.class,ChatRoomStateService.class,ChatConversationListService.class})
class ChatConversationListServiceTest {
    @Autowired ChatConversationListService list;
    @Autowired ChatRoomService rooms;
    @Autowired ChatRoomStateService states;
    @Autowired EntityManager em;
    User user(String name){var u=User.builder().name(name).password("synthetic").role(User.Role.USER).build();em.persist(u);return u;}
    @Test void allFourScopesAreUnifiedAndHiddenGroupNeverListed() {
        var owner=user("list-owner");var peer=user("list-peer");
        var settings=new ChatRoomService.Settings("Team group","",true,false,true,true,true,true,false,false);
        var room=rooms.create(owner.getId(),settings);rooms.requestJoin(room.id(),peer.getId());
        rooms.create(peer.getId(),new ChatRoomService.Settings("Private missing","",false,false,false,true,true,true,false,false));
        var ws=Workspace.builder().title("My workspace").ownerId(owner.getId()).build();em.persist(ws);
        var t=com.taskcenter.util.AppTime.nowUtc().plusSeconds(2);
        em.persist(ChatMessage.builder().type(ChatMessageType.GROUP).roomId(room.id()).senderId(peer.getId()).content("Group new").createdAt(t).build());
        em.persist(ChatMessage.builder().type(ChatMessageType.DIRECT).senderId(peer.getId()).recipientId(owner.getId()).content("Direct new").createdAt(t.plusSeconds(1)).build());
        em.flush();
        states.preferences(ChatMessageType.GROUP,room.id(),owner.getId(),new ChatRoomStateService.Preferences(true,false,ChatRoomState.NotificationMode.MUTED));
        em.flush();
        var all=list.list(owner.getId(),"ALL",false,false,0,20);
        assertThat(all.items()).extracting(ChatConversationListService.Row::kind)
            .containsExactlyInAnyOrder(ChatMessageType.PUBLIC,ChatMessageType.DIRECT,ChatMessageType.WORKSPACE,ChatMessageType.GROUP);
        assertThat(list.list(owner.getId(),"ALL",false,false,0,20,"@list-peer").items()).extracting(ChatConversationListService.Row::key).containsExactly(peer.getId());
        assertThat(list.list(owner.getId(),"ALL",false,false,0,20,"Team").items()).extracting(ChatConversationListService.Row::key).containsExactly(room.id());
        assertThat(list.list(owner.getId(),"ALL",false,false,0,20,"Private missing").items()).isEmpty();
        assertThat(list.list(owner.getId(),"ALL",false,false,0,20,"%").items()).isEmpty();
        assertThat(all.items().get(0).key()).isEqualTo(room.id());
        assertThat(all.items().get(0).unread()).isEqualTo(1L);
        states.preferences(ChatMessageType.GROUP,room.id(),owner.getId(),new ChatRoomStateService.Preferences(false,true,ChatRoomState.NotificationMode.MUTED));
        em.flush();
        assertThat(list.list(owner.getId(),"ALL",true,false,0,20).items()).extracting(ChatConversationListService.Row::key).containsExactly(room.id());
        assertThat(list.list(owner.getId(),"ALL",false,true,0,20).items()).extracting(ChatConversationListService.Row::kind).containsExactly(ChatMessageType.DIRECT);
    }
}
