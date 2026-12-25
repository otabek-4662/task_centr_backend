package com.taskcenter.controller;
import com.taskcenter.dto.ApiResponse;
import com.taskcenter.model.*;
import com.taskcenter.service.ChatModerationHistory;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.*;
import org.springframework.data.web.PageableDefault;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController @Tag(name="Chat") @SecurityRequirement(name="bearerAuth") @RequiredArgsConstructor
public class ChatModerationController {
    private final ChatModerationHistory history;
    private final com.taskcenter.service.ChatMessageToolsService tools;
    public record ChatCapabilities(boolean canModeratePublic) {}
    @GetMapping("/api/chat/capabilities") @PreAuthorize("isAuthenticated()")
    public ApiResponse<ChatCapabilities> chatCapabilities(org.springframework.security.core.Authentication authentication) {
        boolean moderator=authentication!=null && authentication.isAuthenticated()
            && authentication.getAuthorities().stream().anyMatch(a->"ROLE_SUPER_ADMIN".equals(a.getAuthority()));
        return ApiResponse.success("ok",new ChatCapabilities(moderator));
    }
    @GetMapping("/api/chat/rooms/{kind}/{roomId}/moderation")
    public ApiResponse<Page<ChatModerationHistory.Entry>> scopedModeration(@AuthenticationPrincipal User u,@PathVariable ChatMessageType kind,@PathVariable String roomId,
        @ParameterObject @PageableDefault(size=30) Pageable p) {
        return ApiResponse.success("ok",history.scoped(kind,roomId,u.getId(),p));
    }
    @DeleteMapping("/api/admin/chat/public/{id}") @PreAuthorize("hasRole('SUPER_ADMIN')")
    public ApiResponse<Void> deleteModeratedPublicMessage(@AuthenticationPrincipal User u,@PathVariable String id) {
        tools.adminDeletePublic(u.getId(),id);return ApiResponse.success("ok",null);
    }
    @GetMapping("/api/admin/chat/moderation") @PreAuthorize("hasRole('SUPER_ADMIN')")
    public ApiResponse<Page<ChatModerationHistory.Entry>> publicModeration(@ParameterObject @PageableDefault(size=30) Pageable p) {
        return ApiResponse.success("ok",history.platform(p));
    }
}
