package com.xub.controller;

import com.xub.dto.ApiResponse;
import com.xub.exception.ResourceNotFoundException;
import com.xub.model.FileUpload;
import com.xub.model.User;
import com.xub.repository.UserRepository;
import com.xub.service.StorageService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/files")
@RequiredArgsConstructor
public class FileController {

    private final StorageService storageService;
    private final UserRepository userRepository;

    @PostMapping(value = "/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ApiResponse<Map<String, Object>>> uploadFile(
            Authentication auth,
            @RequestParam("file") MultipartFile file,
            @RequestParam(value = "category", defaultValue = "project-docs") String category,
            @RequestParam(value = "projectId", required = false) Long projectId) {
        User user = userRepository.findByEmail(auth.getName())
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));

        FileUpload saved = storageService.storeFile(user.getId(), projectId, category, file);
        return ResponseEntity.ok(ApiResponse.success("File uploaded", Map.of(
                "id", saved.getId(),
                "originalFilename", saved.getOriginalFilename(),
                "contentType", saved.getContentType(),
                "fileSize", saved.getFileSize(),
                "url", "/api/files/" + saved.getId() + "/download",
                "createdAt", saved.getCreatedAt().toString())));
    }

    @GetMapping("/{id}/download")
    public ResponseEntity<byte[]> downloadFile(@PathVariable Long id) {
        FileUpload meta = storageService.getMetadata(id);
        byte[] content = storageService.loadFileBytes(meta);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(meta.getContentType()))
                .header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=\"" + meta.getOriginalFilename() + "\"")
                .body(content);
    }

    @GetMapping("/project/{projectId}")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> getProjectFiles(@PathVariable Long projectId) {
        List<Map<String, Object>> files = storageService.getProjectFiles(projectId).stream()
                .map(f -> Map.<String, Object>of(
                        "id", f.getId(),
                        "originalFilename", f.getOriginalFilename(),
                        "category", f.getCategory(),
                        "contentType", f.getContentType(),
                        "fileSize", f.getFileSize(),
                        "url", "/api/files/" + f.getId() + "/download",
                        "createdAt", f.getCreatedAt().toString()))
                .toList();
        return ResponseEntity.ok(ApiResponse.success(files));
    }
}

