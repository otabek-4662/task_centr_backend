package com.taskcenter.service;

import com.taskcenter.exception.ConflictException;
import com.taskcenter.model.User;
import com.taskcenter.model.PlatformSetting.Key;
import com.taskcenter.repository.UserRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.server.ResponseStatusException;

import java.util.Optional;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class TelegramAccountsUnlinkTest {
    @Mock UserRepository users;
    @Mock JdbcTemplate db;
    @Mock EntityManager em;
    @Mock PlatformControlService controls;
    @InjectMocks TelegramAccounts service;

    private User linked(boolean credential, boolean twoFactor) {
        User user = User.builder().id("account").name("name").telegramChatId(42L)
                .telegramLinkToken("token").authCredentialsConfigured(credential)
                .password(credential ? "validHash" : null).authTwoFactorEnabled(twoFactor).build();
        when(users.findForSecurityChange("account")).thenReturn(Optional.of(user));
        return user;
    }

    private void gmail(boolean verified) {
        when(db.queryForObject(contains("channel='GMAIL'"), eq(Boolean.class), eq("account")))
                .thenReturn(verified);
    }

    @Test
    void telegramOnlyAccountCannotUnlinkItsLastLoginMethod() {
        User user = linked(false, false);
        gmail(false);
        assertThatThrownBy(() -> service.unlink("account", null)).isInstanceOf(ConflictException.class);
        assertThat(user.getTelegramChatId()).isEqualTo(42L);
        assertThat(user.getTelegramLinkToken()).isEqualTo("token");
        verify(em).refresh(user, LockModeType.PESSIMISTIC_WRITE);
        verify(users, never()).flush();
    }

    @Test
    void sameGuardProtectsBotUnlink() {
        User user = linked(false, false);
        gmail(false);
        assertThatThrownBy(() -> service.unlink("account", 42L)).isInstanceOf(ConflictException.class);
        assertThat(user.getTelegramChatId()).isEqualTo(42L);
        verify(users, never()).flush();
    }

    @Test
    void verifiedAvailableGmailAllowsUnlinkEvenWithoutPassword() {
        User user = linked(false, false);
        gmail(true);
        when(controls.enabled(Key.EMAIL)).thenReturn(true);
        service.unlink("account", null);
        assertThat(user.getTelegramChatId()).isNull();
        assertThat(user.getTelegramLinkToken()).isNull();
        verify(users).flush();
    }

    @Test
    void twoFactorStillRequiresAnAvailableVerifiedAlternateChannel() {
        User user = linked(true, true);
        gmail(false);
        assertThatThrownBy(() -> service.unlink("account", null)).isInstanceOf(ConflictException.class);
        assertThat(user.getTelegramChatId()).isEqualTo(42L);
    }

    @Test
    void disabledGmailIsNotAnUsableAlternativeForTelegramOnlyAccount() {
        User user = linked(false, false);
        gmail(true);
        assertThatThrownBy(() -> service.unlink("account", 42L)).isInstanceOf(ConflictException.class);
        assertThat(user.getTelegramChatId()).isEqualTo(42L);
    }

    @Test
    void existingPasswordAccountCanUnlinkAndUseChannelLinkRecovery() {
        User user = linked(true, false);
        gmail(false);
        when(controls.enabled(Key.EMAIL)).thenReturn(false);
        when(controls.enabled(Key.TELEGRAM)).thenReturn(true);
        service.unlink("account", null);
        assertThat(user.getTelegramChatId()).isNull();
    }

    @Test
    void passwordRecoveryCannotRelinkWhenBothChannelFeaturesAreDisabled() {
        User user = linked(true, false);
        gmail(false);
        assertThatThrownBy(() -> service.unlink("account", null)).isInstanceOf(ConflictException.class);
        assertThat(user.getTelegramChatId()).isEqualTo(42L);
    }

    @Test
    void legacyTelegramPlaceholderPasswordDoesNotProveUsableCredentials() {
        User user = linked(true, false);
        user.setAuthCredentialsConfigured(null);
        gmail(false);
        assertThatThrownBy(() -> service.unlink("account", 42L)).isInstanceOf(ConflictException.class);
        assertThat(user.getTelegramChatId()).isEqualTo(42L);
    }

    @Test
    void passwordCannotRecoverDeviceProofWithDisabledVerifiedGmailRemaining() {
        User user = linked(true, false);
        gmail(true);
        assertThatThrownBy(() -> service.unlink("account", 42L)).isInstanceOf(ConflictException.class);
        assertThat(user.getTelegramChatId()).isEqualTo(42L);
    }

    @Test
    void wrongChatCannotUnlink() {
        User user = linked(false, false);
        assertThatThrownBy(() -> service.unlink("account", 55L)).isInstanceOf(ResponseStatusException.class);
        assertThat(user.getTelegramChatId()).isEqualTo(42L);
        verifyNoInteractions(db);
    }

    @Test
    void restUnlinkWithoutTelegramRemainsIdempotent() {
        User user = linked(false, false);
        user.setTelegramChatId(null);
        service.unlink("account", null);
        assertThat(user.getTelegramLinkToken()).isNull();
        verifyNoInteractions(db);
    }
}
