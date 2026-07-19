package com.example.employee.service;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

@Service
public class PhotoStorageService {

    private static final Logger LOGGER = LoggerFactory.getLogger(PhotoStorageService.class);

    private static final List<String> ALLOWED_CONTENT_TYPES =
            List.of("image/jpeg", "image/png", "image/webp");

    private final String uploadDir;

    public PhotoStorageService(@Value("${app.upload.dir}") String uploadDir) {
        this.uploadDir = uploadDir;
    }

    public String store(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("アップロードされた写真が空です");
        }
        if (!ALLOWED_CONTENT_TYPES.contains(file.getContentType())) {
            throw new IllegalArgumentException(
                    "対応していないファイル形式です（jpg/png/webpのみ）: " + file.getContentType());
        }

        try {
            Path dir = Paths.get(uploadDir);
            Files.createDirectories(dir);

            String extension = extractExtension(file.getOriginalFilename());
            String photoKey = UUID.randomUUID() + extension;
            Path target = dir.resolve(photoKey);

            file.transferTo(target);
            LOGGER.info("写真を保存しました: {}", photoKey);
            return photoKey;
        } catch (IOException e) {
            throw new RuntimeException("写真の保存に失敗しました", e);
        }
    }

    public InputStream load(String photoKey) {
        try {
            Path target = Paths.get(uploadDir).resolve(photoKey);
            return Files.newInputStream(target);
        } catch (IOException e) {
            throw new RuntimeException("写真の読み込みに失敗しました: " + photoKey, e);
        }
    }

    public void delete(String photoKey) {
        if (photoKey == null) {
            return;
        }
        try {
            Files.deleteIfExists(Paths.get(uploadDir).resolve(photoKey));
        } catch (IOException e) {
            LOGGER.warn("写真の削除に失敗しました: {}", photoKey, e);
        }
    }

    private String extractExtension(String originalFilename) {
        if (originalFilename == null || !originalFilename.contains(".")) {
            return "";
        }
        return originalFilename.substring(originalFilename.lastIndexOf('.'));
    }
}
