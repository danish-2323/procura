package com.procura.requisition.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.FutureOrPresent;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

import java.time.LocalDate;
import java.util.List;

public record CreateRequisitionRequest(
    @NotNull(message = "Department ID is required")
    Long departmentId,

    @NotBlank(message = "Justification is required")
    String justification,

    @NotNull(message = "Needed by date is required")
    @FutureOrPresent(message = "Needed by date must be today or in the future")
    LocalDate neededBy,

    @NotEmpty(message = "Requisition must contain at least one item")
    @Valid
    List<CreateRequisitionItemRequest> items
) {}
