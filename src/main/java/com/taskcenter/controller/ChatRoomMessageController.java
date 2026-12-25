package com.taskcenter.controller;

import com.taskcenter.dto.*;
import com.taskcenter.model.ChatMessageType;
import com.taskcenter.model.User;
import com.taskcenter.service.ChatRoomMessageService;
import com.taskcenter.service.ChatBlockService;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.*;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import java.time.LocalDateTime;
import java.util.List;

@RestController
@RequestMapping("/api/chat/rooms/{kind}/{roomId}/messages")
@Tag(name="Chat")
@SecurityRequirement(name="bearerAuth")
@RequiredArgsConstructor
public class ChatRoomMessageController {
    public enum Kind { GROUP,WORKSPACE;
        ChatMessageType type() {return ChatMessageType.valueOf(name());}
    }
    public record RoomMessage(String id,Kind type,String roomId,String senderId,String senderName,String senderFullName,
                              String content,LocalDateTime createdAt,boolean edited,LocalDateTime editedAt,
                              List<MessageAttachmentDto> attachments,List<MessageReactionDto> reactions,
                              ChatMessageDto.ReplyInfo replyTo,int readCount,boolean blockedSender) {
        static RoomMessage from(ChatMessageDto m,Kind kind,String room,boolean blocked) {
            return new RoomMessage(m.getId(),kind,room,m.getSenderId(),m.getSenderName(),m.getSenderFullName(),
                    m.getContent(),m.getCreatedAt(),m.isEdited(),m.getEditedAt(),m.getAttachments(),m.getReactions(),m.getReplyTo(),m.getReadCount(),blocked);
        }
    }
    public record Reaction(@NotBlank @Size(max=50) String emoji) {}
    private final ChatRoomMessageService service;
    private final ChatBlockService blocks;

    @GetMapping
    public ApiResponse<Page<RoomMessage>> roomHistory(@AuthenticationPrincipal User u,@PathVariable Kind kind,@PathVariable String roomId,
             @RequestParam(defaultValue="") String query,@ParameterObject @PageableDefault(size=30) Pageable page) {
        var history=service.history(kind.type(),roomId,u.getId(),query,page);
        var blocked=blocks.blockedIn(u.getId(),history.stream().map(ChatMessageDto::getSenderId).collect(java.util.stream.Collectors.toSet()));
        return ApiResponse.success("ok",history.map(m->RoomMessage.from(m,kind,roomId,blocked.contains(m.getSenderId()))));
    }
    @GetMapping("/{id}")
    public ApiResponse<RoomMessage> getRoomMessage(@AuthenticationPrincipal User u,@PathVariable Kind kind,@PathVariable String roomId,@PathVariable String id) {
        var m=service.readMessage(kind.type(),roomId,u.getId(),id);
        return ApiResponse.success("ok",RoomMessage.from(m,kind,roomId,blocks.blockedIn(u.getId(),java.util.Set.of(m.getSenderId())).contains(m.getSenderId())));
    }
    @PostMapping @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<RoomMessage> sendRoomMessage(@AuthenticationPrincipal User u,@PathVariable Kind kind,@PathVariable String roomId,
             @Valid @RequestBody SendPublicMessageRequest request) {
        return ApiResponse.success("ok",RoomMessage.from(service.send(kind.type(),roomId,u.getId(),request),kind,roomId,false));
    }
    @PutMapping("/{id}")
    public ApiResponse<RoomMessage> editRoomMessage(@AuthenticationPrincipal User u,@PathVariable Kind kind,@PathVariable String roomId,@PathVariable String id,
             @Valid @RequestBody EditMessageRequest request) {
        return ApiResponse.success("ok",RoomMessage.from(service.edit(kind.type(),roomId,u.getId(),id,request),kind,roomId,false));
    }
    @DeleteMapping("/{id}")
    public ApiResponse<Void> deleteRoomMessage(@AuthenticationPrincipal User u,@PathVariable Kind kind,@PathVariable String roomId,@PathVariable String id) {
        service.delete(kind.type(),roomId,u.getId(),id);return ApiResponse.success("ok",null);
    }
    @PostMapping("/{id}/reactions")
    public ApiResponse<RoomMessage> reactRoomMessage(@AuthenticationPrincipal User u,@PathVariable Kind kind,@PathVariable String roomId,@PathVariable String id,
             @Valid @RequestBody Reaction reaction) {
        var m=service.react(kind.type(),roomId,u.getId(),id,reaction.emoji());
        return ApiResponse.success("ok",RoomMessage.from(m,kind,roomId,blocks.blockedIn(u.getId(),java.util.Set.of(m.getSenderId())).contains(m.getSenderId())));
    }
}
