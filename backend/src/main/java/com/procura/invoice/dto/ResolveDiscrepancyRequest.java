package com.procura.invoice.dto;

import jakarta.validation.constraints.NotBlank;

public record ResolveDiscrepancyRequest(
    @NotBlank String justification
) {}
