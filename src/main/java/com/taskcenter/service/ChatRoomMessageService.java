package com.taskcenter.service;

import com.taskcenter.dto.*;
import com.taskcenter.exception.*;
import com.taskcenter.model.*;
import com.taskcenter.repository.*;
import com.taskcenter.util.AppTime;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.LocalDateTime;
import java.util.Objects;

@Service
public class ChatRoomMessageService {
    private final ChatRoomService rooms;
    private final ChatMessageRepository messages;
    private final ChatService mapper;
    private final ChatFiles files;
    private final MessageReactionRepository reactions;
    private final org.springframework.messaging.simp.SimpMessagingTemplate broker;
    private final ChatRoomNotificationService notifications;
    @org.springframework.beans.factory.annotation.Autowired(required=false) private ChatSendIdempotency idempotency;
    @org.springframework.beans.factory.annotation.Autowired(required=false) private ChatAbuseLimits abuse;
    @org.springframework.beans.factory.annotation.Autowired(required=false) private ChatModerationHistory moderation;

    public ChatRoomMessageService(ChatRoomService rooms,ChatMessageRepository messages,ChatService mapper,ChatFiles files,MessageReactionRepository reactions) {
        this(rooms,messages,mapper,files,reactions,null,null);
    }
    @org.springframework.beans.factory.annotation.Autowired
    public ChatRoomMessageService(ChatRoomService rooms,ChatMessageRepository messages,ChatService mapper,ChatFiles files,MessageReactionRepository reactions,
                                  org.springframework.messaging.simp.SimpMessagingTemplate broker,ChatRoomNotificationService notifications) {
        this.rooms=rooms;this.messages=messages;this.mapper=mapper;this.files=files;this.reactions=reactions;this.broker=broker;this.notifications=notifications;
    }

    private void notifyRoom(ChatMessageType type,String room,String messageId,String action) {
        if (broker!=null) AfterCommit.publish(()->broker.convertAndSend(com.taskcenter.config.ChatRoomTopic.destination(type,room),
            ChatEvent.of("ROOM_CHANGED",java.util.Map.of("kind",type.name(),"roomId",room,"messageId",messageId,"action",action))));
    }

    @Transactional
    public ChatMessageDto send(ChatMessageType type,String room,String actor,SendPublicMessageRequest req) {
        if(abuse!=null) abuse.check(actor,ChatAbuseLimits.Kind.SEND);
        String fingerprint=ChatSendIdempotency.validateAndFingerprint(type,room,req.getContent(),req.getReplyToId(),req.getAttachments(),req.getClientMessageId());
        var previous=idempotency==null?null:idempotency.previous(actor,req.getClientMessageId(),fingerprint);
        var access=access(type,room,actor,true);
        if (!access.canWrite()) throw denied();
        String content=req.getContent()==null?"":req.getContent().trim();
        var attachments=req.getAttachments();
        if (content.length()>2000 || (content.isEmpty()&&(attachments==null||attachments.isEmpty())))
            throw new BadRequestException("Xabar matni yoki fayl yaroqsiz");
        if (attachments!=null && (attachments.size()>5 || (!attachments.isEmpty()&&!access.canFiles())))
            throw new BadRequestException("Fayl biriktirishga ruxsat yo‘q yoki fayllar soni 5 tadan ortiq");
        if(previous!=null) {
            visible(type,room,previous.getId(),access);
            return redact(mapper.toDto(previous),previous,access);
        }
        var message=ChatMessage.builder().clientMessageId(req.getClientMessageId()).clientPayloadHash(fingerprint).senderId(actor).type(type).roomId(room).content(content).createdAt(AppTime.nowUtc()).build();
        if (req.getReplyToId()!=null && !req.getReplyToId().isBlank()) {
            var reply=visible(type,room,req.getReplyToId(),access);
            message.setReplyTo(reply);message.setReplyToId(reply.getId());
        }
        if (attachments!=null&&!attachments.isEmpty()) message.setAttachments(files.claim(actor,message,attachments));
        var dto=redact(mapper.toDto(messages.save(message)),message,access);
        if(notifications!=null) notifications.notifyMessage(type,room,actor,content);
        notifyRoom(type,room,dto.getId(),"CREATED");return dto;
    }

    @Transactional(readOnly=true)
    public Page<ChatMessageDto> history(ChatMessageType type,String room,String actor,String query,Pageable pageable) {
        var access=access(type,room,actor,false);
        if (query==null||query.length()>2000) throw new BadRequestException("Qidiruv matni yaroqsiz");
        var page=PageRequest.of(pageable.getPageNumber(),Math.min(100,pageable.getPageSize()));
        var source=messages.roomHistory(type,room,actor,access.historyFrom()==null?LocalDateTime.of(1900,1,1,0,0):access.historyFrom(),query,page);
        var result=mapper.mapPageWithBatchReadCounts(source,page);
        for (int i=0;i<source.getNumberOfElements();i++) redact(result.getContent().get(i),source.getContent().get(i),access);
        return result;
    }

    @Transactional(readOnly=true)
    public ChatMessageDto readMessage(ChatMessageType type,String room,String actor,String id) {
        var access=access(type,room,actor,false);
        var message=visible(type,room,id,access);
        return redact(mapper.toDto(message),message,access);
    }

    @Transactional
    public ChatMessageDto edit(ChatMessageType type,String room,String actor,String id,EditMessageRequest req) {
        var access=access(type,room,actor,true);
        var message=visible(type,room,id,access);
        if (!access.canWrite()||!actor.equals(message.getSenderId())||AppTime.nowUtc().isAfter(message.getCreatedAt().plusHours(48))) throw denied();
        if (req==null||req.getContent()==null||req.getContent().isBlank()||req.getContent().length()>2000)
            throw new BadRequestException("Xabar matni yaroqsiz");
        message.setContent(req.getContent().trim());message.setEditedAt(AppTime.nowUtc());
        var dto=redact(mapper.toDto(messages.save(message)),message,access);
        notifyRoom(type,room,dto.getId(),"EDITED");return dto;
    }

    @Transactional
    public void delete(ChatMessageType type,String room,String actor,String id) {
        var access=access(type,room,actor,true);
        var message=visible(type,room,id,access);
        if (!actor.equals(message.getSenderId()) && (access.rights()&ChatRoomService.DELETE_MESSAGES)==0) throw denied();
        if(!actor.equals(message.getSenderId()) && moderation!=null) moderation.record(type,room,actor,"MESSAGE_DELETED",message.getId(),message.getCreatedAt());
        messages.delete(message);notifyRoom(type,room,id,"DELETED");
    }

    @Transactional
    public ChatMessageDto react(ChatMessageType type,String room,String actor,String id,String emoji) {
        var access=access(type,room,actor,true);
        if (!access.canReact()) throw denied();
        if (emoji==null||emoji.isBlank()||emoji.length()>50) throw new BadRequestException("Reaksiya yaroqsiz");
        visible(type,room,id,access);
        var message=messages.lockForReaction(id).orElseThrow(ChatRoomMessageService::denied);
        var existing=reactions.findByMessageIdAndUserId(id,actor);
        if (existing.isPresent()) {
            var r=existing.get();
            if (emoji.equals(r.getEmoji())) { reactions.delete(r);message.getReactions().removeIf(it->Objects.equals(it.getId(),r.getId())); }
            else r.setEmoji(emoji);
        } else {
            var r=MessageReaction.builder().messageId(id).message(message).userId(actor).emoji(emoji).build();
            reactions.save(r);message.getReactions().add(r);
        }
        var dto=redact(mapper.toDto(message),message,access);
        notifyRoom(type,room,dto.getId(),"REACTED");return dto;
    }

    private ChatMessage visible(ChatMessageType type,String room,String id,ChatRoomService.MemberAccess access) {
        var m=messages.findById(id).orElseThrow(ChatRoomMessageService::denied);
        if (type!=m.getType()||!room.equals(m.getRoomId())||(access.historyFrom()!=null&&m.getCreatedAt().isBefore(access.historyFrom()))) throw denied();
        return m;
    }
    private ChatRoomService.MemberAccess access(ChatMessageType type,String room,String actor,boolean write) {
        if (type==ChatMessageType.GROUP) return write?rooms.lockGroupMember(room,actor):rooms.requireGroupMember(room,actor);
        if (type==ChatMessageType.WORKSPACE) return write?rooms.lockWorkspaceMember(room,actor):rooms.requireWorkspaceMember(room,actor);
        throw new BadRequestException("Chat turi yaroqsiz");
    }
    private static ChatMessageDto redact(ChatMessageDto dto,ChatMessage m,ChatRoomService.MemberAccess access) {
        if (dto.getReplyTo()!=null&&access.historyFrom()!=null&&m.getReplyTo()!=null&&m.getReplyTo().getCreatedAt().isBefore(access.historyFrom())) dto.setReplyTo(null);
        return dto;
    }
    private static ForbiddenException denied() { return new ForbiddenException("Bu xabar uchun ruxsat yo‘q"); }
}
