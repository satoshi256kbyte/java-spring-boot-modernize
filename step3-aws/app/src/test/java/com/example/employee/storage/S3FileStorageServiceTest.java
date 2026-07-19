package com.example.employee.storage;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

import com.example.employee.config.StorageProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;
import software.amazon.awssdk.services.s3.model.HeadObjectRequest;
import software.amazon.awssdk.services.s3.model.HeadObjectResponse;
import software.amazon.awssdk.services.s3.model.NoSuchKeyException;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class S3FileStorageServiceTest {

    @Mock
    private S3Client s3Client;

    private S3FileStorageService service;

    @BeforeEach
    void setUp() {
        StorageProperties props = new StorageProperties();
        props.setS3Bucket("test-bucket");
        props.setS3Region("ap-northeast-1");
        service = new S3FileStorageService(s3Client, props);
    }

    @Test
    @DisplayName("ファイルをS3にアップロードできる")
    void store() {
        byte[] content = "test content".getBytes(StandardCharsets.UTF_8);
        InputStream inputStream = new ByteArrayInputStream(content);

        service.store("uploads/test.txt", inputStream, "text/plain", content.length);

        ArgumentCaptor<PutObjectRequest> captor = ArgumentCaptor
                .forClass(PutObjectRequest.class);
        verify(s3Client).putObject(captor.capture(), any(RequestBody.class));

        PutObjectRequest request = captor.getValue();
        assertThat(request.bucket()).isEqualTo("test-bucket");
        assertThat(request.key()).isEqualTo("uploads/test.txt");
        assertThat(request.contentType()).isEqualTo("text/plain");
    }

    @Test
    @DisplayName("ファイルをS3から削除できる")
    void delete() {
        service.delete("uploads/test.txt");

        ArgumentCaptor<DeleteObjectRequest> captor = ArgumentCaptor
                .forClass(DeleteObjectRequest.class);
        verify(s3Client).deleteObject(captor.capture());

        DeleteObjectRequest request = captor.getValue();
        assertThat(request.bucket()).isEqualTo("test-bucket");
        assertThat(request.key()).isEqualTo("uploads/test.txt");
    }

    @Test
    @DisplayName("ファイルの存在確認ができる（存在する場合）")
    void existsTrue() {
        when(s3Client.headObject(any(HeadObjectRequest.class)))
                .thenReturn(HeadObjectResponse.builder().build());

        boolean result = service.exists("uploads/test.txt");

        assertThat(result).isTrue();
    }

    @Test
    @DisplayName("ファイルの存在確認ができる（存在しない場合）")
    void existsFalse() {
        when(s3Client.headObject(any(HeadObjectRequest.class)))
                .thenThrow(NoSuchKeyException.builder().message("Not found").build());

        boolean result = service.exists("uploads/nonexistent.txt");

        assertThat(result).isFalse();
    }
}
