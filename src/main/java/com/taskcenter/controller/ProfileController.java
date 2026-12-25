package com.taskcenter.controller;
import com.taskcenter.dto.ApiResponse;
import com.taskcenter.dto.ProfileDto;
import com.taskcenter.model.User;
import com.taskcenter.service.ProfileService;
import com.taskcenter.service.XpService;
import java.util.List;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController @RequestMapping("/api/profiles") @RequiredArgsConstructor
@Tag(name="Profiles",description="Autentifikatsiyalangan maxfiylikka rioya qiluvchi profillar")
@SecurityRequirement(name="bearerAuth")
public class ProfileController {
    private final ProfileService profiles;
    private final XpService xp;
    private static <T> ResponseEntity<ApiResponse<T>> ok(T result){return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(ApiResponse.success("ok",result));}
    @Operation(operationId="getOwnSocialProfile") @GetMapping("/me")
    public ResponseEntity<ApiResponse<ProfileDto>> own(@AuthenticationPrincipal User u){return ok(profiles.get(u.getId(),u.getId()));}
    @Operation(operationId="getSocialProfile") @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<ProfileDto>> get(@AuthenticationPrincipal User u,@PathVariable String id){return ok(profiles.get(u.getId(),id));}
    @Operation(operationId="getVisibleProfileAchievements") @GetMapping("/{id}/achievements")
    public ResponseEntity<ApiResponse<List<XpService.AchievementView>>> achievements(@AuthenticationPrincipal User u,@PathVariable String id) {
        return ok(profiles.canView(u.getId(),id,"achievements")?xp.pinned(id):List.of());
    }
    @Operation(operationId="updateSocialProfile") @PatchMapping("/me")
    public ResponseEntity<ApiResponse<ProfileDto>> update(@AuthenticationPrincipal User u,@Valid @RequestBody ProfileDto.Patch req){return ok(profiles.update(u.getId(),req));}
    @Operation(operationId="searchSocialProfiles") @GetMapping("/search")
    public ResponseEntity<ApiResponse<Page<ProfileDto.Summary>>> search(@AuthenticationPrincipal User u,@RequestParam String q,@RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="20") int size){
        return ok(profiles.search(u.getId(),q,page,size));
    }
    @Operation(operationId="setSocialProfileStatus") @PutMapping("/me/status")
    public ResponseEntity<ApiResponse<ProfileDto>> setStatus(@AuthenticationPrincipal User u,@Valid @RequestBody ProfileDto.StatusRequest req){return ok(profiles.setStatus(u.getId(),req));}
    @Operation(operationId="clearSocialProfileStatus") @DeleteMapping("/me/status")
    public ResponseEntity<ApiResponse<ProfileDto>> clearStatus(@AuthenticationPrincipal User u){return ok(profiles.clearStatus(u.getId()));}
    @Operation(operationId="addSocialProfileContact") @PutMapping("/{id}/contact")
    public ResponseEntity<ApiResponse<ProfileDto>> addContact(@AuthenticationPrincipal User u,@PathVariable String id){return ok(profiles.contact(u.getId(),id,true));}
    @Operation(operationId="removeSocialProfileContact") @DeleteMapping("/{id}/contact")
    public ResponseEntity<ApiResponse<ProfileDto>> removeContact(@AuthenticationPrincipal User u,@PathVariable String id){return ok(profiles.contact(u.getId(),id,false));}
    @Operation(operationId="followSocialProfile") @PutMapping("/{id}/follow")
    public ResponseEntity<ApiResponse<ProfileDto>> follow(@AuthenticationPrincipal User u,@PathVariable String id){return ok(profiles.follow(u.getId(),id,true));}
    @Operation(operationId="unfollowSocialProfile") @DeleteMapping("/{id}/follow")
    public ResponseEntity<ApiResponse<ProfileDto>> unfollow(@AuthenticationPrincipal User u,@PathVariable String id){return ok(profiles.follow(u.getId(),id,false));}
    @Operation(operationId="changeSocialProfileFriendship") @PostMapping("/{id}/friend-request/{action}")
    public ResponseEntity<ApiResponse<ProfileDto>> friendship(@AuthenticationPrincipal User u,@PathVariable String id,@PathVariable String action){return ok(profiles.friend(u.getId(),id,action));}
}
