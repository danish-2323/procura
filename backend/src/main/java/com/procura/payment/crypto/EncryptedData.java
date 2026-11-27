package com.procura.payment.crypto;

public record EncryptedData(
    String ciphertextBase64,
    String ivBase64,
    String keyId
) {}
