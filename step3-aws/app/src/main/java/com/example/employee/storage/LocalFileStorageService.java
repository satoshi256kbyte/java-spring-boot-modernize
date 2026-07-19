package com.example.employee.storage;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;

import com.example.employee.config.StorageProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;

@Service
@Profile("local")
public class LocalFileStorageService implements FileStorageService {

    private static final Logger LOGGER = LoggerFactory.getLogger(LocalFileStorageService.class);

    private final Path rootLocation;

    public LocalFileStorageService(StorageProperties storageProperties) {
        this.rootLocation = Paths.get(storageProperties.getLocalPath());
        try {
            Files.createDirectories(rootLocation);
        } catch (IOException e) {
            throw new RuntimeException("Could not create upload directory", e);
        }
    }

    @Override
    public void store(String key, InputStream inputStream, String contentType, long size) {
        LOGGER.info("Storing file locally: {}", key);
        try {
            Path targetPath = rootLocation.resolve(key);
            Files.createDirectories(targetPath.getParent());
            Files.copy(inputStream, targetPath, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            throw new RuntimeException("Failed to store file: " + key, e);
        }
    }

    @Override
    public InputStream load(String key) {
        LOGGER.info("Loading file locally: {}", key);
        try {
            Path filePath = rootLocation.resolve(key);
            return Files.newInputStream(filePath);
        } catch (IOException e) {
            throw new RuntimeException("Failed to load file: " + key, e);
        }
    }

    @Override
    public void delete(String key) {
        LOGGER.info("Deleting file locally: {}", key);
        try {
            Path filePath = rootLocation.resolve(key);
            Files.deleteIfExists(filePath);
        } catch (IOException e) {
            throw new RuntimeException("Failed to delete file: " + key, e);
        }
    }

    @Override
    public boolean exists(String key) {
        Path filePath = rootLocation.resolve(key);
        return Files.exists(filePath);
    }
}
