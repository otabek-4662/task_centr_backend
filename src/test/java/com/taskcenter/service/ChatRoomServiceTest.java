package com.taskcenter.service;

import com.taskcenter.exception.ForbiddenException;
import com.taskcenter.model.User;
import com.taskcenter.model.Workspace;
import com.taskcenter.model.WorkspaceMember;
import com.taskcenter.model.WorkspaceRole;
import com.taskcenter.repository.WorkspaceMemberRepository;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.context.ActiveProfiles;
import static org.assertj.core.api.Assertions.*;

@DataJpaTest(showSql=false)
@ActiveProfiles("test")
@Import(ChatRoomService.class)
class ChatRoomServiceTest {
    @Autowired ChatRoomService rooms;
    @Autowired EntityManager em;
    @Autowired WorkspaceMemberRepository workspaceMembers;
    User user(String name) {
        User u=User.builder().name(name).password("synthetic").role(User.Role.USER).build();
        em.persist(u);
        return u;
    }
    ChatRoomService.Settings settings(boolean open,boolean approval,boolean history) {
        return new ChatRoomService.Settings("Design team","Description",open,approval,history,true,true,true,false,false);
    }

    @Test void closedGroupRequiresAcceptedInvitationAndCannotBeDiscovered() {
        var owner=user("closed-owner"); var peer=user("closed-peer");
        var group=rooms.create(owner.getId(),settings(false,false,false));
        assertThat(rooms.discover(peer.getId(),"Design",PageRequest.of(0,20))).isEmpty();
        assertThatThrownBy(()->rooms.requestJoin(group.id(),peer.getId())).isInstanceOf(ForbiddenException.class);
    }

    @Test void invitationDoesNotGrantHistoryUntilAcceptedAndRemovalRevokesAccess() {
        var owner=user("invite-owner"); var peer=user("invite-peer");
        var group=rooms.create(owner.getId(),settings(false,false,false));
        rooms.invite(group.id(),owner.getId(),peer.getId());
        assertThatThrownBy(()->rooms.requireGroupMember(group.id(),peer.getId())).isInstanceOf(ForbiddenException.class);
    }

    @Test void acceptedMemberReceivesCutoffAndCannotManage() {
        var owner=user("accept-owner"); var peer=user("accept-peer");
        var group=rooms.create(owner.getId(),settings(false,false,false));
        rooms.invite(group.id(),owner.getId(),peer.getId());
        rooms.acceptInvitation(group.id(),peer.getId());
        assertThat(rooms.requireGroupMember(group.id(),peer.getId()).historyFrom()).isNotNull();
        assertThat(rooms.mine(peer.getId(),PageRequest.of(0,20))).extracting(ChatRoomService.GroupView::id).containsExactly(group.id());
        assertThatThrownBy(()->rooms.configure(group.id(),peer.getId(),settings(true,false,true))).isInstanceOf(ForbiddenException.class);
    }

    @Test void ownerRemovalRevokesMembership() {
        var owner=user("remove-owner"); var peer=user("remove-peer");
        var group=rooms.create(owner.getId(),settings(true,false,true));
        rooms.requestJoin(group.id(),peer.getId());
        assertThat(rooms.requireGroupMember(group.id(),peer.getId()).historyFrom()).isNull();
        rooms.remove(group.id(),owner.getId(),peer.getId());
        assertThatThrownBy(()->rooms.requireGroupMember(group.id(),peer.getId())).isInstanceOf(ForbiddenException.class);
    }

    @Test void openApprovalDoesNotGrantAccessBeforeApproval() {
        var owner=user("approval-owner"); var peer=user("approval-peer");
        var group=rooms.create(owner.getId(),settings(true,true,true));
        assertThat(rooms.requestJoin(group.id(),peer.getId())).isEqualTo("REQUESTED");
        rooms.approve(group.id(),owner.getId(),peer.getId());
        assertThat(rooms.requireGroupMember(group.id(),peer.getId()).historyFrom()).isNull();
    }

    @Test void adminCannotPromoteAnotherOrChangeOwnerSettings() {
        var owner=user("admin-owner"); var peer=user("admin-peer"); var other=user("admin-other");
        var group=rooms.create(owner.getId(),settings(true,false,true));
        rooms.requestJoin(group.id(),peer.getId());
        rooms.requestJoin(group.id(),other.getId());
        rooms.setAdmin(group.id(),owner.getId(),peer.getId(),ChatRoomService.INVITE);
        assertThat(rooms.requireGroupMember(group.id(),peer.getId()).rights()).isEqualTo(ChatRoomService.INVITE);
        assertThatThrownBy(()->rooms.setAdmin(group.id(),peer.getId(),other.getId(),ChatRoomService.ALL_ADMIN_RIGHTS)).isInstanceOf(ForbiddenException.class);
    }

    @Test void workspaceOwnerRosterIsAuthoritative() {
        var owner=user("workspace-owner"); var peer=user("workspace-peer");
        var ws=Workspace.builder().ownerId(owner.getId()).title("Development").build();
        em.persist(ws); em.flush();
        workspaceMembers.saveAndFlush(WorkspaceMember.builder().workspaceId(ws.getId()).userId(peer.getId()).role(WorkspaceRole.MEMBER).build());
        assertThat(rooms.requireWorkspaceMember(ws.getId(),owner.getId()).owner()).isTrue();
        assertThat(rooms.requireWorkspaceMember(ws.getId(),peer.getId()).owner()).isFalse();
        workspaceMembers.deleteById(new com.taskcenter.model.WorkspaceMemberId(ws.getId(),peer.getId()));
        workspaceMembers.flush();
        assertThatThrownBy(()->rooms.requireWorkspaceMember(ws.getId(),peer.getId())).isInstanceOf(ForbiddenException.class);
    }
}
