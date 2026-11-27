package com.procura.payment.crypto;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import javax.crypto.Cipher;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.Base64;

/**
 * BankAccountEncryptionService
 * Implements authenticated AES-256-GCM encryption with 96-bit unique random IV/nonce.
 * Ensures zero plaintext bank accounts stored at rest.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class BankAccountEncryptionService {

    private static final String ALGORITHM = "AES/GCM/NoPadding";
    private static final int GCM_TAG_LENGTH_BITS = 128;
    private static final int GCM_IV_LENGTH_BYTES = 12; // 96 bits standard for GCM

    private final KeyManagementService keyManagementService;
    private final SecureRandom secureRandom = new SecureRandom();

    public EncryptedData encrypt(String plaintext) {
        if (plaintext == null || plaintext.isBlank()) {
            return new EncryptedData(null, null, null);
        }

        try {
            String activeKeyId = keyManagementService.getActiveKeyId();
            SecretKey secretKey = keyManagementService.getEncryptionKey(activeKeyId);

            byte[] iv = new byte[GCM_IV_LENGTH_BYTES];
            secureRandom.nextBytes(iv);

            Cipher cipher = Cipher.getInstance(ALGORITHM);
            GCMParameterSpec spec = new GCMParameterSpec(GCM_TAG_LENGTH_BITS, iv);
            cipher.init(Cipher.ENCRYPT_MODE, secretKey, spec);

            byte[] ciphertext = cipher.doFinal(plaintext.getBytes(StandardCharsets.UTF_8));

            return new EncryptedData(
                Base64.getEncoder().encodeToString(ciphertext),
                Base64.getEncoder().encodeToString(iv),
                activeKeyId
            );
        } catch (Exception e) {
            log.error("Failed to encrypt bank account identifier", e);
            throw new IllegalStateException("Bank account encryption failed", e);
        }
    }

    public String decrypt(EncryptedData encryptedData) {
        if (encryptedData == null || encryptedData.ciphertextBase64() == null || encryptedData.ivBase64() == null) {
            return null;
        }

        try {
            SecretKey secretKey = keyManagementService.getEncryptionKey(encryptedData.keyId());
            byte[] iv = Base64.getDecoder().decode(encryptedData.ivBase64());
            byte[] ciphertext = Base64.getDecoder().decode(encryptedData.ciphertextBase64());

            Cipher cipher = Cipher.getInstance(ALGORITHM);
            GCMParameterSpec spec = new GCMParameterSpec(GCM_TAG_LENGTH_BITS, iv);
            cipher.init(Cipher.DECRYPT_MODE, secretKey, spec);

            byte[] plaintextBytes = cipher.doFinal(ciphertext);
            return new String(plaintextBytes, StandardCharsets.UTF_8);
        } catch (Exception e) {
            log.error("Failed to decrypt bank account identifier with key {}", encryptedData.keyId(), e);
            throw new IllegalStateException("Bank account decryption failed", e);
        }
    }
}
