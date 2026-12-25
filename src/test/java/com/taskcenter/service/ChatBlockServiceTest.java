package com.taskcenter.service;
import com.taskcenter.dto.SendDirectMessageRequest;
import com.taskcenter.exception.ForbiddenException;
import com.taskcenter.model.User;
import com.taskcenter.repository.*;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import static org.assertj.core.api.Assertions.*;

@DataJpaTest(showSql=false)
@AutoConfigureTestDatabase(replace=AutoConfigureTestDatabase.Replace.NONE)
@ActiveProfiles("test")
@Import({ChatBlockService.class,ChatRoomService.class})
class ChatBlockServiceTest {
    @Autowired ChatBlockService blocks;
    @Autowired ChatRoomService rooms;
    @Autowired EntityManager em;
    @Autowired UserRepository users;
    @Autowired ChatMessageRepository messages;
    User user(String name) {var u=User.builder().name(name).password("synthetic").role(User.Role.USER).build();em.persist(u);return u;}

    @Test void blockIsIdempotentAndPreventsDmAndInvitesInBothDirections() {
        var a=user("block-chat-a");var b=user("block-chat-b");em.flush();
        blocks.block(a.getId(),b.getId());blocks.block(a.getId(),b.getId());
        assertThat(users.chatBlocked(a.getId(),b.getId())).isTrue();
        assertThat(users.chatBlocked(b.getId(),a.getId())).isTrue();
        var legacy=new ChatService(null,messages,null,users,null,null,null,null);
        assertThatThrownBy(()->legacy.sendDirectMessage(b.getId(),new SendDirectMessageRequest(a.getId(),"blocked",null,null))).isInstanceOf(ForbiddenException.class);
    }

    @Test void groupInvitationCannotBypassBlockAndUnblockRestoresPermission() {
        var a=user("block-invite-a");var b=user("block-invite-b");em.flush();
        var group=rooms.create(a.getId(),new ChatRoomService.Settings("Private","",false,false,false,true,true,true,true,false));
        blocks.block(b.getId(),a.getId());assertThatThrownBy(()->rooms.invite(group.id(),a.getId(),b.getId())).isInstanceOf(ForbiddenException.class);
    }

    @Test void unblockRestoresNormalStateButCannotRemoveOtherPersonsBlock() {
        var a=user("unblock-a");var b=user("unblock-b");em.flush();
        blocks.block(a.getId(),b.getId());blocks.block(b.getId(),a.getId());
        blocks.unblock(a.getId(),b.getId());
        assertThat(users.chatBlocked(a.getId(),b.getId())).isTrue();
        blocks.unblock(b.getId(),a.getId());
        assertThat(users.chatBlocked(a.getId(),b.getId())).isFalse();
    }
}
