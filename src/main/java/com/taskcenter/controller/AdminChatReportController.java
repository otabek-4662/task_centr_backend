package com.taskcenter.controller;
import com.taskcenter.dto.ApiResponse;
import com.taskcenter.model.User;
import com.taskcenter.service.ChatMessageToolsService;
import lombok.RequiredArgsConstructor;
import jakarta.validation.Valid;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.*;
import org.springframework.data.web.PageableDefault;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
@RestController @RequestMapping("/api/admin/chat/reports")
@Tag(name="Admin") @SecurityRequirement(name="bearerAuth") @RequiredArgsConstructor
@PreAuthorize("hasRole('SUPER_ADMIN')")
public class AdminChatReportController {
    private final ChatMessageToolsService tools;
    @GetMapping
    public ApiResponse<Page<ChatMessageToolsService.ReportView>> listPlatformChatReports(@ParameterObject @PageableDefault(size=30) Pageable p) {
        return ApiResponse.success("ok",tools.adminReports(p));
    }
    @PutMapping("/{id}")
    public ApiResponse<ChatMessageToolsService.ReportView> resolvePlatformChatReport(@AuthenticationPrincipal User u,@PathVariable String id,@Valid @RequestBody ChatMessageToolsController.ResolveRequest request) {
        return ApiResponse.success("ok",tools.adminResolve(u.getId(),id,request.status(),request.reason()));
    }
}
