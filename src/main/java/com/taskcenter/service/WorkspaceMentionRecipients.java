package com.taskcenter.service;

import com.taskcenter.model.User;
import com.taskcenter.repository.UserRepository;
import com.taskcenter.util.TelegramUtil;
import java.util.List;
import java.util.Set;

/** One workspace-scoped lookup shared by in-app and Telegram comment fanout. */
final class WorkspaceMentionRecipients {
    private WorkspaceMentionRecipients() {}

    static List<User> resolve(UserRepository users, String workspaceId, User actor, String text) {
        if (workspaceId == null || actor == null || actor.getId() == null) return List.of();
        Set<String> names = TelegramUtil.extractMentionedUsernames(text);
        names.remove(actor.getName());
        return names.isEmpty() ? List.of() : users.findWorkspaceMentionRecipients(workspaceId, actor.getId(), names);
    }
}
