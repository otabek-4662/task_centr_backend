package com.taskcenter.controller;

import com.taskcenter.dto.ApiResponse;
import com.taskcenter.model.User;
import com.taskcenter.service.XpService;
import com.taskcenter.service.XpShopService;
import java.util.List;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController @RequestMapping("/api/admin/xp") @RequiredArgsConstructor
@PreAuthorize("hasRole('SUPER_ADMIN')") @Tag(name="Admin") @SecurityRequirement(name="bearerAuth")
public class AdminXpController {
    private final XpService xp;
    private final XpShopService shop;
    @GetMapping("/cosmetics") public ApiResponse<List<XpShopService.ItemView>> getXpCosmetics(@AuthenticationPrincipal User actor) {
        return ApiResponse.success("ok",shop.adminCatalog(actor));
    }
    @PutMapping("/cosmetics/{code}") public ApiResponse<XpShopService.ItemView> configureXpCosmetic(
            @AuthenticationPrincipal User actor,@PathVariable String code,@Valid @RequestBody XpShopService.ItemRequest request) {
        return ApiResponse.success("ok",shop.configure(actor,code,request));
    }
    @GetMapping("/rules") public ApiResponse<XpService.RuleView> getXpRule(@AuthenticationPrincipal User actor) {
        return ApiResponse.success("ok",xp.currentRule(actor));
    }
    @PostMapping("/rules") public ApiResponse<XpService.RuleView> configureXpRules(
            @AuthenticationPrincipal User actor,@Valid @RequestBody XpService.RuleRequest request) {
        return ApiResponse.success("ok",xp.configure(actor,request));
    }
    @PostMapping("/bonus") public ApiResponse<XpService.Summary> grantXpBonus(
            @AuthenticationPrincipal User actor,@Valid @RequestBody XpService.BonusRequest request) {
        return ApiResponse.success("ok",xp.bonus(actor,request));
    }
    @PostMapping("/achievements") public ApiResponse<Void> defineXpAchievement(
            @AuthenticationPrincipal User actor,@Valid @RequestBody XpService.AchievementRequest request) {
        xp.defineAchievement(actor,request);
        return ApiResponse.success("ok",null);
    }
}
