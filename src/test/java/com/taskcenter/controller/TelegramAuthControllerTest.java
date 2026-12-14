package com.taskcenter.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.taskcenter.dto.AuthResponse;
import com.taskcenter.security.TelegramInitDataValidator;
import com.taskcenter.security.TelegramProfile;
import com.taskcenter.service.TelegramLoginService;
import com.taskcenter.service.WorkspaceInvitationService;
import org.junit.jupiter.api.Test;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class TelegramAuthControllerTest {
    private final TelegramInitDataValidator validator = mock(TelegramInitDataValidator.class);
    private final TelegramLoginService login = mock(TelegramLoginService.class);
    private final WorkspaceInvitationService invitations = mock(WorkspaceInvitationService.class);
    private final TelegramAuthController controller =
            new TelegramAuthController(validator, new ObjectMapper(), login, invitations);

    @Test
    void legacyAndCanonicalUseVerifiedIdentity() throws Exception {
        when(validator.validate("proof")).thenReturn(Optional.of(Map.of("user", "{\"id\":123}")));
        var profile = new TelegramProfile(123, null, null, null);
        when(login.legacy(profile)).thenReturn(new AuthResponse("access", "refresh", null));
        var request = new TelegramAuthController.TelegramAuthRequest("proof");
        assertThat(controller.telegramLogin(request).getBody().getData().getToken()).isEqualTo("access");
        assertThat(controller.telegramLoginLegacy(request).getBody().getData().getRefreshToken()).isEqualTo("refresh");
    }

    @Test
    void invalidProofDoesNotReachLogin() {
        assertThatThrownBy(() -> controller.telegramLogin(new TelegramAuthController.TelegramAuthRequest("invalid")))
                .hasMessageContaining("Invalid or expired initData");
        verifyNoInteractions(login);
    }

    @Test
    void pendingInviteUsesVerifiedIdentity() throws Exception {
        when(validator.validate("proof")).thenReturn(Optional.of(Map.of("user", "{\"id\":123}")));
        when(invitations.registerPendingTelegramChatInvite(123L, "invite")).thenReturn("bot-link");
        assertThat(controller.createPendingInvite(new TelegramAuthController.TelegramPendingInviteRequest("proof", "invite"))
                .getBody().getData().botLink()).isEqualTo("bot-link");
    }
}
