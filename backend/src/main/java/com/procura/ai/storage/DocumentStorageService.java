package com.procura.ai.storage;

import java.io.InputStream;

public interface DocumentStorageService {
    String storeDocument(String documentUuid, String originalFilename, byte[] content);
    byte[] retrieveDocument(String storagePath);
    void deleteDocument(String storagePath);
}
