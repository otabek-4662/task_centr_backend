package com.taskcenter.controller;
import com.taskcenter.dto.ApiResponse;
import com.taskcenter.model.User;
import com.taskcenter.service.ChatBlockService;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.*;
import org.springframework.data.web.PageableDefault;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
@RestController @RequestMapping("/api/chat/blocks")
@Tag(name="Chat") @SecurityRequirement(name="bearerAuth") @RequiredArgsConstructor
public class ChatBlockController {
    private final ChatBlockService blocks;
    @PutMapping("/{target}")
    public ApiResponse<Void> blockChatUser(@AuthenticationPrincipal User u,@PathVariable String target) {
        blocks.block(u.getId(),target);return ApiResponse.success("ok",null);
    }
    @DeleteMapping("/{target}")
    public ApiResponse<Void> unblockChatUser(@AuthenticationPrincipal User u,@PathVariable String target) {
        blocks.unblock(u.getId(),target);return ApiResponse.success("ok",null);
    }
    @GetMapping
    public ApiResponse<Page<String>> listBlockedChatUsers(@AuthenticationPrincipal User u,@ParameterObject @PageableDefault(size=30) Pageable p) {
        return ApiResponse.success("ok",blocks.list(u.getId(),p));
    }
}
