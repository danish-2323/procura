package com.procura.payment.crypto;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * KeyManagementService implementation supporting environment-based master keys,
 * external KMS / HashiCorp Vault compatibility abstraction, and safe development fallback.
 */
@Slf4j
@Service
public class DefaultKeyManagementService implements KeyManagementService {

    private final String activeKeyId;
    private final Map<String, SecretKey> keyRing = new ConcurrentHashMap<>();

    public DefaultKeyManagementService(
        @Value("${app.security.encryption.active-key-id:procura-bank-key-v1}") String activeKeyId,
        @Value("${app.security.encryption.master-key:}") String masterKeySecret
    ) {
        this.activeKeyId = activeKeyId;
        SecretKey secretKey = deriveKey(masterKeySecret, activeKeyId);
        keyRing.put(activeKeyId, secretKey);
        log.info("KeyManagementService initialized with active key ID: {}", activeKeyId);
    }

    @Override
    public SecretKey getEncryptionKey(String keyId) {
        SecretKey key = keyRing.get(keyId);
        if (key == null) {
            // For rotated or fallback keys in dev/test, derive consistently
            key = deriveKey("", keyId);
            keyRing.put(keyId, key);
        }
        return key;
    }

    @Override
    public String getActiveKeyId() {
        return activeKeyId;
    }

    private SecretKey deriveKey(String masterKeySecret, String keyId) {
        try {
            MessageDigest sha256 = MessageDigest.getInstance("SHA-256");
            String seed = (masterKeySecret != null && !masterKeySecret.isBlank())
                ? masterKeySecret + ":" + keyId
                : "PROCURA_DEV_SECRET_SALT_2026:" + keyId;
            byte[] keyBytes = sha256.digest(seed.getBytes(StandardCharsets.UTF_8));
            return new SecretKeySpec(keyBytes, "AES");
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 algorithm not available", e);
        }
    }
}
