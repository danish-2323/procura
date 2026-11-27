package com.procura.supplier.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.time.LocalDate;

@Data
public class UploadDocumentRequest {

    @NotBlank(message = "Document type is required")
    private String type;

    @NotBlank(message = "Storage key is required")
    private String storageKey;

    @NotNull(message = "Expiry date is required")
    private LocalDate expiresOn;
}
