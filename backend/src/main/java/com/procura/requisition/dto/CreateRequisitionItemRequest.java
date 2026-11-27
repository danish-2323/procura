package com.procura.requisition.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;

public record CreateRequisitionItemRequest(
    @NotNull(message = "Category ID is required")
    Long categoryId,

    Long catalogItemId,

    @NotBlank(message = "Item name is required")
    String name,

    @NotNull(message = "Quantity is required")
    @Min(value = 1, message = "Quantity must be at least 1")
    Integer quantity,

    @NotNull(message = "Estimated price is required")
    @DecimalMin(value = "0.00", message = "Estimated price cannot be negative")
    BigDecimal estimatedPrice
) {}
