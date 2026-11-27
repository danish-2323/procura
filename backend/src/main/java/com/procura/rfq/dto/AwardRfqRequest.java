package com.procura.rfq.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class AwardRfqRequest {

    @NotNull(message = "Quotation ID is required")
    private Long quotationId;

    private String justification;
}
