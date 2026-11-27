package com.procura.rfq.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.math.BigDecimal;

@Data
public class SubmitQuotationItemRequest {

    @NotNull(message = "RFQ Item ID is required")
    private Long rfqItemId;

    @NotNull(message = "Unit price is required")
    @DecimalMin(value = "0.01", message = "Unit price must be greater than zero")
    private BigDecimal unitPrice;

    @NotNull(message = "Lead time in days is required")
    @Min(value = 1, message = "Lead time must be at least 1 day")
    private Integer leadTimeDays;
}
