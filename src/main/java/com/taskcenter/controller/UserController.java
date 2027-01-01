package com.taskcenter.controller;

import com.taskcenter.dto.ApiResponse;
import com.taskcenter.dto.ChangePasswordRequest;
import com.taskcenter.dto.TaskDto;
import com.taskcenter.dto.TaskFilterRequest;
import com.taskcenter.dto.TelegramLinkDto;
import com.taskcenter.dto.UpdateProfileRequest;
import com.taskcenter.dto.UserDto;
import com.taskcenter.exception.RateLimitException;
import com.taskcenter.model.User;
import com.taskcenter.security.RateLimitingService;
import com.taskcenter.service.TaskService;
import com.taskcenter.service.UserService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.enums.ParameterIn;
import io.swagger.v3.oas.annotations.media.ArraySchema;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@Tag(name = "Users", description = "Foydalanuvchi profili, shaxsiy vazifalar va Telegram ulanishi")
@SecurityRequirement(name = "bearerAuth")
@RestController
@RequestMapping("/api")
public class UserController {

    private final UserService userService;
    private final RateLimitingService rateLimitingService;
    private final TaskService taskService;

    @Value("${ratelimit.telegram-link.user.max:10}")
    private int telegramLinkUserMax;
    @Value("${ratelimit.telegram-link.user.window-minutes:1}")
    private int telegramLinkUserWindow;

    public UserController(UserService userService, RateLimitingService rateLimitingService, TaskService taskService) {
        this.userService = userService;
        this.rateLimitingService = rateLimitingService;
        this.taskService = taskService;
    }

    @Operation(operationId = "getCurrentUser", summary = "Joriy foydalanuvchi profilini olish",
            description = "Joriy foydalanuvchining profili, vazifalar soni va Telegram ulanish holatini qaytaradi.")
    @GetMapping("/me")
    public ApiResponse<UserDto> getMe(@AuthenticationPrincipal User currentUser) {
        UserDto profile = userService.getCurrentUser(currentUser);
        profile.setWriteOperations(true);
        return ApiResponse.success("ok", profile);
    }

    @Deprecated
    @Operation(operationId = "getCurrentUserLegacy", summary = "Eski yo'l orqali joriy profilni olish",
            description = "Bu yo'l o'rniga GET /api/me ni ishlating.",
            deprecated = true)
    @GetMapping("/auth/me")
    public ApiResponse<UserDto> getAuthMe(@AuthenticationPrincipal User currentUser) {
        return getMe(currentUser);
    }

    @Operation(operationId = "getMyAssignedTasks", summary = "Menga biriktirilgan vazifalarni olish",
            description = "Ishchi maydonlardagi biriktirilgan vazifalarni filtrlab, sahifalab qaytaradi.",
            parameters = {
                    @Parameter(name = "size", in = ParameterIn.QUERY, example = "20"),
                    @Parameter(name = "sort", in = ParameterIn.QUERY, example = "[\"createdAt,desc\"]",
                            array = @ArraySchema(schema = @Schema(type = "string"),
                                    arraySchema = @Schema(defaultValue = "[\"createdAt,desc\"]")))
            })
    @GetMapping("/users/me/tasks")
    public ApiResponse<Page<TaskDto>> getMyTasks(
            @AuthenticationPrincipal User currentUser,
            @ParameterObject @ModelAttribute TaskFilterRequest filter,
            @ParameterObject @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable) {
        Page<TaskDto> tasks = taskService.getMyTasks(currentUser, filter, pageable);
        return ApiResponse.success("ok", tasks);
    }

    @Operation(operationId = "getWorkspaceUsers", summary = "Ishchi maydon foydalanuvchilarini olish",
            description = "Berilgan ishchi maydon a'zolarini sahifalab qaytaradi.",
            parameters = {
                    @Parameter(name = "size", in = ParameterIn.QUERY, example = "20"),
                    @Parameter(name = "sort", in = ParameterIn.QUERY, example = "[\"name,asc\"]",
                            array = @ArraySchema(schema = @Schema(type = "string"),
                                    arraySchema = @Schema(defaultValue = "[\"name,asc\"]")))
            })
    @GetMapping("/users")
    public ApiResponse<Page<UserDto>> getUsers(
            @Parameter(description = "Ishchi maydon identifikatori", example = "550e8400-e29b-41d4-a716-446655440000", required = true)
            @RequestParam String workspaceId,
            @AuthenticationPrincipal User currentUser,
            @ParameterObject @PageableDefault(size = 20, sort = "name") Pageable pageable) {
        Page<UserDto> users = userService.getUsers(workspaceId, currentUser, pageable);
        return ApiResponse.success("ok", users);
    }

    @Operation(operationId = "getTelegramLinkToken", summary = "Telegram hisobini ulash havolasini olish",
            description = "15 daqiqalik bir martalik ulash tokenini va bot sozlangan bo'lsa, tayyor havolani qaytaradi.")
    @GetMapping("/users/me/telegram-link-token")
    public ApiResponse<TelegramLinkDto> getTelegramLinkToken(@AuthenticationPrincipal User currentUser) {
        return ApiResponse.success("ok", userService.createTelegramLink(currentUser));
    }

    @Operation(operationId = "unlinkTelegram", summary = "Telegram hisobini uzish",
            description = "Joriy foydalanuvchining Telegram ulanishini uzadi.")
    @DeleteMapping("/users/me/telegram")
    public ApiResponse<Void> unlinkTelegram(@AuthenticationPrincipal User currentUser) {
        userService.unlinkTelegram(currentUser);
        return ApiResponse.success("Telegram akkaunt uzildi", null);
    }

    public record TelegramLinkRequest(
            @Schema(description = "Telegram WebApp initData satri", example = "query_id=AAHd...&user=%7B%22id%22%3A123%7D&auth_date=1620000000&hash=...",
                    requiredMode = Schema.RequiredMode.REQUIRED)
            @NotBlank String initData) {}

    @Operation(operationId = "linkTelegram", summary = "Mini App orqali Telegram akkauntni ulash",
            description = "So'rov tanasida imzolangan initData yuboring. Uchta joy band yoki akkaunt boshqa Telegram'ga ulangan bo'lsa, 409 qaytadi.")
    @PostMapping("/users/me/telegram")
    public ApiResponse<UserDto> linkTelegramViaMiniApp(
            @AuthenticationPrincipal User currentUser,
            @Valid @RequestBody TelegramLinkRequest request) {
        long waitTime = rateLimitingService.tryConsumeUserLimit("telegram-link", currentUser.getId(), telegramLinkUserMax, telegramLinkUserWindow);
        if (waitTime > 0) {
            throw new RateLimitException(waitTime);
        }
        return ApiResponse.success("Telegram muvaffaqiyatli ulandi", userService.linkTelegramViaInitData(currentUser, request.initData()));
    }

    @Operation(operationId = "updateCurrentUserProfile", summary = "Profil ma'lumotlarini tahrirlash",
            description = "To'liq ism yoki login nomini yangilaydi. Login nomi band bo'lsa, 409 qaytadi.")
    @PatchMapping("/users/me")
    public ApiResponse<UserDto> updateProfile(
            @AuthenticationPrincipal User currentUser,
            @Valid @RequestBody UpdateProfileRequest request) {
        UserDto updated = userService.updateProfile(currentUser, request);
        return ApiResponse.success("Profil muvaffaqiyatli yangilandi", updated);
    }

    @Operation(operationId = "changePassword", summary = "Parolni o'zgartirish",
            description = "Eski parolni tekshirib, yangi parol o'rnatadi (kamida 8 ta belgi, bitta bosh harf va raqam, UTF-8 da ko'pi bilan 72 bayt). Barcha sessiyalar yakunlanadi; yangi parol yoki tasdiqlangan kanal bilan qayta kiring.")
    @PostMapping("/users/me/change-password")
    public ApiResponse<Void> changePassword(
            @AuthenticationPrincipal User currentUser,
            @Valid @RequestBody ChangePasswordRequest request) {
        userService.changePassword(currentUser, request);
        return ApiResponse.success("Parol muvaffaqiyatli o‘zgartirildi. Qayta kiring", null);
    }
}
