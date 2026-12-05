package com.taskcenter.controller;

import com.taskcenter.dto.AddContactRequest;
import com.taskcenter.dto.ApiResponse;
import com.taskcenter.dto.ChatUserDto;
import com.taskcenter.model.User;
import com.taskcenter.service.ContactService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@Tag(name = "Contacts", description = "Shaxsiy kontaktlar va ularning faollik holati")
@SecurityRequirement(name = "bearerAuth")
@RestController
@RequestMapping("/api/contacts")
public class ContactController {

    private final ContactService contactService;

    public ContactController(ContactService contactService) {
        this.contactService = contactService;
    }

    @Operation(
            operationId = "getMyContacts",
            summary = "Shaxsiy kontaktlar ro'yxatini olish",
            description = "Saqlangan kontaktlarni onlayn holati va oxirgi faollik vaqti bilan qaytaradi."
    )
    @GetMapping
    public ApiResponse<List<ChatUserDto>> getContacts(@AuthenticationPrincipal User currentUser) {
        List<ChatUserDto> contacts = contactService.getContacts(currentUser.getId());
        return ApiResponse.success("ok", contacts);
    }

    @Operation(
            operationId = "addContact",
            summary = "Shaxsiy kontakt qo'shish",
            description = "Foydalanuvchini login nomi yoki email orqali qo'shadi. Kontakt avval qo'shilgan bo'lsa, 409 qaytadi."
    )
    @PostMapping
    public ApiResponse<ChatUserDto> addContact(
            @AuthenticationPrincipal User currentUser,
            @Valid @RequestBody AddContactRequest request) {
        ChatUserDto contact = contactService.addContact(currentUser, request);
        return ApiResponse.success("Kontakt muvaffaqiyatli qo'shildi", contact);
    }

    @Operation(
            operationId = "deleteContact",
            summary = "Shaxsiy kontaktni o'chirish",
            description = "Kontaktni joriy foydalanuvchi ro'yxatidan o'chiradi. Kontakt ro'yxatda bo'lmasa ham, 200 qaytadi."
    )
    @DeleteMapping("/{contactUserId}")
    public ApiResponse<Void> deleteContact(
            @AuthenticationPrincipal User currentUser,
            @Parameter(description = "O'chirilayotgan kontaktning foydalanuvchi ID si", example = "550e8400-e29b-41d4-a716-446655440000")
            @PathVariable String contactUserId) {
        contactService.deleteContact(currentUser, contactUserId);
        return ApiResponse.success("Kontakt o'chirildi", null);
    }
}
