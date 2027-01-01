package com.taskcenter.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.taskcenter.model.User;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.*;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class UserDto {
    @Schema(description = "Vazifa va izoh uchun operationId qo‘llab-quvvatlanadi")
    private Boolean writeOperations;

    @Schema(description = "Foydalanuvchi identifikatori",
            example = "a1b2c3d4-e5f6-7890-abcd-ef1234567890", requiredMode = Schema.RequiredMode.REQUIRED)
    private String id;

    @Schema(description = "Foydalanuvchi login nomi", example = "elshod", requiredMode = Schema.RequiredMode.REQUIRED)
    private String name;

    @Schema(description = "Foydalanuvchining to'liq ismi. Ism belgilanmagan bo'lsa, login nomi qaytadi.",
            example = "Elshod Karimov", requiredMode = Schema.RequiredMode.REQUIRED)
    private String fullName;

    @Schema(description = "Foydalanuvchi email manzili", example = "elshod@example.com", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
    private String email;

    @Schema(description = "Tizim roli. USER - oddiy foydalanuvchi, ADMIN - administrator.",
            example = "USER", requiredMode = Schema.RequiredMode.NOT_REQUIRED, allowableValues = {"USER", "ADMIN"})
    private String role;

    @Schema(description = "Foydalanuvchi ishchi maydonga allaqachon a'zo bo'lsa true",
            example = "true", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
    private Boolean isAdded;

    @Schema(description = "Foydalanuvchiga biriktirilgan vazifalar soni", example = "15", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
    private Long taskCount;

    @Schema(description = "Biriktirilgan vazifalar soniga qarab beriladigan unvon",
            example = "O'zimizning bola", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
    private String statusNickname;

    @Schema(description = "Joriy foydalanuvchining Telegram hisobi ulangan bo'lsa true",
            example = "true", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
    private Boolean telegramLinked;

    @Schema(description = "Foydalanuvchi avatari havolasi",
            example = "https://example.com/avatar.png", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
    private String avatarUrl;

    private Long accountNumber;

    /** Only populated for the signed-in user's own profile. */
    private Boolean credentialsConfigured;

    public static String calculateStatusNickname(long count) {
        if (count <= 0) return "Begona bola";
        if (count <= 10) return "Do'konga chopuvchi";
        if (count <= 25) return "O'zimizning bola";
        if (count <= 50) return "Ishongan tog'imiz";
        if (count <= 100) return "Ko'cha ko'rgan";
        if (count <= 200) return "Okaxon";
        return "Choyxona oqsoqoli";
    }

    public static UserDto fromEntity(User user) {
        if (user == null) return null;
        return UserDto.builder()
                .id(user.getId())
                .accountNumber(user.getAccountNumber())
                .name(user.getName())
                .fullName(user.getFullName() != null ? user.getFullName() : user.getName())
                .email(user.getEmail())
                .role(user.getRole() != null ? user.getRole().name() : null)
                .build();
    }

    public static UserDto fromEntity(User user, long taskCount) {
        UserDto dto = fromEntity(user);
        dto.setTaskCount(taskCount);
        dto.setStatusNickname(calculateStatusNickname(taskCount));
        return dto;
    }

    public static UserDto fromEntity(User user, boolean isAdded) {
        UserDto dto = fromEntity(user);
        dto.setIsAdded(isAdded);
        return dto;
    }
}
