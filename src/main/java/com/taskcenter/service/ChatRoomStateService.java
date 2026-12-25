package com.taskcenter.service;
import com.taskcenter.exception.*;
import com.taskcenter.model.*;
import com.taskcenter.repository.*;
import jakarta.validation.constraints.NotNull;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.data.domain.*;
import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

@Service @RequiredArgsConstructor
public class ChatRoomStateService {
    public static final String GLOBAL="global";
    private final ChatRoomStateRepository states;
    private final ChatRoomService rooms;
    private final ChatMessageRepository messages;
    private final MessageReadStatusRepository receipts;
    private final UserRepository users;
    @org.springframework.beans.factory.annotation.Autowired(required=false) private org.springframework.messaging.simp.SimpMessagingTemplate broker;
    public record Preferences(boolean pinned,boolean archived,@NotNull ChatRoomState.NotificationMode notificationMode) {}
    public record State(Preferences preferences,String lastReadId,LocalDateTime lastReadAt) {}
    public record Reader(String id,String name,String fullName) {}

    @Transactional(readOnly=true)
    public State get(ChatMessageType kind,String key,String actor) {
        authorize(kind,key,actor);
        return states.findByUserIdAndKindAndScopeKey(actor,kind,key).map(ChatRoomStateService::view).orElseGet(()->empty(kind));
    }
    @Transactional
    public State preferences(ChatMessageType kind,String key,String actor,Preferences preferences) {
        authorizeMutation(kind,key,actor);
        if (preferences==null||preferences.notificationMode()==null) throw new BadRequestException("Chat sozlamasi yaroqsiz");
        var state=lock(kind,key,actor);
        state.setPinned(preferences.pinned());state.setArchived(preferences.archived());state.setNotificationMode(preferences.notificationMode());
        return view(state);
    }
    @Transactional
    public State markRead(ChatMessageType kind,String key,String actor,String messageId) {
        var access=authorizeMutation(kind,key,actor);
        var m=visible(kind,key,actor,messageId,access);
        var s=lock(kind,key,actor);
        if (s.getLastReadAt()==null || m.getCreatedAt().isAfter(s.getLastReadAt()) ||
             (m.getCreatedAt().equals(s.getLastReadAt())&&m.getId().compareTo(s.getLastReadId())>0)) {
            s.setLastReadAt(m.getCreatedAt());s.setLastReadId(m.getId());
        }
        if (kind==ChatMessageType.DIRECT && !m.getSenderId().equals(actor)) {
            int count=receipts.markDirectThrough(actor,key,m.getCreatedAt(),messageId);
            if(count>0&&broker!=null) {
                var payload=Map.of("readBy",actor,"messageId",messageId,"createdAt",m.getCreatedAt());
                AfterCommit.publish(()->broker.convertAndSendToUser(key,"/queue/chat-events",com.taskcenter.dto.ChatEvent.of("DIRECT_READ_THROUGH",payload)));
            }
        }
        return view(s);
    }
    @Transactional(readOnly=true)
    public Page<Reader> readers(ChatMessageType kind,String key,String actor,String messageId,Pageable page) {
        var access=authorize(kind,key,actor);var m=visible(kind,key,actor,messageId,access);
        if (!actor.equals(m.getSenderId())||kind==ChatMessageType.PUBLIC) throw denied();
        var p=PageRequest.of(page.getPageNumber(),Math.min(page.getPageSize(),100));
        Page<String> ids;
        if (kind==ChatMessageType.DIRECT) {
            var exists=receipts.existsByMessageIdAndUserId(messageId,m.getRecipientId());
            ids=new PageImpl<>(exists&&p.getPageNumber()==0?List.of(m.getRecipientId()):List.of(),p,exists?1:0);
        } else ids=states.readerIds(kind,key,actor,m.getCreatedAt(),m.getId(),p);
        var names=ids.isEmpty()?Map.<String,User>of():users.findByIdIn(new HashSet<>(ids.getContent())).stream().collect(Collectors.toMap(User::getId,u->u));
        return ids.map(id->{var user=names.get(id);return new Reader(id,user==null?User.DELETED_NAME:user.getName(),user==null?User.DELETED_NAME:user.getFullName());});
    }

    ChatRoomService.MemberAccess authorizeMutation(ChatMessageType kind,String key,String actor) {
        if(kind==ChatMessageType.GROUP) return rooms.lockGroupMember(key,actor);
        if(kind==ChatMessageType.WORKSPACE) return rooms.lockWorkspaceMember(key,actor);
        return authorize(kind,key,actor);
    }
    ChatRoomService.MemberAccess authorize(ChatMessageType kind,String key,String actor) {
        if (kind==ChatMessageType.GROUP) return rooms.requireGroupMember(key,actor);
        if (kind==ChatMessageType.WORKSPACE) return rooms.requireWorkspaceMember(key,actor);
        if (kind==ChatMessageType.PUBLIC && GLOBAL.equals(key)) return null;
        if (kind==ChatMessageType.DIRECT && !actor.equals(key) && (users.findById(key).isPresent()||messages.existsDirectPair(actor,key))) return null;
        throw denied();
    }
    ChatMessage visible(ChatMessageType kind,String key,String actor,String id,ChatRoomService.MemberAccess access) {
        var m=messages.findById(id).orElseThrow(ChatRoomStateService::denied);
        if (m.getType()!=kind) throw denied();
        if (kind==ChatMessageType.GROUP || kind==ChatMessageType.WORKSPACE) {
            if (!key.equals(m.getRoomId()) || (access.historyFrom()!=null&&m.getCreatedAt().isBefore(access.historyFrom()))) throw denied();
        } else if (kind==ChatMessageType.DIRECT &&
            !((actor.equals(m.getSenderId())&&key.equals(m.getRecipientId()))||(key.equals(m.getSenderId())&&actor.equals(m.getRecipientId())))) throw denied();
        return m;
    }
    private ChatRoomState lock(ChatMessageType kind,String key,String actor) {
        states.ensure(UUID.randomUUID().toString(),actor,kind.name(),key,defaultMode(kind).name());
        return states.lock(actor,kind,key).orElseThrow();
    }
    private static State view(ChatRoomState s) {
        return new State(new Preferences(s.isPinned(),s.isArchived(),s.getNotificationMode()),s.getLastReadId(),s.getLastReadAt());
    }
    private static State empty(ChatMessageType kind) {return new State(new Preferences(false,false,defaultMode(kind)),null,null);}
    private static ChatRoomState.NotificationMode defaultMode(ChatMessageType type) {
        return switch(type) {case PUBLIC -> ChatRoomState.NotificationMode.MUTED;case GROUP -> ChatRoomState.NotificationMode.MENTIONS;default -> ChatRoomState.NotificationMode.ALL;};
    }
    private static ForbiddenException denied() {return new ForbiddenException("Bu chat uchun ruxsat yo‘q");}
}
