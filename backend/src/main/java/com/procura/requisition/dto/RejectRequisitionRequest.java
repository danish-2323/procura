package com.procura.requisition.dto;

import jakarta.validation.constraints.NotBlank;

public record RejectRequisitionRequest(
    Integer sequence,

    @NotBlank(message = "Rejection reason is required")
    String reason
) {}
