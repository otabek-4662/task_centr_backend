package com.taskcenter.controller;

import com.taskcenter.dto.ApiResponse;
import com.taskcenter.model.User;
import com.taskcenter.service.ChatRoomService;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/chat/rooms")
@Tag(name="Chat",description="Jamoa va guruh xonalari")
@SecurityRequirement(name="bearerAuth")
@RequiredArgsConstructor
public class ChatRoomController {
    private final ChatRoomService rooms;
    public record InviteRequest(@NotBlank @Size(max=255) String userId) {}
    public record AdminRequest(int rights) {}

    @PostMapping("/groups") @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<ChatRoomService.GroupView> create(@AuthenticationPrincipal User u,@Valid @RequestBody ChatRoomService.Settings settings) {
        return ApiResponse.success("ok",rooms.create(u.getId(),settings));
    }
    @PutMapping("/groups/{id}")
    public ApiResponse<ChatRoomService.GroupView> configure(@AuthenticationPrincipal User u,@PathVariable String id,@Valid @RequestBody ChatRoomService.Settings settings) {
        return ApiResponse.success("ok",rooms.configure(id,u.getId(),settings));
    }
    @GetMapping("/groups/{id}")
    public ApiResponse<ChatRoomService.GroupDetails> groupDetails(@AuthenticationPrincipal User u,@PathVariable String id) {
        return ApiResponse.success("ok",rooms.details(id,u.getId()));
    }
    @PutMapping("/groups/{id}/owner")
    public ApiResponse<Void> transferGroupOwner(@AuthenticationPrincipal User u,@PathVariable String id,@Valid @RequestBody InviteRequest request) {
        rooms.transferOwner(id,u.getId(),request.userId());return ApiResponse.success("ok",null);
    }
    @GetMapping("/groups")
    public ApiResponse<Page<ChatRoomService.GroupView>> mine(@AuthenticationPrincipal User u,@ParameterObject @PageableDefault(size=30) Pageable page) {
        return ApiResponse.success("ok",rooms.mine(u.getId(),page));
    }
    @GetMapping("/groups/invitations")
    public ApiResponse<Page<ChatRoomService.GroupView>> invitations(@AuthenticationPrincipal User u,@ParameterObject @PageableDefault(size=30) Pageable page) {
        return ApiResponse.success("ok",rooms.invitations(u.getId(),page));
    }
    @GetMapping("/groups/discover")
    public ApiResponse<Page<ChatRoomService.GroupView>> discover(@AuthenticationPrincipal User u,@RequestParam(defaultValue="") String query,@ParameterObject @PageableDefault(size=30) Pageable page) {
        return ApiResponse.success("ok",rooms.discover(u.getId(),query,page));
    }
    @GetMapping("/workspaces")
    public ApiResponse<Page<ChatRoomService.WorkspaceView>> workspaceRooms(@AuthenticationPrincipal User u,@ParameterObject @PageableDefault(size=30) Pageable page) {
        return ApiResponse.success("ok",rooms.workspaceRooms(u.getId(),page));
    }
    @PostMapping("/groups/{id}/join")
    public ApiResponse<String> join(@AuthenticationPrincipal User u,@PathVariable String id) {
        return ApiResponse.success("ok",rooms.requestJoin(id,u.getId()));
    }
    @PostMapping("/groups/{id}/invitations")
    public ApiResponse<Void> invite(@AuthenticationPrincipal User u,@PathVariable String id,@Valid @RequestBody InviteRequest req) {
        rooms.invite(id,u.getId(),req.userId());return ApiResponse.success("ok",null);
    }
    @PostMapping("/groups/{id}/accept")
    public ApiResponse<Void> accept(@AuthenticationPrincipal User u,@PathVariable String id) {
        rooms.acceptInvitation(id,u.getId());return ApiResponse.success("ok",null);
    }
    @PostMapping("/groups/{id}/requests/{target}/approve")
    public ApiResponse<Void> approve(@AuthenticationPrincipal User u,@PathVariable String id,@PathVariable String target) {
        rooms.approve(id,u.getId(),target);return ApiResponse.success("ok",null);
    }
    @DeleteMapping("/groups/{id}/members/{target}")
    public ApiResponse<Void> remove(@AuthenticationPrincipal User u,@PathVariable String id,@PathVariable String target) {
        rooms.remove(id,u.getId(),target);return ApiResponse.success("ok",null);
    }
    @PostMapping("/groups/{id}/leave")
    public ApiResponse<Void> leave(@AuthenticationPrincipal User u,@PathVariable String id) {
        rooms.leave(id,u.getId());return ApiResponse.success("ok",null);
    }
    @PutMapping("/groups/{id}/admins/{target}")
    public ApiResponse<Void> admin(@AuthenticationPrincipal User u,@PathVariable String id,@PathVariable String target,@Valid @RequestBody AdminRequest req) {
        rooms.setAdmin(id,u.getId(),target,req.rights());return ApiResponse.success("ok",null);
    }
    @GetMapping("/groups/{id}/members")
    public ApiResponse<Page<ChatRoomService.MemberView>> roster(@AuthenticationPrincipal User u,@PathVariable String id,@ParameterObject @PageableDefault(size=30) Pageable page) {
        return ApiResponse.success("ok",rooms.roster(id,u.getId(),page));
    }
    @GetMapping("/groups/{id}/requests")
    public ApiResponse<Page<ChatRoomService.MemberView>> pending(@AuthenticationPrincipal User u,@PathVariable String id,@ParameterObject @PageableDefault(size=30) Pageable page) {
        return ApiResponse.success("ok",rooms.pending(id,u.getId(),page));
    }
}
