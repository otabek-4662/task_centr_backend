package com.taskcenter.service;

import com.taskcenter.exception.BadRequestException;
import com.taskcenter.model.ChatMessageType;
import com.taskcenter.model.ChatRoomState;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.LocalDateTime;
import java.util.*;

@Service @RequiredArgsConstructor
public class ChatConversationListService {
    private final NamedParameterJdbcTemplate db;
    public record Row(ChatMessageType kind,String key,String title,String lastMessageId,String lastPreview,String lastSenderId,
                      LocalDateTime lastMessageAt,boolean pinned,boolean archived,ChatRoomState.NotificationMode notificationMode,long unread) {}
    public record Result(List<Row> items,boolean hasMore,int nextOffset) {}
    // One bounded roundtrip; latest message and unread counts use explicit scope predicates.
    // Never fetch group or workspace metadata unless membership is current.
    private static final String QUERY="""
        SELECT * FROM (
          SELECT s.kind,s.scope_key,s.title,s.fallback_time,lm.id AS last_id,lm.created_at AS last_at,lm.sender_id AS last_sender,
                 CASE WHEN lm.id IS NULL THEN NULL
                      WHEN s.kind IN ('GROUP','WORKSPACE','PUBLIC') AND EXISTS
                        (SELECT 1 FROM chat_blocks b WHERE b.blocker_id=:actor AND b.blocked_id=lm.sender_id) THEN 'Bloklangan xabar'
                      WHEN lm.content='' THEN 'Fayl' ELSE SUBSTRING(lm.content,1,120) END AS preview,
                 COALESCE(st.pinned,false) AS pinned,COALESCE(st.archived,false) AS archived,
                 COALESCE(st.notification_mode,CASE WHEN s.kind='PUBLIC' THEN 'MUTED' WHEN s.kind='GROUP' THEN 'MENTIONS' ELSE 'ALL' END) AS notification_mode,
                 (SELECT COUNT(*) FROM chat_messages n WHERE n.deleted_at IS NULL AND n.type=s.kind AND n.sender_id<>:actor AND NOT EXISTS (SELECT 1 FROM chat_hidden_messages h WHERE h.message_id=n.id AND h.user_id=:actor)
                     AND n.created_at>=s.can_read_from
                     AND (s.kind='PUBLIC' OR (s.kind='DIRECT' AND n.sender_id=s.scope_key AND n.recipient_id=:actor)
                          OR (s.kind IN ('GROUP','WORKSPACE') AND n.room_id=s.scope_key))
                     AND ((s.kind='DIRECT' AND NOT EXISTS(SELECT 1 FROM message_read_status rr WHERE rr.message_id=n.id AND rr.user_id=:actor))
                          OR (s.kind<>'DIRECT' AND n.created_at>=s.unread_from AND
                             (st.last_read_at IS NULL OR n.created_at>st.last_read_at OR (n.created_at=st.last_read_at AND n.id>st.last_read_id))))) AS unread
            FROM (
              SELECT 'PUBLIC' AS kind,'global' AS scope_key,'Umumiy xona' AS title,'Umumiy xona' AS search_login,
                     TIMESTAMP '1900-01-01 00:00:00' AS can_read_from,created_at AS unread_from,created_at AS fallback_time
                FROM users WHERE id=:actor AND deleted_at IS NULL
              UNION ALL
              SELECT 'DIRECT',p.peer_id,COALESCE(u.full_name,u.name,'O‘chirilgan foydalanuvchi'),COALESCE(u.name,''),
                     TIMESTAMP '1900-01-01 00:00:00',a.created_at,a.created_at
                FROM (SELECT CASE WHEN sender_id=:actor THEN recipient_id ELSE sender_id END AS peer_id
                      FROM chat_messages cm WHERE type='DIRECT' AND deleted_at IS NULL AND (sender_id=:actor OR recipient_id=:actor) AND NOT EXISTS (SELECT 1 FROM chat_hidden_messages h WHERE h.message_id=cm.id AND h.user_id=:actor)
                      UNION SELECT contact_user_id FROM user_contacts WHERE user_id=:actor) p
                LEFT JOIN users u ON u.id=p.peer_id AND u.deleted_at IS NULL
                CROSS JOIN users a
                WHERE a.id=:actor AND a.deleted_at IS NULL AND p.peer_id IS NOT NULL AND p.peer_id<>:actor
              UNION ALL
              SELECT 'WORKSPACE',w.id,w.title,w.title,TIMESTAMP '1900-01-01 00:00:00',w.created_at,w.created_at
                FROM workspaces w WHERE w.deleted_at IS NULL AND (w.owner_id=:actor OR EXISTS
                     (SELECT 1 FROM workspace_members wm WHERE wm.workspace_id=w.id AND wm.user_id=:actor))
              UNION ALL
              SELECT 'GROUP',g.id,g.title,g.title,CASE WHEN gm.role='OWNER' OR g.full_history THEN TIMESTAMP '1900-01-01 00:00:00' ELSE gm.joined_at END,
                     gm.joined_at,gm.joined_at FROM chat_groups g JOIN chat_group_members gm ON gm.group_id=g.id
                WHERE gm.user_id=:actor AND gm.state='ACTIVE'
            ) s LEFT JOIN chat_room_states st ON st.user_id=:actor AND st.kind=s.kind AND st.scope_key=s.scope_key
            LEFT JOIN chat_messages lm ON lm.id=(
              SELECT m.id FROM chat_messages m WHERE m.deleted_at IS NULL AND m.type=s.kind AND m.created_at>=s.can_read_from AND NOT EXISTS (SELECT 1 FROM chat_hidden_messages h WHERE h.message_id=m.id AND h.user_id=:actor)
                  AND (s.kind='PUBLIC' OR (s.kind='DIRECT' AND ((m.sender_id=:actor AND m.recipient_id=s.scope_key)
                              OR (m.sender_id=s.scope_key AND m.recipient_id=:actor)))
                       OR (s.kind IN ('GROUP','WORKSPACE') AND m.room_id=s.scope_key))
                ORDER BY m.created_at DESC,m.id DESC LIMIT 1)
            WHERE (:kind='ALL' OR s.kind=:kind) AND COALESCE(st.archived,false)=:archive
              AND (LOWER(s.title) LIKE :pattern ESCAPE '!' OR LOWER(s.search_login) LIKE :pattern ESCAPE '!')
        ) chat_rows WHERE (:unreadOnly=false OR unread>0)
        ORDER BY pinned DESC,COALESCE(last_at,fallback_time) DESC NULLS LAST,kind,scope_key LIMIT :limit OFFSET :offset
        """;

    @Transactional(readOnly=true)
    public Result list(String actor,String kind,boolean archive,boolean unreadOnly,int offset,int size) {
        return list(actor,kind,archive,unreadOnly,offset,size,"");
    }
    @Transactional(readOnly=true)
    public Result list(String actor,String kind,boolean archive,boolean unreadOnly,int offset,int size,String query) {
        if (query==null||query.length()>80) throw new BadRequestException("Qidiruv matni yaroqsiz");
        String term=query.strip().toLowerCase(Locale.ROOT);if(term.startsWith("@")) term=term.substring(1);
        String pattern="%"+term.replace("!","!!").replace("%","!%").replace("_","!_")+"%";
        if (!Set.of("ALL","DIRECT","PUBLIC","GROUP","WORKSPACE").contains(kind)||offset<0||size<1||size>100)
            throw new BadRequestException("Chat filtri yaroqsiz");
        var rows=db.query(QUERY,Map.of("actor",actor,"kind",kind,"archive",archive,"unreadOnly",unreadOnly,"limit",size+1,"offset",offset,"pattern",pattern),
                (rs,n)->new Row(ChatMessageType.valueOf(rs.getString("kind")),rs.getString("scope_key"),rs.getString("title"),
                        rs.getString("last_id"),rs.getString("preview"),rs.getString("last_sender"),rs.getObject("last_at",LocalDateTime.class),
                        rs.getBoolean("pinned"),rs.getBoolean("archived"),ChatRoomState.NotificationMode.valueOf(rs.getString("notification_mode")),rs.getLong("unread")));
        boolean more=rows.size()>size;var items=List.copyOf(rows.subList(0,Math.min(size,rows.size())));
        return new Result(items,more,offset+items.size());
    }
}
