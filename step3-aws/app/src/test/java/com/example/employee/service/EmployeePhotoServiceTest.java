package com.example.employee.service;

import com.example.employee.storage.FileStorageService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class EmployeePhotoServiceTest {

    @Mock
    private FileStorageService fileStorageService;

    @InjectMocks
    private EmployeePhotoService employeePhotoService;

    @Test
    @DisplayName("写真を保存すると生成したキーでFileStorageServiceに委譲する")
    void store() {
        MockMultipartFile file = new MockMultipartFile(
                "photo", "face.png", "image/png", "dummy-content".getBytes());

        String key = employeePhotoService.store(file);

        assertThat(key).startsWith("employee-photos/").endsWith(".png");

        ArgumentCaptor<String> keyCaptor = ArgumentCaptor.forClass(String.class);
        verify(fileStorageService).store(keyCaptor.capture(), any(), eq("image/png"), anyLong());
        assertThat(keyCaptor.getValue()).isEqualTo(key);
    }

    @Test
    @DisplayName("許可されていない形式のファイルは保存できない")
    void storeRejectsInvalidContentType() {
        MockMultipartFile file = new MockMultipartFile(
                "photo", "note.txt", "text/plain", "dummy-content".getBytes());

        assertThatThrownBy(() -> employeePhotoService.store(file))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("対応していないファイル形式");
    }

    @Test
    @DisplayName("空のファイルは保存できない")
    void storeRejectsEmptyFile() {
        MockMultipartFile file = new MockMultipartFile(
                "photo", "face.png", "image/png", new byte[0]);

        assertThatThrownBy(() -> employeePhotoService.store(file))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("空です");
    }

    @Test
    @DisplayName("存在するキーのみ削除を委譲する")
    void deleteOnlyWhenExists() {
        when(fileStorageService.exists("employee-photos/abc.png")).thenReturn(true);

        employeePhotoService.delete("employee-photos/abc.png");

        verify(fileStorageService).delete("employee-photos/abc.png");
    }

    @Test
    @DisplayName("存在しないキーは削除を委譲しない")
    void deleteSkipsWhenNotExists() {
        when(fileStorageService.exists("employee-photos/missing.png")).thenReturn(false);

        employeePhotoService.delete("employee-photos/missing.png");

        verify(fileStorageService, never()).delete(any());
    }
}
