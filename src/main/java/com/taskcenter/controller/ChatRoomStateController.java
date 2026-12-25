package com.taskcenter.controller;
import com.taskcenter.dto.ApiResponse;
import com.taskcenter.model.*;
import com.taskcenter.service.ChatRoomStateService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.*;
import org.springframework.data.web.PageableDefault;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController @RequestMapping("/api/chat/state/{kind}/{key}")
@Tag(name="Chat") @SecurityRequirement(name="bearerAuth") @RequiredArgsConstructor
public class ChatRoomStateController {
    private final ChatRoomStateService states;
    public record ReadRequest(@NotBlank String messageId) {}
    @GetMapping
    public ApiResponse<ChatRoomStateService.State> getChatState(@AuthenticationPrincipal User u,@PathVariable ChatMessageType kind,@PathVariable String key) {
        return ApiResponse.success("ok",states.get(kind,key,u.getId()));
    }
    @PutMapping("/preferences")
    public ApiResponse<ChatRoomStateService.State> setChatPreferences(@AuthenticationPrincipal User u,@PathVariable ChatMessageType kind,@PathVariable String key,@Valid @RequestBody ChatRoomStateService.Preferences req) {
        return ApiResponse.success("ok",states.preferences(kind,key,u.getId(),req));
    }
    @PutMapping("/read")
    public ApiResponse<ChatRoomStateService.State> markChatPositionRead(@AuthenticationPrincipal User u,@PathVariable ChatMessageType kind,@PathVariable String key,@Valid @RequestBody ReadRequest req) {
        return ApiResponse.success("ok",states.markRead(kind,key,u.getId(),req.messageId()));
    }
    @GetMapping("/readers/{messageId}")
    public ApiResponse<Page<ChatRoomStateService.Reader>> getChatMessageReaders(@AuthenticationPrincipal User u,@PathVariable ChatMessageType kind,@PathVariable String key,@PathVariable String messageId,@ParameterObject @PageableDefault(size=30) Pageable page) {
        return ApiResponse.success("ok",states.readers(kind,key,u.getId(),messageId,page));
    }
}
