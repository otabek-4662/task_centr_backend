package com.taskcenter.controller;

import com.taskcenter.dto.ApiResponse;
import com.taskcenter.dto.FileUploadResponse;
import com.taskcenter.model.User;
import com.taskcenter.service.ChatFiles;
import com.taskcenter.service.storage.FileStorageService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;


@RestController
@RequestMapping("/api/files")
@Tag(name = "Fayllar (Files)", description = "Fayllarni yuklash va olish API lari")
public class FileController {

    private final FileStorageService fileStorageService;

    private final ChatFiles files;

    public FileController(FileStorageService fileStorageService, ChatFiles files) {
        this.files = files;
        this.fileStorageService = fileStorageService;
    }

    @PostMapping(value = "/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(
            operationId = "uploadGeneralFile",
            summary = "Fayl yuklash (xabar biriktirmasi uchun)",
            description = "Chat yoki boshqa joylarda biriktirish uchun fayl yuklaydi va saqlangan fayl havolasi hamda thumbnail ma'lumotlarini qaytaradi."
    )
    public ResponseEntity<ApiResponse<FileUploadResponse>> uploadFile(
            @io.swagger.v3.oas.annotations.Parameter(description = "Yuklanadigan fayl (rasm, hujjat va h.k.)", required = true)
            @RequestParam("file") MultipartFile file, @AuthenticationPrincipal User user) {

        FileUploadResponse response = files.upload(file, user.getId());
        return ResponseEntity.ok(ApiResponse.success("Fayl muvaffaqiyatli yuklandi", response));
    }

    @GetMapping("/{fileName:.+}")
    @Operation(
            operationId = "downloadGeneralFile",
            summary = "Faylni yuklab olish yoki ko'rish",
            description = "Fayl nomi orqali saqlangan faylni to'g'ridan-to'g'ri ko'rish yoki yuklab olish imkonini beradi."
    )
    public ResponseEntity<Resource> downloadFile(
            @io.swagger.v3.oas.annotations.Parameter(description = "Yuklab olinadigan fayl nomi (kengaytmasi bilan)", example = "image123.png")
            @PathVariable String fileName, @AuthenticationPrincipal User user) {
        return serveChatAttachment(fileName, user);
    }

    @GetMapping("/chat-attachments/{fileName:.+}")
    @Operation(
            operationId = "downloadChatAttachmentFile",
            summary = "Chat biriktirmasini yuklab olish yoki ko'rish",
            description = "Chat-attachments katalogidagi faylni local, db yoki s3 xotiradan qaytaradi."
    )
    public ResponseEntity<Resource> downloadChatAttachment(
            @io.swagger.v3.oas.annotations.Parameter(description = "Yuklab olinadigan fayl nomi", example = "image123.png")
            @PathVariable String fileName, @AuthenticationPrincipal User user) {
        return serveChatAttachment(fileName, user);
    }


    private ResponseEntity<Resource> serveChatAttachment(String fileName, User user) {
        files.requireRead(fileName, user.getId());
        Resource resource = fileStorageService.loadFileAsResource("chat-attachments/" + fileName);
        return ResponseEntity.ok()
                .cacheControl(org.springframework.http.CacheControl.noStore())
                .contentType(MediaType.APPLICATION_OCTET_STREAM)
                .header("X-Content-Type-Options", "nosniff")
                .header(HttpHeaders.CONTENT_DISPOSITION, org.springframework.http.ContentDisposition.attachment()
                        .filename(fileName, java.nio.charset.StandardCharsets.UTF_8).build().toString())
                .body(resource);
    }
}
