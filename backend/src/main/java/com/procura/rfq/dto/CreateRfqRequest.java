package com.procura.rfq.dto;

import jakarta.validation.constraints.Future;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.time.Instant;
import java.util.List;

@Data
public class CreateRfqRequest {

    @NotNull(message = "Requisition ID is required")
    private Long requisitionId;

    @NotNull(message = "Deadline is required")
    @Future(message = "Deadline must be in the future")
    private Instant deadline;

    private List<Long> initialSupplierIds;
}
