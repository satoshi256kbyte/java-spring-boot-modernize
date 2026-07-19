package com.example.employee.service;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.web.MockMultipartFile;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PhotoStorageServiceTest {

    @TempDir
    Path tempDir;

    private PhotoStorageService photoStorageService;

    @BeforeEach
    void setUp() {
        photoStorageService = new PhotoStorageService(tempDir.toString());
    }

    @Test
    @DisplayName("写真を保存してキーを取得できる")
    void store() throws IOException {
        MockMultipartFile file = new MockMultipartFile(
                "photo", "face.png", "image/png", "dummy-content".getBytes());

        String photoKey = photoStorageService.store(file);

        assertThat(photoKey).endsWith(".png");
        assertThat(Files.exists(tempDir.resolve(photoKey))).isTrue();
    }

    @Test
    @DisplayName("保存した写真を読み込める")
    void load() throws IOException {
        MockMultipartFile file = new MockMultipartFile(
                "photo", "face.png", "image/png", "dummy-content".getBytes());
        String photoKey = photoStorageService.store(file);

        try (InputStream in = photoStorageService.load(photoKey)) {
            assertThat(in.readAllBytes()).isEqualTo("dummy-content".getBytes());
        }
    }

    @Test
    @DisplayName("写真を削除できる")
    void delete() {
        MockMultipartFile file = new MockMultipartFile(
                "photo", "face.png", "image/png", "dummy-content".getBytes());
        String photoKey = photoStorageService.store(file);

        photoStorageService.delete(photoKey);

        assertThat(Files.exists(tempDir.resolve(photoKey))).isFalse();
    }

    @Test
    @DisplayName("許可されていない形式のファイルは保存できない")
    void storeRejectsInvalidContentType() {
        MockMultipartFile file = new MockMultipartFile(
                "photo", "note.txt", "text/plain", "dummy-content".getBytes());

        assertThatThrownBy(() -> photoStorageService.store(file))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("対応していないファイル形式");
    }

    @Test
    @DisplayName("空のファイルは保存できない")
    void storeRejectsEmptyFile() {
        MockMultipartFile file = new MockMultipartFile(
                "photo", "face.png", "image/png", new byte[0]);

        assertThatThrownBy(() -> photoStorageService.store(file))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("空です");
    }
}
