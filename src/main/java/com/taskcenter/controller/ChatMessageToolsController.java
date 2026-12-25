package com.taskcenter.controller;
import com.taskcenter.dto.ApiResponse;
import com.taskcenter.model.*;
import com.taskcenter.service.ChatMessageToolsService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import lombok.RequiredArgsConstructor;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.*;
import org.springframework.data.web.PageableDefault;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
@RestController @RequestMapping("/api/chat")
@Tag(name="Chat") @SecurityRequirement(name="bearerAuth") @RequiredArgsConstructor
public class ChatMessageToolsController {
    private final ChatMessageToolsService tools;
    public record MessageRequest(@NotBlank String messageId) {}
    public record ReportRequest(@NotBlank String messageId,@NotBlank @Size(max=500) String reason) {}
    public record ResolveRequest(@NotNull ChatReport.Status status,@NotBlank @Size(max=500) String reason) {}
    private boolean admin(Authentication a) {return a!=null&&a.getAuthorities().stream().anyMatch(r->r.getAuthority().equals("ROLE_SUPER_ADMIN"));}
    @DeleteMapping("/messages/{id}/self")
    public ApiResponse<Void> hideDirectMessage(@AuthenticationPrincipal User u,@PathVariable String id) {
        tools.hideDirect(u.getId(),id);return ApiResponse.success("ok",null);
    }
    @PutMapping("/tools/{kind}/{key}/pin")
    public ApiResponse<String> pinChatMessage(@AuthenticationPrincipal User u,Authentication a,@PathVariable ChatMessageType kind,@PathVariable String key,@Valid @RequestBody MessageRequest req) {
        return ApiResponse.success("ok",tools.pin(kind,key,u.getId(),req.messageId(),admin(a)));
    }
    @GetMapping("/tools/{kind}/{key}/pin")
    public ApiResponse<String> getPinnedChatMessage(@AuthenticationPrincipal User u,@PathVariable ChatMessageType kind,@PathVariable String key) {
        return ApiResponse.success("ok",tools.pinned(kind,key,u.getId()));
    }
    @DeleteMapping("/tools/{kind}/{key}/pin")
    public ApiResponse<Void> unpinChatMessage(@AuthenticationPrincipal User u,Authentication a,@PathVariable ChatMessageType kind,@PathVariable String key) {
        tools.unpin(kind,key,u.getId(),admin(a));return ApiResponse.success("ok",null);
    }
    @PostMapping("/tools/{kind}/{key}/reports")
    public ApiResponse<Void> reportChatMessage(@AuthenticationPrincipal User u,@PathVariable ChatMessageType kind,@PathVariable String key,@Valid @RequestBody ReportRequest req) {
        tools.report(kind,key,u.getId(),req.messageId(),req.reason());return ApiResponse.success("ok",null);
    }
    @GetMapping("/tools/{kind}/{key}/reports")
    public ApiResponse<Page<ChatMessageToolsService.ReportView>> listScopedChatReports(@AuthenticationPrincipal User u,@PathVariable ChatMessageType kind,@PathVariable String key,@ParameterObject @PageableDefault(size=30) Pageable p) {
        return ApiResponse.success("ok",tools.reports(kind,key,u.getId(),p));
    }
    @PutMapping("/tools/{kind}/{key}/reports/{id}")
    public ApiResponse<ChatMessageToolsService.ReportView> resolveScopedChatReport(@AuthenticationPrincipal User u,@PathVariable ChatMessageType kind,@PathVariable String key,@PathVariable String id,@Valid @RequestBody ResolveRequest req) {
        return ApiResponse.success("ok",tools.resolve(kind,key,u.getId(),id,req.status(),req.reason()));
    }
}
