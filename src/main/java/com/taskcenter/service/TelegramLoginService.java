package com.taskcenter.service;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.taskcenter.dto.AuthResponse;
import com.taskcenter.model.User;
import com.taskcenter.security.TelegramProfile;
import com.taskcenter.util.AppTime;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.springframework.http.HttpStatus.*;

@Service
@RequiredArgsConstructor
public class TelegramLoginService {
    private final TelegramAccounts accounts;
    private final AuthService auth;
    private final WorkspaceInvitationService invitations;
    private final org.springframework.transaction.support.TransactionTemplate transactions;
    private final Cache<UUID, Choice> choices = Caffeine.newBuilder().maximumSize(5000)
            .expireAfterWrite(Duration.ofMinutes(5)).build();

    public record Account(String id, String name, Long accountNumber) {}
    private record Choice(long telegramId, List<Account> accounts, Instant expiresAt, boolean fromBrowser, boolean created) {}
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record TelegramLoginResult(String token, String refreshToken, AuthResponse.UserDto user,
                                      UUID flowId, Instant expiresAt, String nextAction, List<Account> accounts,
                                      List<LoginVerificationService.Channel> channels) {}

    public TelegramLoginResult start(TelegramProfile profile) {
        return start(profile, false);
    }

    private TelegramLoginResult start(TelegramProfile profile, boolean legacy) {
        var login = accounts.start(profile);
        if (login.users().size() == 1) {
            User user = login.users().get(0);
            if (login.created()) acceptPending(profile.id(), user);
            return transactions.execute(status -> complete(accounts.owned(profile.id(), user.getId()), login.created(), legacy));
        }
        return choice(profile.id(), login.users(), false, false);
    }

    public TelegramLoginResult browser(TelegramProfile profile) {
        var login = accounts.start(profile);
        return choice(profile.id(), login.users(), true, login.created());
    }

    private TelegramLoginResult choice(long telegramId, List<User> users, boolean fromBrowser, boolean created) {
        UUID flowId = UUID.randomUUID();
        var options = users.stream().map(u -> new Account(u.getId(), u.getName(), u.getAccountNumber())).toList();
        Instant expires = AppTime.instant().plusSeconds(300);
        choices.put(flowId, new Choice(telegramId, options, expires, fromBrowser, created));
        return new TelegramLoginResult(null, null, null, flowId, expires, "SELECT_ACCOUNT", options, null);
    }

    public AuthResponse legacy(TelegramProfile profile) {
        var result = start(profile, true);
        if (result.flowId() != null) {
            choices.invalidate(result.flowId());
            throw new ResponseStatusException(CONFLICT, "Akkauntni /api/v2/auth/telegram/mini-app orqali tanlang");
        }
        return new AuthResponse(result.token(), result.refreshToken(), result.user());
    }

    public List<Account> options(UUID flowId) {
        Choice choice = flowId == null ? null : choices.getIfPresent(flowId);
        if (choice == null || !choice.fromBrowser() || !choice.expiresAt().isAfter(AppTime.instant())) {
            throw new ResponseStatusException(UNAUTHORIZED, "Akkaunt tanlovi yaroqsiz");
        }
        return choice.accounts();
    }

    @Transactional
    public AuthResponse select(UUID flowId, String userId, UUID browserFlow) {
        return selectAccount(flowId, userId, browserFlow, true).session();
    }

    @Transactional
    public AuthService.LoginResult selectLogin(UUID flowId, String userId, UUID browserFlow) {
        return selectAccount(flowId, userId, browserFlow, false);
    }

    private AuthService.LoginResult selectAccount(UUID flowId, String userId, UUID browserFlow, boolean legacy) {
        Choice choice = choices.getIfPresent(flowId);
        if (choice == null || !choice.expiresAt().isAfter(AppTime.instant())
                || (choice.fromBrowser() && !flowId.equals(browserFlow))
                || choice.accounts().stream().noneMatch(a -> a.id().equals(userId))
                || !choices.asMap().remove(flowId, choice)) {
            throw new ResponseStatusException(UNAUTHORIZED, "Akkaunt tanlovi yaroqsiz");
        }
        return auth.telegramLogin(accounts.owned(choice.telegramId(), userId), choice.created(), legacy);
    }

    @Transactional
    public AuthResponse add(TelegramProfile profile, String currentId) {
        return auth.telegramLogin(accounts.add(profile, currentId), true, false).session();
    }

    private TelegramLoginResult complete(User user, boolean created, boolean legacy) {
        var result = auth.telegramLogin(user, created, legacy);
        if (result.session() == null) {
            return new TelegramLoginResult(null, null, null, result.flowId(),
                    result.expiresAt().toInstant(AppTime.STORAGE_ZONE), result.nextAction(), null, result.channels());
        }
        AuthResponse response = result.session();
        return new TelegramLoginResult(response.getToken(), response.getRefreshToken(), response.getUser(),
                null, null, null, null, null);
    }

    private void acceptPending(long chatId, User user) {
        String token = invitations.getPendingChatInvite(chatId);
        if (token == null) return;
        try {
            invitations.acceptInvitation(token, user);
            invitations.removePendingChatInvite(chatId);
        } catch (RuntimeException ignored) {
            // Preserve the pending invitation for explicit retry without failing a verified login.
        }
    }
}
