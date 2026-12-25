package com.taskcenter.service;
import com.taskcenter.model.*;
import com.taskcenter.repository.ChatModerationRepository;
import com.taskcenter.exception.ForbiddenException;
import com.taskcenter.util.AppTime;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.LocalDateTime;
import java.util.UUID;

/** No evidence, message body or reporter identity is stored here. Report history remains separately scoped. */
@Service @RequiredArgsConstructor
public class ChatModerationHistory {
    private final ChatModerationRepository history;
    private final ChatRoomService rooms;
    public record Entry(String id,String action,String actorId,String targetId,LocalDateTime createdAt){}
    @Transactional
    public void record(ChatMessageType kind,String scope,String actor,String action,String target,LocalDateTime targetAt) {
        if(kind==ChatMessageType.DIRECT) return;
        var row=new ChatModerationEntry();row.setId(UUID.randomUUID().toString());row.setKind(kind);row.setScopeKey(scope);
        row.setActorId(actor);row.setAction(action);row.setTargetId(target);row.setCreatedAt(AppTime.nowUtc());
        row.setTargetAt(targetAt==null?row.getCreatedAt():targetAt);history.save(row);
    }
    @Transactional(readOnly=true)
    public Page<Entry> scoped(ChatMessageType kind,String scope,String actor,Pageable p) {
        var access=switch(kind) {
            case GROUP -> rooms.requireGroupMember(scope,actor);
            case WORKSPACE -> rooms.requireWorkspaceMember(scope,actor);
            default -> throw denied();
        };
        if(!access.owner() && (access.rights()&(ChatRoomService.APPROVE|ChatRoomService.REMOVE|ChatRoomService.DELETE_MESSAGES))==0) throw denied();
        var since=access.historyFrom()==null?LocalDateTime.of(1900,1,1,0,0):access.historyFrom();
        return history.findByKindAndScopeKeyAndCreatedAtGreaterThanEqualAndTargetAtGreaterThanEqual(kind,scope,since,since,bounded(p)).map(ChatModerationHistory::view);
    }
    @Transactional(readOnly=true)
    public Page<Entry> platform(Pageable p) {return history.findByKind(ChatMessageType.PUBLIC,bounded(p)).map(ChatModerationHistory::view);}
    private static Pageable bounded(Pageable p){return PageRequest.of(p.getPageNumber(),Math.min(p.getPageSize(),100),Sort.by(Sort.Direction.DESC,"createdAt","id"));}
    private static Entry view(ChatModerationEntry e){return new Entry(e.getId(),e.getAction(),e.getActorId(),e.getTargetId(),e.getCreatedAt());}
    private static ForbiddenException denied(){return new ForbiddenException("Moderatsiya tarixiga ruxsat yo‘q");}
}
