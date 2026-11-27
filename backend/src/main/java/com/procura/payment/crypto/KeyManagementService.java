package com.procura.payment.crypto;

import javax.crypto.SecretKey;

public interface KeyManagementService {
    SecretKey getEncryptionKey(String keyId);
    String getActiveKeyId();
}
