package com.taskcenter.service;
import com.taskcenter.model.*;
import com.taskcenter.repository.NotificationRepository;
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
@ActiveProfiles("test") @Import({ChatRoomNotificationService.class,ChatRoomService.class,ChatRoomStateService.class})
class ChatRoomNotificationServiceTest {
    @Autowired ChatRoomNotificationService service;
    @Autowired ChatRoomService rooms;
    @Autowired ChatRoomStateService states;
    @Autowired NotificationRepository notifications;
    @Autowired EntityManager em;
    @org.springframework.boot.test.mock.mockito.MockBean org.springframework.messaging.simp.SimpMessagingTemplate broker;
    User user(String name){var u=User.builder().name(name).password("synthetic").role(User.Role.USER).build();em.persist(u);return u;}
    @Test void groupNotificationsHonorMentionsAllMutedAndMembership() {
        var author=user("notice-author");var mentioned=user("notice-mention");var silent=user("notice-muted");var all=user("notice-all");var outsider=user("notice-outsider");
        em.flush();
        var group=rooms.create(author.getId(),new ChatRoomService.Settings("Group","",true,false,true,true,true,true,false,false));
        for(var u:java.util.List.of(mentioned,silent,all))rooms.requestJoin(group.id(),u.getId());
        states.preferences(ChatMessageType.GROUP,group.id(),silent.getId(),new ChatRoomStateService.Preferences(false,false,ChatRoomState.NotificationMode.MUTED));
        states.preferences(ChatMessageType.GROUP,group.id(),all.getId(),new ChatRoomStateService.Preferences(false,false,ChatRoomState.NotificationMode.ALL));
        em.flush();
        service.notifyMessage(ChatMessageType.GROUP,group.id(),author.getId(),"Salom @notice-mention @notice-muted @notice-outsider");em.flush();
        assertThat(notifications.findByUserId(mentioned.getId(),PageRequest.of(0,20))).hasSize(1);
        assertThat(notifications.findByUserId(all.getId(),PageRequest.of(0,20))).hasSize(1);
        assertThat(notifications.findByUserId(silent.getId(),PageRequest.of(0,20))).isEmpty();
        assertThat(notifications.findByUserId(outsider.getId(),PageRequest.of(0,20))).isEmpty();
        assertThat(notifications.findByUserId(author.getId(),PageRequest.of(0,20))).isEmpty();
    }
}
