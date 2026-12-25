package com.taskcenter.service;
import com.taskcenter.exception.*;
import com.taskcenter.model.*;
import com.taskcenter.repository.*;
import com.taskcenter.util.AppTime;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.data.domain.*;
import java.time.LocalDateTime;
import java.util.*;

@Service @RequiredArgsConstructor
public class ChatMessageToolsService {
    private final ChatRoomStateService authorization;
    private final ChatMessageRepository messages;
    private final ChatMessageToolsRepository hidden;
    private final ChatPinnedMessageRepository pinned;
    private final ChatReportRepository reports;
    private final org.springframework.messaging.simp.SimpMessagingTemplate broker;
    @org.springframework.beans.factory.annotation.Autowired(required=false) private ChatModerationHistory moderation;
    public record ReportView(String id,ChatMessageType kind,String scopeKey,String messageId,String authorId,String evidence,String reason,
        LocalDateTime messageCreatedAt,LocalDateTime createdAt,ChatReport.Status status,String resolvedBy,LocalDateTime resolvedAt,String resolution) {}

    @Transactional
    public void hideDirect(String actor,String id) {
        var m=messages.findById(id).orElseThrow(ChatMessageToolsService::denied);
        if (m.getType()!=ChatMessageType.DIRECT||(!actor.equals(m.getSenderId())&&!actor.equals(m.getRecipientId()))) throw denied();
        hidden.hide(UUID.randomUUID().toString(),actor,id);
        AfterCommit.publish(()->broker.convertAndSendToUser(actor,"/queue/chat-events",com.taskcenter.dto.ChatEvent.of("MESSAGE_HIDDEN",Map.of("messageId",id))));
    }

    @Transactional
    public String pin(ChatMessageType kind,String key,String actor,String id,boolean platformAdmin) {
        var access=authorization.authorizeMutation(kind,key,actor);requirePin(kind,access,platformAdmin);
        var m=authorization.visible(kind,key,actor,id,access);
        if (messages.isHidden(actor,id)) throw denied();
        String scope=scope(kind,key,actor);
        pinned.ensure(UUID.randomUUID().toString(),kind.name(),scope,m.getId(),actor);
        var row=pinned.lock(kind,scope).orElseThrow();row.setMessageId(m.getId());row.setPinnedBy(actor);
        changed(kind,key);return id;
    }
    @Transactional
    public void unpin(ChatMessageType kind,String key,String actor,boolean platformAdmin) {
        var access=authorization.authorizeMutation(kind,key,actor);requirePin(kind,access,platformAdmin);
        pinned.clear(kind,scope(kind,key,actor));changed(kind,key);
    }
    @Transactional(readOnly=true)
    public String pinned(ChatMessageType kind,String key,String actor) {
        var access=authorization.authorize(kind,key,actor);
        return pinned.findByKindAndScopeKey(kind,scope(kind,key,actor)).map(p->{
            try {var m=authorization.visible(kind,key,actor,p.getMessageId(),access);return messages.isHidden(actor,m.getId())?null:m.getId();}
            catch(ForbiddenException e){return null;}
        }).orElse(null);
    }
    @Transactional
    public void report(ChatMessageType kind,String key,String actor,String id,String reason) {
        var access=authorization.authorizeMutation(kind,key,actor);
        var message=authorization.visible(kind,key,actor,id,access);
        if (reason==null||reason.isBlank()||reason.length()>500) throw new BadRequestException("Shikoyat sababi yaroqsiz");
        reports.report(UUID.randomUUID().toString(),kind.name(),scope(kind,key,actor),id,actor,message.getSenderId(),
            message.getContent().length()>2000?message.getContent().substring(0,2000):message.getContent(),reason.trim(),message.getCreatedAt(),AppTime.nowUtc());
    }
    @Transactional(readOnly=true)
    public Page<ReportView> reports(ChatMessageType kind,String key,String actor,Pageable page) {
        var access=moderate(kind,key,actor);
        return reports.scoped(kind,key,access.historyFrom()==null?LocalDateTime.of(1900,1,1,0,0):access.historyFrom(),bounded(page)).map(ChatMessageToolsService::view);
    }
    @Transactional
    public void adminDeletePublic(String actor,String id) {
        var m=messages.findById(id).orElseThrow(ChatMessageToolsService::denied);
        if(m.getType()!=ChatMessageType.PUBLIC) throw denied();
        if(moderation!=null) moderation.record(ChatMessageType.PUBLIC,"global",actor,"MESSAGE_DELETED",m.getId(),m.getCreatedAt());
        messages.delete(m);
        var event=com.taskcenter.dto.ChatEvent.of("MESSAGE_DELETED",Map.of("messageId",id));
        AfterCommit.publish(()->broker.convertAndSend("/topic/public-chat-events",event));
    }
    @Transactional(readOnly=true)
    public Page<ReportView> adminReports(Pageable page) {
        return reports.findAll(PageRequest.of(page.getPageNumber(),Math.min(page.getPageSize(),100),Sort.by(Sort.Direction.DESC,"createdAt","id"))).map(ChatMessageToolsService::view);
    }
    @Transactional
    public ReportView resolve(ChatMessageType kind,String key,String actor,String reportId,ChatReport.Status status,String reason) {
        var access=moderateMutation(kind,key,actor);var report=reports.lock(reportId).orElseThrow(ChatMessageToolsService::denied);
        if(report.getKind()!=kind||!key.equals(report.getScopeKey())||(access.historyFrom()!=null&&report.getMessageCreatedAt().isBefore(access.historyFrom()))) throw denied();
        return finish(report,actor,status,reason);
    }
    @Transactional
    public ReportView adminResolve(String actor,String reportId,ChatReport.Status status,String reason) {
        return finish(reports.lock(reportId).orElseThrow(ChatMessageToolsService::denied),actor,status,reason);
    }
    private ReportView finish(ChatReport r,String actor,ChatReport.Status status,String reason) {
        if(status==null||status==ChatReport.Status.OPEN||reason==null||reason.isBlank()||reason.length()>500) throw new BadRequestException("Moderatsiya natijasi yaroqsiz");
        if(r.getStatus()!=ChatReport.Status.OPEN) return view(r);
        if(status==ChatReport.Status.DELETED) {
            messages.findById(r.getMessageId()).ifPresent(m->{
                messages.delete(m);
                var event=com.taskcenter.dto.ChatEvent.of("MESSAGE_DELETED",Map.of("messageId",m.getId()));
                if(m.getType()==ChatMessageType.DIRECT) AfterCommit.publish(()->{
                    broker.convertAndSendToUser(m.getSenderId(),"/queue/chat-events",event);
                    broker.convertAndSendToUser(m.getRecipientId(),"/queue/chat-events",event);
                });
                else if(m.getType()==ChatMessageType.PUBLIC) AfterCommit.publish(()->broker.convertAndSend("/topic/public-chat-events",event));
                else AfterCommit.publish(()->broker.convertAndSend(com.taskcenter.config.ChatRoomTopic.destination(r.getKind(),r.getScopeKey()),
                    com.taskcenter.dto.ChatEvent.of("ROOM_CHANGED",Map.of("kind",r.getKind().name(),"roomId",r.getScopeKey(),"messageId",m.getId(),"action","DELETED"))));
            });
        }
        if(moderation!=null) moderation.record(r.getKind(),r.getScopeKey(),actor,"REPORT_"+status.name(),r.getMessageId(),r.getMessageCreatedAt());
        r.setStatus(status);r.setResolution(reason.trim());r.setResolvedAt(AppTime.nowUtc());r.setResolvedBy(actor);
        return view(r);
    }
    private ChatRoomService.MemberAccess moderateMutation(ChatMessageType kind,String key,String actor) {
        var access=authorization.authorizeMutation(kind,key,actor);
        if(access==null||(access.rights()&ChatRoomService.DELETE_MESSAGES)==0) throw denied();return access;
    }
    private ChatRoomService.MemberAccess moderate(ChatMessageType kind,String key,String actor) {
        var access=authorization.authorize(kind,key,actor);
        if(access==null||(access.rights()&ChatRoomService.DELETE_MESSAGES)==0) throw denied();return access;
    }
    private static void requirePin(ChatMessageType kind,ChatRoomService.MemberAccess access,boolean admin) {
        if(kind==ChatMessageType.PUBLIC&&!admin) throw denied();
        if(access!=null&&!access.canPin()) throw denied();
    }
    private void changed(ChatMessageType kind,String key) {
        if(kind==ChatMessageType.GROUP||kind==ChatMessageType.WORKSPACE)
            AfterCommit.publish(()->broker.convertAndSend(com.taskcenter.config.ChatRoomTopic.destination(kind,key),com.taskcenter.dto.ChatEvent.of("ROOM_CHANGED",Map.of("roomId",key,"kind",kind.name()))));
    }
    private static String scope(ChatMessageType kind,String key,String actor) {
        return kind==ChatMessageType.DIRECT?(actor.compareTo(key)<0?actor+":"+key:key+":"+actor):key;
    }
    private static Pageable bounded(Pageable p) {return PageRequest.of(p.getPageNumber(),Math.min(p.getPageSize(),100));}
    private static ReportView view(ChatReport r) {
        return new ReportView(r.getId(),r.getKind(),r.getKind()==ChatMessageType.DIRECT?null:r.getScopeKey(),r.getMessageId(),r.getAuthorId(),r.getEvidence(),r.getReason(),
            r.getMessageCreatedAt(),r.getCreatedAt(),r.getStatus(),r.getResolvedBy(),r.getResolvedAt(),r.getResolution());
    }
    private static ForbiddenException denied(){return new ForbiddenException("Bu xabar uchun ruxsat yo‘q");}
}
