package com.taskcenter.controller;

import com.taskcenter.dto.ApiResponse;
import com.taskcenter.model.PlatformSetting.Key;
import com.taskcenter.model.User;
import com.taskcenter.service.AdminService;
import com.taskcenter.service.PlatformControlService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotNull;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.actuate.health.HealthEndpoint;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/admin/control")
@PreAuthorize("hasRole('SUPER_ADMIN')")
@RequiredArgsConstructor
public class PlatformControlController {
    private final PlatformControlService control;
    private final AdminService admin;
    private final HealthEndpoint health;

    public record ConfirmedFlag(@NotNull Boolean enabled, @AssertTrue boolean confirmed) {}
    public record Confirmation(@AssertTrue boolean confirmed) {}

    @GetMapping("/flags")
    public ApiResponse<Map<Key, Boolean>> flags() {
        return ApiResponse.success("ok", control.settings());
    }

    @PutMapping("/flags/{key}")
    public ApiResponse<Boolean> flag(@PathVariable Key key, @Valid @RequestBody ConfirmedFlag request,
                                     @AuthenticationPrincipal User actor) {
        return ApiResponse.success("ok", control.setFlag(key, request.enabled(), actor));
    }

    @PutMapping("/users/{id}/blocked")
    public ApiResponse<Boolean> block(@PathVariable String id, @Valid @RequestBody ConfirmedFlag request,
                                      @AuthenticationPrincipal User actor) {
        return ApiResponse.success("ok", control.setBlocked(id, request.enabled(), actor));
    }

    @PostMapping("/workspaces/{id}/remove")
    @Transactional
    public ApiResponse<Void> removeWorkspace(@PathVariable String id, @Valid @RequestBody Confirmation request,
                                             @AuthenticationPrincipal User actor) {
        admin.deleteWorkspace(id);
        control.record(actor, "WORKSPACE_DELETED", id);
        return ApiResponse.success("ok", null);
    }

    @GetMapping("/health")
    public ApiResponse<Map<String, String>> health() {
        return ApiResponse.success("ok", Map.of("status", health.health().getStatus().getCode()));
    }

    @GetMapping("/audit")
    public ApiResponse<Page<PlatformControlService.AuditEvent>> audit(
            @PageableDefault(size = 25, sort = "id", direction = org.springframework.data.domain.Sort.Direction.DESC)
            Pageable pageable) {
        return ApiResponse.success("ok", control.audit(pageable));
    }
}
