package com.procura.requisition.dto;

import com.procura.approval.dto.ApprovalStepDto;
import com.procura.requisition.domain.Requisition;
import com.procura.requisition.domain.RequisitionStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

public record RequisitionDto(
    Long id,
    String requisitionNumber,
    Long requesterId,
    String requesterName,
    String requesterEmail,
    Long departmentId,
    String departmentName,
    RequisitionStatus status,
    BigDecimal totalAmount,
    String currency,
    String justification,
    LocalDate neededBy,
    Long version,
    List<RequisitionItemDto> items,
    List<ApprovalStepDto> approvalSteps,
    Instant createdAt,
    Instant updatedAt
) {
    public static RequisitionDto from(Requisition req, List<ApprovalStepDto> steps) {
        return new RequisitionDto(
            req.getId(),
            req.getRequisitionNumber(),
            req.getRequester() != null ? req.getRequester().getId() : null,
            req.getRequester() != null ? req.getRequester().getFullName() : null,
            req.getRequester() != null ? req.getRequester().getEmail() : null,
            req.getDepartment() != null ? req.getDepartment().getId() : null,
            req.getDepartment() != null ? req.getDepartment().getName() : null,
            req.getStatus(),
            req.getTotalAmount(),
            req.getCurrency(),
            req.getJustification(),
            req.getNeededBy(),
            req.getVersion(),
            req.getItems() != null ? req.getItems().stream().map(RequisitionItemDto::from).toList() : List.of(),
            steps != null ? steps : List.of(),
            req.getCreatedAt(),
            req.getUpdatedAt()
        );
    }
}
