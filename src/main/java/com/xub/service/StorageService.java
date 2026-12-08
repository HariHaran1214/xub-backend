package com.xub.service;

import com.xub.exception.BadRequestException;
import com.xub.exception.ResourceNotFoundException;
import com.xub.model.FileUpload;
import com.xub.model.Project;
import com.xub.model.User;
import com.xub.repository.FileUploadRepository;
import com.xub.repository.ProjectRepository;
import com.xub.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class StorageService {

    private static final Set<String> ALLOWED_MIME_TYPES = Set.of(
            "application/pdf",
            "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
            "image/png",
            "image/jpeg",
            "video/mp4",
            "text/plain"
    );

    private static final long MAX_FILE_SIZE = 10L * 1024 * 1024; // 10MB

    private final FileUploadRepository fileUploadRepository;
    private final UserRepository userRepository;
    private final ProjectRepository projectRepository;

    @Value("${xub.storage.local-dir}")
    private String localStorageDir;

    @Value("${aws.s3.bucket:}")
    private String s3Bucket;

    @Value("${aws.s3.region:ap-south-1}")
    private String s3Region;

    @Transactional
    public FileUpload storeFile(Long uploaderId, Long projectId, String category, MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new BadRequestException("File cannot be empty");
        }
        if (file.getSize() > MAX_FILE_SIZE) {
            throw new BadRequestException("File exceeds maximum allowed size of 10MB");
        }
        String contentType = file.getContentType() != null ? file.getContentType() : "application/octet-stream";
        if (!ALLOWED_MIME_TYPES.contains(contentType)) {
            throw new BadRequestException("Unsupported file type: " + contentType + ". Allowed: PDF, DOCX, XLSX, PNG, JPG, MP4, TXT");
        }

        User uploader = userRepository.findById(uploaderId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
        Project project = projectId != null ? projectRepository.findById(projectId).orElse(null) : null;

        String cleanCategory = StringUtils.hasText(category) ? category.replaceAll("[^a-zA-Z0-9_-]", "") : "general";
        String originalName = file.getOriginalFilename() != null
                ? Paths.get(file.getOriginalFilename()).getFileName().toString()
                : "upload.bin";
        String storageKey = cleanCategory + "/" + UUID.randomUUID() + "_" + originalName;

        try {
            byte[] bytes = file.getBytes();
            if (StringUtils.hasText(s3Bucket)) {
                try (S3Client s3 = S3Client.builder().region(Region.of(s3Region)).build()) {
                    s3.putObject(
                            PutObjectRequest.builder()
                                    .bucket(s3Bucket)
                                    .key(storageKey)
                                    .contentType(contentType)
                                    .build(),
                            RequestBody.fromBytes(bytes));
                }
            } else {
                Path target = Paths.get(localStorageDir).resolve(storageKey).normalize();
                Files.createDirectories(target.getParent());
                Files.write(target, bytes);
            }
        } catch (IOException e) {
            throw new BadRequestException("Failed to store uploaded file: " + e.getMessage());
        }

        FileUpload record = FileUpload.builder()
                .uploader(uploader)
                .project(project)
                .category(cleanCategory)
                .originalFilename(originalName)
                .contentType(contentType)
                .fileSize(file.getSize())
                .storageKey(storageKey)
                .build();

        return fileUploadRepository.save(record);
    }

    public byte[] loadFileBytes(FileUpload upload) {
        try {
            if (StringUtils.hasText(s3Bucket)) {
                try (S3Client s3 = S3Client.builder().region(Region.of(s3Region)).build()) {
                    return s3.getObjectAsBytes(GetObjectRequest.builder()
                            .bucket(s3Bucket)
                            .key(upload.getStorageKey())
                            .build()).asByteArray();
                }
            }
            Path base = Paths.get(localStorageDir).toAbsolutePath().normalize();
            Path target = base.resolve(upload.getStorageKey()).normalize();
            if (!target.startsWith(base) || !Files.exists(target)) {
                throw new ResourceNotFoundException("File content not found");
            }
            return Files.readAllBytes(target);
        } catch (IOException e) {
            throw new ResourceNotFoundException("Unable to read stored file");
        }
    }

    public FileUpload getMetadata(Long fileId) {
        return fileUploadRepository.findById(fileId)
                .orElseThrow(() -> new ResourceNotFoundException("File not found"));
    }

    public List<FileUpload> getProjectFiles(Long projectId) {
        return fileUploadRepository.findByProject_IdOrderByCreatedAtDesc(projectId);
    }
}

