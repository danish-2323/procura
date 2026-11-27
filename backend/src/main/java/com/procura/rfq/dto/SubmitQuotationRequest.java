package com.procura.rfq.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.util.List;

@Data
public class SubmitQuotationRequest {

    @NotNull(message = "RFQ ID is required")
    private Long rfqId;

    @NotEmpty(message = "At least one quotation item is required")
    @Valid
    private List<SubmitQuotationItemRequest> items;
}
