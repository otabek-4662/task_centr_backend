package com.taskcenter.repository;

import com.taskcenter.model.BoardColumn;
import com.taskcenter.model.Task;
import com.taskcenter.model.User;
import com.taskcenter.model.Workspace;
import com.taskcenter.model.WorkspaceMember;
import com.taskcenter.model.WorkspaceRole;
import com.taskcenter.model.WorkspaceInvitation;
import com.taskcenter.service.WorkspaceAuthorizationService;
import com.taskcenter.service.WorkspaceMemberService;
import com.taskcenter.util.AppTime;
import org.hibernate.BaseSessionEventListener;
import org.hibernate.Session;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.test.context.ActiveProfiles;

import jakarta.persistence.EntityManager;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

@DataJpaTest
@ActiveProfiles("test")
class WorkspaceQueriesTest {

    @Autowired
    private WorkspaceRepository workspaceRepository;
    @Autowired
    private WorkspaceMemberRepository memberRepository;
    @Autowired
    private ColumnRepository columnRepository;
    @Autowired
    private TaskRepository taskRepository;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private EntityManager em;

    @Autowired
    private WorkspaceInvitationRepository invitations;

    private User owner;
    private User member;
    private Workspace workspace;

    @BeforeEach
    void seed() {
        owner = userRepository.save(User.builder()
                .name("repo-owner").password("x").role(User.Role.USER).build());
        member = userRepository.save(User.builder()
                .name("repo-member").password("x").role(User.Role.USER).build());
        userRepository.save(User.builder()
                .name("repo-stranger").password("x").role(User.Role.USER).build());

        workspace = workspaceRepository.save(Workspace.builder()
                .title("Repo WS").ownerId(owner.getId()).build());
        memberRepository.save(WorkspaceMember.builder()
                .workspaceId(workspace.getId()).userId(member.getId()).role(WorkspaceRole.MEMBER).build());
    }

    @Test
    void rosterIncludesOwnerWithoutMembershipAndUsesOnlyThisWorkspace() {
        var other = workspaceRepository.save(Workspace.builder().title("Other").ownerId(member.getId()).build());
        memberRepository.save(WorkspaceMember.builder().workspaceId(other.getId())
                .userId(userRepository.findByName("repo-stranger").orElseThrow().getId())
                .role(WorkspaceRole.ADMIN).build());
        member.setFullName("Full name");
        em.flush();
        assertThat(memberRepository.findRoster(workspace.getId(), owner.getId()))
                .extracting(WorkspaceMemberRepository.RosterEntry::getId,
                        WorkspaceMemberRepository.RosterEntry::getRole,
                        WorkspaceMemberRepository.RosterEntry::getFullName)
                .containsExactlyInAnyOrder(tuple(owner.getId(), "OWNER", owner.getName()),
                        tuple(member.getId(), "MEMBER", "Full name"));
    }

    @Test
    void memberListUsesOneRosterQueryAndPreservesOwnerAndPendingInvites() {
        var removed = userRepository.save(User.builder().name("removed").password("x").role(User.Role.USER).build());
        memberRepository.save(WorkspaceMember.builder().workspaceId(workspace.getId())
                .userId(removed.getId()).role(WorkspaceRole.MEMBER).build());
        userRepository.delete(removed);
        memberRepository.save(WorkspaceMember.builder().workspaceId(workspace.getId())
                .userId(owner.getId()).role(WorkspaceRole.VIEWER).build());
        var invite = invitations.save(WorkspaceInvitation.builder().senderId(owner.getId()).workspaceId(workspace.getId())
                .tokenHash("pending").role(WorkspaceRole.VIEWER).expiresAt(AppTime.nowUtc().plusDays(1)).build());
        em.flush();
        em.clear();
        var service = new WorkspaceMemberService(memberRepository, userRepository, workspaceRepository,
                new WorkspaceAuthorizationService(workspaceRepository, memberRepository), invitations, null);
        var counter = new BaseSessionEventListener() {
            int queries;
            @Override public void jdbcPrepareStatementStart() { queries++; }
        };
        em.unwrap(Session.class).addEventListeners(counter);
        var result = service.getWorkspaceMembers(workspace.getId(), owner);
        assertThat(result).extracting("id", "role").containsExactlyInAnyOrder(
                tuple(owner.getId(), WorkspaceRole.OWNER),
                tuple(member.getId(), WorkspaceRole.MEMBER),
                tuple(invite.getId(), WorkspaceRole.VIEWER));
        assertThat(counter.queries).as("access, roster, pending invitations").isEqualTo(3);
    }

    @Test
    void findByOwnerIdOrMemberUserId_returnsWorkspaceForOwnerAndMember() {
        List<Workspace> forOwner =
                workspaceRepository.findByOwnerIdOrMemberUserId(owner.getId());
        List<Workspace> forMember =
                workspaceRepository.findByOwnerIdOrMemberUserId(member.getId());

        assertThat(forOwner).extracting(Workspace::getId).contains(workspace.getId());
        assertThat(forMember).extracting(Workspace::getId).contains(workspace.getId());
    }

    @Test
    void findByOwnerIdOrMemberUserId_returnsEmptyForStranger() {
        User stranger = userRepository.findByName("repo-stranger").orElseThrow();

        assertThat(workspaceRepository.findByOwnerIdOrMemberUserId(stranger.getId())).isEmpty();
    }

    @Test
    void findMaxOrderByWorkspaceId_emptyIsZeroThenMax() {
        assertThat(columnRepository.findMaxOrderByWorkspaceId(workspace.getId())).isZero();

        columnRepository.save(BoardColumn.builder()
                .workspaceId(workspace.getId()).title("A").order(1).build());
        columnRepository.save(BoardColumn.builder()
                .workspaceId(workspace.getId()).title("B").order(2).build());

        assertThat(columnRepository.findMaxOrderByWorkspaceId(workspace.getId())).isEqualTo(2);
    }

    @Test
    void findMaxOrderByColumnId_tracksTasksInsideColumn() {
        BoardColumn col = columnRepository.save(BoardColumn.builder()
                .workspaceId(workspace.getId()).title("A").order(1).build());

        assertThat(taskRepository.findMaxLexoRankByColumnId(col.getId())).isNull();

        taskRepository.save(Task.builder()
                .workspaceId(workspace.getId()).columnId(col.getId())
                .publicId("WFM-1").title("T1").lexoRank("0000000001").build());
        taskRepository.save(Task.builder()
                .workspaceId(workspace.getId()).columnId(col.getId())
                .publicId("WFM-2").title("T2").lexoRank("0000000004").build());

        assertThat(taskRepository.findMaxLexoRankByColumnId(col.getId())).isEqualTo("0000000004");
    }

    @Test
    void deleteById_softDeletes_workspaceHiddenFromQueries() {
        Workspace ws = workspaceRepository.save(Workspace.builder()
                .title("Soft").ownerId(owner.getId()).build());
        workspaceRepository.flush();
        em.clear();

        workspaceRepository.deleteById(ws.getId());
        workspaceRepository.flush();
        em.clear();

        assertThat(workspaceRepository.findById(ws.getId())).isEmpty();
        assertThat(workspaceRepository.findByOwnerIdOrMemberUserId(owner.getId()))
                .extracting(Workspace::getId)
                .doesNotContain(ws.getId());
    }
}
