package com.example.employee.storage;

import java.io.InputStream;

import com.example.employee.config.StorageProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.HeadObjectRequest;
import software.amazon.awssdk.services.s3.model.NoSuchKeyException;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;

@Service
@Profile("aws")
public class S3FileStorageService implements FileStorageService {

    private static final Logger LOGGER = LoggerFactory.getLogger(S3FileStorageService.class);

    private final S3Client s3Client;

    private final String bucketName;

    public S3FileStorageService(S3Client s3Client, StorageProperties storageProperties) {
        this.s3Client = s3Client;
        this.bucketName = storageProperties.getS3Bucket();
    }

    @Override
    public void store(String key, InputStream inputStream, String contentType, long size) {
        LOGGER.info("Uploading file to S3: bucket={}, key={}", bucketName, key);
        PutObjectRequest request = PutObjectRequest.builder()
                .bucket(bucketName)
                .key(key)
                .contentType(contentType)
                .build();
        s3Client.putObject(request, RequestBody.fromInputStream(inputStream, size));
    }

    @Override
    public InputStream load(String key) {
        LOGGER.info("Downloading file from S3: bucket={}, key={}", bucketName, key);
        GetObjectRequest request = GetObjectRequest.builder()
                .bucket(bucketName)
                .key(key)
                .build();
        return s3Client.getObject(request);
    }

    @Override
    public void delete(String key) {
        LOGGER.info("Deleting file from S3: bucket={}, key={}", bucketName, key);
        DeleteObjectRequest request = DeleteObjectRequest.builder()
                .bucket(bucketName)
                .key(key)
                .build();
        s3Client.deleteObject(request);
    }

    @Override
    public boolean exists(String key) {
        try {
            HeadObjectRequest request = HeadObjectRequest.builder()
                    .bucket(bucketName)
                    .key(key)
                    .build();
            s3Client.headObject(request);
            return true;
        } catch (NoSuchKeyException e) {
            return false;
        }
    }
}
