package com.example.employee.service;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.List;
import java.util.UUID;

import com.example.employee.storage.FileStorageService;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

@Service
public class EmployeePhotoService {

    private static final List<String> ALLOWED_CONTENT_TYPES =
            List.of("image/jpeg", "image/png", "image/webp");

    private final FileStorageService fileStorageService;

    public EmployeePhotoService(FileStorageService fileStorageService) {
        this.fileStorageService = fileStorageService;
    }

    public String store(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("アップロードされた写真が空です");
        }
        if (!ALLOWED_CONTENT_TYPES.contains(file.getContentType())) {
            throw new IllegalArgumentException(
                    "対応していないファイル形式です（jpg/png/webpのみ）: " + file.getContentType());
        }

        String key = "employee-photos/" + UUID.randomUUID() + extractExtension(file.getOriginalFilename());
        try {
            fileStorageService.store(key, file.getInputStream(), file.getContentType(), file.getSize());
        } catch (IOException e) {
            throw new UncheckedIOException("写真の保存に失敗しました", e);
        }
        return key;
    }

    public InputStream load(String photoKey) {
        return fileStorageService.load(photoKey);
    }

    public void delete(String photoKey) {
        if (photoKey == null || !fileStorageService.exists(photoKey)) {
            return;
        }
        fileStorageService.delete(photoKey);
    }

    private String extractExtension(String originalFilename) {
        if (originalFilename == null || !originalFilename.contains(".")) {
            return "";
        }
        return originalFilename.substring(originalFilename.lastIndexOf('.'));
    }
}
