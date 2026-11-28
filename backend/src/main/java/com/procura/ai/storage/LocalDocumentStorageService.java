package com.procura.ai.storage;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.UUID;

/**
 * Local filesystem implementation of DocumentStorageService.
 * Sanitizes file paths, prevents directory traversal, and enforces isolated folder storage.
 */
@Slf4j
@Service
public class LocalDocumentStorageService implements DocumentStorageService {

    private final Path rootDir;

    public LocalDocumentStorageService(
        @Value("${app.storage.local-dir:target/document-storage}") String storageDir
    ) {
        this.rootDir = Paths.get(storageDir).toAbsolutePath().normalize();
        try {
            Files.createDirectories(this.rootDir);
            log.info("Initialized LocalDocumentStorageService at: {}", this.rootDir);
        } catch (IOException e) {
            throw new IllegalStateException("Failed to create root storage directory: " + this.rootDir, e);
        }
    }

    @Override
    public String storeDocument(String documentUuid, String originalFilename, byte[] content) {
        if (content == null || content.length == 0) {
            throw new IllegalArgumentException("Cannot store empty content");
        }

        // Sanitize filename and prevent directory traversal
        String safeName = (originalFilename != null) ? originalFilename.replaceAll("[^a-zA-Z0-9._-]", "_") : "doc.bin";
        String uniqueFileName = documentUuid + "_" + safeName;
        Path targetPath = rootDir.resolve(uniqueFileName).normalize();

        if (!targetPath.startsWith(rootDir)) {
            throw new SecurityException("Directory traversal attack detected");
        }

        try {
            Files.write(targetPath, content);
            return targetPath.toString();
        } catch (IOException e) {
            throw new IllegalStateException("Failed to write document content", e);
        }
    }

    @Override
    public byte[] retrieveDocument(String storagePath) {
        if (storagePath == null || storagePath.isBlank()) {
            return new byte[0];
        }
        Path path = Paths.get(storagePath).normalize();
        if (!path.startsWith(rootDir)) {
            throw new SecurityException("Unauthorized access to file path outside storage root");
        }
        if (!Files.exists(path)) {
            throw new IllegalArgumentException("Document file not found at: " + storagePath);
        }
        try {
            return Files.readAllBytes(path);
        } catch (IOException e) {
            throw new IllegalStateException("Failed to read document bytes", e);
        }
    }

    @Override
    public void deleteDocument(String storagePath) {
        if (storagePath == null || storagePath.isBlank()) {
            return;
        }
        Path path = Paths.get(storagePath).normalize();
        if (path.startsWith(rootDir) && Files.exists(path)) {
            try {
                Files.delete(path);
            } catch (IOException e) {
                log.warn("Failed to delete document at {}: {}", storagePath, e.getMessage());
            }
        }
    }
}
