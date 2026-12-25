package com.taskcenter.service;

import com.taskcenter.dto.FileUploadResponse;
import com.taskcenter.exception.*;
import com.taskcenter.model.ChatMessage;
import com.taskcenter.model.ChatMessageType;
import com.taskcenter.repository.ChatMessageRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.List;
import java.util.HexFormat;

@Service @RequiredArgsConstructor
public class ChatSendIdempotency {
    private final JdbcTemplate db;
    private final ChatMessageRepository messages;

    /** Called inside the sending transaction; lock precedes room lock and upload claims. */
    ChatMessage previous(String actor,String key,String fingerprint) {
        if(key==null) return null;
        messages.flush();
        lockAccount(db,actor);
        var existing=db.query("SELECT id,client_payload_hash,deleted_at FROM chat_messages WHERE sender_id=? AND client_message_id=?",
            (rs,i)->new Previous(rs.getString(1),rs.getString(2),rs.getTimestamp(3)!=null),actor,key);
        if(existing.isEmpty()) return null;
        var row=existing.get(0);
        if(!fingerprint.equals(row.hash)) throw new ConflictException("MESSAGE_RETRY_MISMATCH","Xabar identifikatori boshqa xabarga tegishli");
        if(row.deleted) throw gone();
        return messages.findById(row.id).orElseThrow(ChatSendIdempotency::gone);
    }
    static void lockAccount(JdbcTemplate db,String actor) {
        // PostgreSQL FOR UPDATE conflicts with FK KEY SHARE (e.g. another sender's notification to this account).
        // NO KEY UPDATE serializes ownership/account changes and keyed sends without blocking those FK checks.
        boolean found=Boolean.TRUE.equals(db.execute((org.springframework.jdbc.core.ConnectionCallback<Boolean>) connection->{
            String lock=connection.getMetaData().getDatabaseProductName().equals("PostgreSQL")?" FOR NO KEY UPDATE":" FOR UPDATE";
            try(var st=connection.prepareStatement("SELECT id FROM users WHERE id=? AND deleted_at IS NULL AND blocked=false"+lock)){
                st.setString(1,actor);try(var rs=st.executeQuery()){return rs.next();}
            }
        }));
        if(!found) throw new ForbiddenException("Akkaunt faol emas");
    }
    record Previous(String id,String hash,boolean deleted) {}
    private static ConflictException gone(){return new ConflictException("MESSAGE_RETRY_GONE","Xabar mavjud emas");}
    static String validateAndFingerprint(ChatMessageType type,String scope,String content,String reply,List<FileUploadResponse> files,String key) {
        if(content!=null&&content.length()>2000) throw new BadRequestException("Xabar matni 2000 belgidan oshmasligi kerak");
        if(files!=null&&files.size()>100) throw new BadRequestException("Fayllar soni 100 tadan ortiq");
        if(key==null) return null;
        if(!key.matches("[A-Za-z0-9_-]{1,80}")) throw new BadRequestException("Xabar identifikatori yaroqsiz");
        return fingerprint(type,scope,content,reply,files);
    }
    static String fingerprint(ChatMessageType type,String scope,String content,String reply,List<FileUploadResponse> files) {
        try {
            var md=MessageDigest.getInstance("SHA-256");
            add(md,type.name());add(md,scope);add(md,content==null?"":content.trim());add(md,reply==null||reply.isBlank()?"":reply);
            if(files!=null) for(var f:files) {
                if(f==null||f.getFileUrl()==null) throw new BadRequestException("Chat fayli yaroqsiz");
                add(md,f.getFileUrl()); // only URL identifies server-owned upload; metadata is authoritative in DB
            }
            return HexFormat.of().formatHex(md.digest());
        } catch(java.security.NoSuchAlgorithmException impossible) {throw new IllegalStateException(impossible);}
    }
    private static void add(MessageDigest md,String value) {
        byte[] bytes=value.getBytes(StandardCharsets.UTF_8);
        int n=bytes.length;
        md.update(new byte[]{(byte)(n>>>24),(byte)(n>>>16),(byte)(n>>>8),(byte)n});md.update(bytes);
    }
}
