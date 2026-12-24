package com.taskcenter.service;

import com.taskcenter.dto.CommentDto;
import com.taskcenter.dto.GitHubPushEventDto;
import com.taskcenter.dto.TaskDto;
import com.taskcenter.dto.WebSocketEvent;
import com.taskcenter.exception.ForbiddenException;
import com.taskcenter.model.BoardColumn;
import com.taskcenter.model.Comment;
import com.taskcenter.model.Task;
import com.taskcenter.model.Workspace;
import com.taskcenter.repository.ColumnRepository;
import com.taskcenter.repository.CommentRepository;
import com.taskcenter.repository.TaskRepository;
import com.taskcenter.repository.WorkspaceRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.List;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
public class WebhookService {

    private static final Logger log = LoggerFactory.getLogger(WebhookService.class);

    private static final String TASK_REGEX = "(?i)(fixes|closes|resolves)\\s+([A-Z0-9]+-\\d+)";
    private static final Pattern PATTERN = Pattern.compile(TASK_REGEX);

    private final TaskRepository taskRepository;
    private final ColumnRepository columnRepository;
    private final CommentRepository commentRepository;
    private final WorkspaceRepository workspaceRepository;
    private final WebSocketNotifier webSocketNotifier;
    private final String webhookSecret;

    public WebhookService(TaskRepository taskRepository,
                          ColumnRepository columnRepository,
                          CommentRepository commentRepository,
                          WorkspaceRepository workspaceRepository,
                          WebSocketNotifier webSocketNotifier,
                          @Value("${github.webhook-secret:}") String webhookSecret) {
        this.taskRepository = taskRepository;
        this.columnRepository = columnRepository;
        this.commentRepository = commentRepository;
        this.workspaceRepository = workspaceRepository;
        this.webSocketNotifier = webSocketNotifier;
        this.webhookSecret = webhookSecret;
    }

    /**
     * GitHub har bir so'rovni X-Hub-Signature-256 = "sha256=" + HMAC-SHA256(secret, body) bilan imzolaydi.
     * Imzo mos kelmasa, so'rov GitHub dan emas — uni rad etamiz.
     */
    public void verifySignature(byte[] rawBody, String signatureHeader) {
        if (webhookSecret == null || webhookSecret.isBlank()) {
            log.warn("GITHUB_WEBHOOK_SECRET sozlanmagan — webhook so'rovi rad etildi");
            throw new ForbiddenException("Webhook sozlanmagan");
        }
        if (signatureHeader == null || !signatureHeader.startsWith("sha256=")) {
            throw new ForbiddenException("Webhook imzosi yo'q");
        }
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(webhookSecret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            String expected = "sha256=" + HexFormat.of().formatHex(mac.doFinal(rawBody));
            if (!MessageDigest.isEqual(expected.getBytes(StandardCharsets.UTF_8),
                    signatureHeader.getBytes(StandardCharsets.UTF_8))) {
                throw new ForbiddenException("Webhook imzosi noto'g'ri");
            }
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("HMAC hisoblab bo'lmadi", e);
        }
    }

    private record TaskReference(String publicId, GitHubPushEventDto.Commit commit) {}

    @Transactional
    public void processGitHubPushEvent(GitHubPushEventDto payload) {
        log.info("GitHub Webhook qabul qilindi. Repository: {}",
            payload.getRepository() != null ? payload.getRepository().getFull_name() : "Noma'lum");

        if (payload.getCommits() == null || payload.getCommits().isEmpty()) return;

        // Keep reference order and the existing per-reference comment behavior. Fetch each
        // distinct task/workspace/Done column in batches before applying mutations.
        List<TaskReference> references = new ArrayList<>();
        LinkedHashSet<String> publicIds = new LinkedHashSet<>();
        for (GitHubPushEventDto.Commit commit : payload.getCommits()) {
            if (commit == null || commit.getMessage() == null) continue;
            Matcher matcher = PATTERN.matcher(commit.getMessage());
            while (matcher.find()) {
                String publicId = matcher.group(2).toUpperCase(Locale.ROOT);
                references.add(new TaskReference(publicId, commit));
                publicIds.add(publicId);
            }
        }
        if (references.isEmpty()) return;

        Map<String, Task> foundTasks = new LinkedHashMap<>();
        for (List<String> batch : chunks(publicIds)) {
            taskRepository.findByPublicIdIn(batch).forEach(task -> foundTasks.put(task.getPublicId(), task));
        }
        LinkedHashSet<String> workspaceIds = new LinkedHashSet<>();
        foundTasks.values().forEach(task -> workspaceIds.add(task.getWorkspaceId()));
        Map<String, Workspace> foundWorkspaces = new LinkedHashMap<>();
        for (List<String> batch : chunks(workspaceIds)) {
            workspaceRepository.findAllById(batch).forEach(workspace -> foundWorkspaces.put(workspace.getId(), workspace));
        }
        Map<String, BoardColumn> doneColumnsByWorkspace = new LinkedHashMap<>();
        for (List<String> batch : chunks(foundWorkspaces.keySet())) {
            columnRepository.findDoneColumnsByWorkspaceIds(batch).forEach(
                    column -> doneColumnsByWorkspace.putIfAbsent(column.getWorkspaceId(), column));
        }
        for (TaskReference reference : references) {
            Task task = foundTasks.get(reference.publicId());
            if (task == null) {
                log.warn("Vazifa topilmadi: {}", reference.publicId());
                continue;
            }
            Workspace workspace = foundWorkspaces.get(task.getWorkspaceId());
            if (workspace != null) {
                processTaskFromCommit(task, workspace, doneColumnsByWorkspace.get(workspace.getId()), reference.commit(), payload.getSender());
            }
        }
    }

    private static List<List<String>> chunks(Collection<String> ids) {
        List<String> keys = new ArrayList<>(ids);
        List<List<String>> batches = new ArrayList<>();
        for (int start = 0; start < keys.size(); start += 200) {
            batches.add(keys.subList(start, Math.min(start + 200, keys.size())));
        }
        return batches;
    }

    private void processTaskFromCommit(Task task, Workspace workspace, BoardColumn doneColumn,
                                       GitHubPushEventDto.Commit commit, GitHubPushEventDto.Sender sender) {
        if (doneColumn != null && !task.getColumnId().equals(doneColumn.getId())) {
            task.setColumnId(doneColumn.getId());
            Task savedTask = taskRepository.save(task);
            log.info("Task {} 'Done' ustuniga o'tkazildi", task.getPublicId());

            // WebSocket orqali frontendga DTO ko'rinishida xabar berish
            WebSocketEvent<TaskDto> event = new WebSocketEvent<>("TASK_UPDATED", workspace.getId(), TaskDto.fromEntity(savedTask));
            webSocketNotifier.notifyWorkspace(workspace.getId(), event);
        }

        // 2. Taskga izoh (Comment) qo'shish
        String authorName = (commit.getAuthor() != null && commit.getAuthor().getName() != null)
                            ? commit.getAuthor().getName()
                            : (sender != null ? sender.getLogin() : "GitHub User");

        String commentText = String.format("🤖 **GitHub Avtomatizatsiyasi:**\nUshbu vazifa `%s` tomonidan hal qilindi.\n\n**Commit:** [%s](%s)",
                authorName,
                commit.getMessage(),
                commit.getUrl());

        Comment comment = Comment.builder()
                .taskId(task.getId())
                .authorId(workspace.getOwnerId())
                .content(commentText)
                .build();
        Comment savedComment = commentRepository.save(comment);

        WebSocketEvent<CommentDto> commentEvent = new WebSocketEvent<>("COMMENT_ADDED", workspace.getId(), CommentDto.fromEntity(savedComment));
        webSocketNotifier.notifyWorkspace(workspace.getId(), commentEvent);
    }
}
