package com.taskcenter.controller;

import com.taskcenter.dto.ApiResponse;
import com.taskcenter.model.User;
import com.taskcenter.service.XpService;
import com.taskcenter.service.XpShopService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.*;
import org.springframework.data.web.PageableDefault;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController @RequestMapping("/api/xp/me") @RequiredArgsConstructor
@Tag(name="XP") @SecurityRequirement(name="bearerAuth")
public class XpController {
    private final XpService xp;
    private final XpShopService shop;
    @GetMapping("/shop") public ApiResponse<XpShopService.ShopView> getOwnXpShop(@AuthenticationPrincipal User user) {
        return ApiResponse.success("ok",shop.catalog(user.getId()));
    }
    @PostMapping("/shop/purchase") public ApiResponse<XpShopService.ShopView> purchaseXpCosmetic(
            @AuthenticationPrincipal User user,@Valid @RequestBody XpShopService.PurchaseRequest request) {
        return ApiResponse.success("ok",shop.purchase(user.getId(),request.code()));
    }
    @PutMapping("/shop/equip") public ApiResponse<XpShopService.ShopView> equipXpCosmetic(
            @AuthenticationPrincipal User user,@Valid @RequestBody XpShopService.EquipRequest request) {
        return ApiResponse.success("ok",shop.equip(user.getId(),request.type(),request.code()));
    }
    @GetMapping public ApiResponse<XpService.Summary> getOwnXp(@AuthenticationPrincipal User user) {
        return ApiResponse.success("ok",xp.summary(user.getId()));
    }
    @GetMapping("/ledger") public ApiResponse<Page<XpService.LedgerView>> getOwnXpLedger(
            @AuthenticationPrincipal User user,@ParameterObject @PageableDefault(size=20) Pageable page) {
        return ApiResponse.success("ok",xp.ledger(user.getId(),page));
    }
    @PutMapping("/pins") public ApiResponse<XpService.Summary> setOwnAchievementPins(
            @AuthenticationPrincipal User user,@Valid @RequestBody XpService.PinRequest request) {
        return ApiResponse.success("ok",xp.pin(user.getId(),request.codes()));
    }
}
