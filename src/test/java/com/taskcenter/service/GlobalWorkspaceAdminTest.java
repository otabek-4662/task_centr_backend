package com.taskcenter.service;

import com.taskcenter.exception.ForbiddenException;
import com.taskcenter.model.User;
import com.taskcenter.model.Workspace;
import com.taskcenter.repository.WorkspaceMemberRepository;
import com.taskcenter.repository.WorkspaceRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import java.util.List;
import java.util.Optional;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class GlobalWorkspaceAdminTest {
    private final WorkspaceRepository workspaces = mock(WorkspaceRepository.class);
    private final WorkspaceMemberRepository members = mock(WorkspaceMemberRepository.class);
    private final WorkspaceAuthorizationService auth = new WorkspaceAuthorizationService(workspaces, members);
    private final User admin = User.builder().id("admin").build();
    private final Workspace ws = Workspace.builder().id("new-ws").ownerId("owner").title("New").build();

    @AfterEach void cleanup() { SecurityContextHolder.clearContext(); }

    private void authenticate(String authority) {
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                admin, null, List.of(new SimpleGrantedAuthority(authority))));
    }

    @Test void globalAdminCanReadEditAndManageNewWorkspaceWithoutMembership() {
        authenticate("ROLE_GLOBAL_WORKSPACE_ADMIN");
        when(workspaces.findById("new-ws")).thenReturn(Optional.of(ws));
        assertThat(auth.checkAccess("new-ws", admin)).isSameAs(ws);
        assertThat(auth.checkCanEdit("new-ws", admin)).isSameAs(ws);
        assertThat(auth.checkAdmin("new-ws", admin)).isSameAs(ws);
        assertThat(auth.getRole(ws, admin.getId())).isEmpty();
        assertThatThrownBy(() -> auth.checkOwner("new-ws", admin)).isInstanceOf(ForbiddenException.class);
        assertThat(auth.hasAccess(ws, "unrelated")).isFalse();
    }

    @Test void ordinarySessionCannotAccessUnrelatedWorkspace() {
        authenticate("ROLE_USER");
        when(workspaces.findById("new-ws")).thenReturn(Optional.of(ws));
        assertThatThrownBy(() -> auth.checkAccess("new-ws", admin)).isInstanceOf(ForbiddenException.class);
        assertThatThrownBy(() -> auth.checkCanEdit("new-ws", admin)).isInstanceOf(ForbiddenException.class);
    }

    @Test void globalAdminListsAllButOrdinarySessionListsOwn() {
        var service = new WorkspaceService(workspaces, auth, null, null, null);
        var pageable = PageRequest.of(0, 20);
        authenticate("ROLE_GLOBAL_WORKSPACE_ADMIN");
        when(workspaces.findAll(pageable)).thenReturn(new PageImpl<>(List.of(ws)));
        assertThat(service.getWorkspaces(admin, pageable).getContent()).hasSize(1);
        authenticate("ROLE_USER");
        when(workspaces.findByOwnerIdOrMemberUserIdPaginated("admin", pageable)).thenReturn(Page.empty(pageable));
        assertThat(service.getWorkspaces(admin, pageable).getContent()).isEmpty();
    }
}
