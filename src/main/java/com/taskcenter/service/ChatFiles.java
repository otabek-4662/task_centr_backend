package com.taskcenter.service;

import com.taskcenter.dto.FileUploadResponse;
import com.taskcenter.exception.BadRequestException;
import com.taskcenter.exception.ResourceNotFoundException;
import com.taskcenter.model.ChatMessage;
import com.taskcenter.model.MessageAttachment;
import com.taskcenter.service.storage.FileStorageService;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Map;
import java.util.List;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class ChatFiles {
    private static final String PREFIX = "/api/files/chat-attachments/";
    private final JdbcTemplate db;
    private final FileStorageService storage;
    @org.springframework.beans.factory.annotation.Autowired(required=false) private ChatAbuseLimits abuse;

    @Transactional
    public FileUploadResponse upload(MultipartFile file, String owner) {
        if(abuse!=null) abuse.check(owner,ChatAbuseLimits.Kind.UPLOAD);
        String name = file.getOriginalFilename();
        if (file.getContentType() != null && file.getContentType().length() > 100) throw invalid();
        if (name == null || name.isBlank() || name.length() > 180 || name.matches("(?s).*[\\\\/\\p{Cntrl}?#%].*")
                || name.toLowerCase(java.util.Locale.ROOT).endsWith(".svg")) throw invalid();
        var saved = storage.storeFileWithThumbnail(file, "chat-attachments");
        if (!saved.getFileUrl().startsWith(PREFIX)) throw invalid();
        db.update("""
                INSERT INTO chat_uploads(file_url, thumbnail_url, owner_id, file_type, file_size)
                VALUES (?,?,?,?,?)
                """, saved.getFileUrl(), saved.getThumbnailUrl(), owner, saved.getFileType(), file.getSize());
        return saved;
    }

    Set<MessageAttachment> claim(String owner, ChatMessage message, List<FileUploadResponse> inputs) {
        // Validate the whole request before any write. Duplicate URLs are invalid
        // (a single upload can be attached once). Chunking preserves legacy list
        // sizes while bounding the SQL IN parameter count.
        Set<String> unique = new HashSet<>();
        for (var input : inputs) {
            if (input == null || input.getFileUrl() == null || !unique.add(input.getFileUrl())) throw invalid();
        }
        List<String> urls = new ArrayList<>(unique);
        urls.sort(String::compareTo);
        Set<MessageAttachment> result = new HashSet<>();
        var named = new NamedParameterJdbcTemplate(db);
        // The public ChatService send methods own the transaction: if any row
        // is absent, foreign or already claimed, throwing rolls back all chunks.
        for (int offset = 0; offset < urls.size(); offset += 100) {
            var batch = urls.subList(offset, Math.min(offset + 100, urls.size()));
            var params = Map.of("urls", batch, "owner", owner);
            int changed = named.update("""
                    UPDATE chat_uploads SET claimed=true
                    WHERE file_url IN (:urls) AND owner_id=:owner AND claimed=false
                    """, params);
            if (changed != batch.size()) throw invalid();
            var rows = named.query("""
                    SELECT file_url, thumbnail_url, file_type, file_size FROM chat_uploads
                    WHERE file_url IN (:urls) AND owner_id=:owner AND claimed=true
                    """, params, (rs, row) -> MessageAttachment.builder().message(message)
                    .fileUrl(rs.getString(1)).thumbnailUrl(rs.getString(2))
                    .fileType(rs.getString(3)).fileSize(rs.getLong(4)).build());
            if (rows.size() != batch.size()) throw invalid();
            result.addAll(rows);
        }
        return result;
    }

    public void requireRead(String fileName, String userId) {
        String url = PREFIX + fileName;
        // An unattached upload belongs only to its uploader. A deleted message grants no access.
        Boolean allowed = new NamedParameterJdbcTemplate(db).queryForObject("""
                SELECT EXISTS (
                  SELECT 1 FROM chat_uploads u
                  LEFT JOIN message_attachments a ON a.file_url=u.file_url AND a.deleted_at IS NULL
                  LEFT JOIN chat_messages m ON m.id=a.message_id AND m.deleted_at IS NULL
                  WHERE (u.file_url=:url OR u.thumbnail_url=:url) AND (
                    (u.claimed=false AND u.owner_id=:actor) OR
                    (u.claimed=true AND m.sender_id=u.owner_id AND (
                      m.type='PUBLIC' OR (m.type='DIRECT' AND (m.sender_id=:actor OR m.recipient_id=:actor) AND NOT EXISTS (SELECT 1 FROM chat_hidden_messages h WHERE h.message_id=m.id AND h.user_id=:actor))
                      OR (m.type='WORKSPACE' AND EXISTS (SELECT 1 FROM workspaces w WHERE w.id=m.room_id AND w.deleted_at IS NULL
                        AND (w.owner_id=:actor OR EXISTS (SELECT 1 FROM workspace_members wm WHERE wm.workspace_id=w.id AND wm.user_id=:actor))))
                      OR (m.type='GROUP' AND EXISTS (SELECT 1 FROM chat_groups g JOIN chat_group_members gm ON gm.group_id=g.id
                        WHERE g.id=m.room_id AND gm.user_id=:actor AND gm.state='ACTIVE'
                        AND (gm.role='OWNER' OR g.full_history OR m.created_at>=gm.joined_at)))
                    )))
                )
                """, Map.of("url",url,"actor",userId), Boolean.class);
        if (!Boolean.TRUE.equals(allowed)) throw new ResourceNotFoundException("Fayl topilmadi");
    }

    private static BadRequestException invalid() {
        return new BadRequestException("Chat fayli yaroqsiz yoki avval biriktirilgan");
    }
}
