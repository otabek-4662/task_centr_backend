package com.taskcenter.service;

import com.taskcenter.dto.NotificationDto;
import com.taskcenter.model.*;
import com.taskcenter.repository.NotificationRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.*;
import java.util.regex.Pattern;

@Service @RequiredArgsConstructor
public class ChatRoomNotificationService {
    private final NamedParameterJdbcTemplate db;
    private final NotificationRepository notifications;
    private final SimpMessagingTemplate broker;
    private static final Pattern MENTION=Pattern.compile("(?<![\\p{L}\\p{N}_])@([\\p{L}\\p{N}_][\\p{L}\\p{N}_.-]{0,63})");
    public static Set<String> mentions(String text) {
        if(text==null||text.isBlank()) return Set.of();
        var names=new HashSet<String>();var matcher=MENTION.matcher(text);
        while(matcher.find()) names.add(matcher.group(1).toLowerCase(Locale.ROOT));
        return names;
    }
    @Transactional
    public void notifyMessage(ChatMessageType kind,String scope,String actor,String content) {
        String membership=switch(kind) {
            case GROUP -> "EXISTS(SELECT 1 FROM chat_group_members gm WHERE gm.group_id=:scope AND gm.user_id=u.id AND gm.state='ACTIVE')";
            case WORKSPACE -> "EXISTS(SELECT 1 FROM workspaces w WHERE w.id=:scope AND w.deleted_at IS NULL AND (w.owner_id=u.id OR EXISTS(SELECT 1 FROM workspace_members wm WHERE wm.workspace_id=w.id AND wm.user_id=u.id)))";
            case PUBLIC -> "TRUE";
            default -> throw new IllegalArgumentException("Room notifications only");
        };
        String defaultMode=switch(kind){case GROUP->"MENTIONS";case PUBLIC->"MUTED";default->"ALL";};
        String title=switch(kind){case GROUP->"Yangi guruh xabari";case WORKSPACE->"Yangi jamoa xabari";default->"Umumiy xabar";};
        String sql="""
            SELECT u.id FROM users u LEFT JOIN chat_room_states st ON st.user_id=u.id AND st.kind=:kind AND st.scope_key=:scope
            WHERE u.id>:after AND u.id<>:actor AND u.deleted_at IS NULL AND u.blocked=false
              AND NOT EXISTS (SELECT 1 FROM chat_blocks b WHERE
                  (b.blocker_id=:actor AND b.blocked_id=u.id) OR (b.blocker_id=u.id AND b.blocked_id=:actor))
              AND (COALESCE(st.notification_mode,:defaultMode)='ALL' OR
                   (COALESCE(st.notification_mode,:defaultMode)='MENTIONS' AND LOWER(u.name) IN (:names)))
              AND
            """+membership+" ORDER BY u.id LIMIT 200";
        Set<String> names=mentions(content);if(names.isEmpty())names=Set.of("");
        String after="";
        while(true) {
            var ids=db.queryForList(sql,Map.of("after",after,"actor",actor,"scope",scope,"kind",kind.name(),"defaultMode",defaultMode,"names",names),String.class);
            if(ids.isEmpty()) return;
            var rows=ids.stream().map(id->Notification.builder().userId(id).title(title).message("Muloqotda yangi xabar bor")
                    .type("NEW_"+kind.name()+"_MESSAGE").referenceId(scope).build()).toList();
            var saved=notifications.saveAll(rows);
            var payloads=saved.stream().map(n->Map.entry(n.getUserId(),NotificationDto.builder().id(n.getId()).title(n.getTitle())
                    .message(n.getMessage()).type(n.getType()).referenceId(n.getReferenceId()).createdAt(n.getCreatedAt()).build())).toList();
            AfterCommit.publish(()->payloads.forEach(p->broker.convertAndSendToUser(p.getKey(),"/queue/notifications",p.getValue())));
            if(ids.size()<200) return;
            after=ids.get(ids.size()-1);
        }
    }
}
