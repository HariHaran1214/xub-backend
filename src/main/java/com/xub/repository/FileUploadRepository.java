package com.xub.repository;

import com.xub.model.FileUpload;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface FileUploadRepository extends JpaRepository<FileUpload, Long> {
    List<FileUpload> findByProject_IdOrderByCreatedAtDesc(Long projectId);

    List<FileUpload> findByUploader_IdOrderByCreatedAtDesc(Long uploaderId);

    Optional<FileUpload> findByStorageKey(String storageKey);
}

