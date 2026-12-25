package com.taskcenter.controller;
import com.taskcenter.dto.ApiResponse;
import com.taskcenter.model.User;
import com.taskcenter.service.ChatConversationListService;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
@RestController @RequestMapping("/api/chat/conversations/unified")
@Tag(name="Chat") @SecurityRequirement(name="bearerAuth") @RequiredArgsConstructor
public class ChatConversationListController {
    private final ChatConversationListService conversations;
    @GetMapping
    public ApiResponse<ChatConversationListService.Result> unifiedChatList(@AuthenticationPrincipal User u,
        @RequestParam(defaultValue="ALL") String kind,@RequestParam(defaultValue="false") boolean archived,
        @RequestParam(defaultValue="false") boolean unreadOnly,@RequestParam(defaultValue="0") int offset,@RequestParam(defaultValue="30") int size,@RequestParam(defaultValue="") String query) {
        return ApiResponse.success("ok",conversations.list(u.getId(),kind,archived,unreadOnly,offset,size,query));
    }
}
