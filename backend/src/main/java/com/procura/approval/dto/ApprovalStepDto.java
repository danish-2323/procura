package com.procura.approval.dto;

import com.procura.approval.domain.ApprovalStep;
import com.procura.approval.domain.ApprovalStepStatus;

import java.time.Instant;

public record ApprovalStepDto(
    Long id,
    Long requisitionId,
    Integer sequence,
    String approverRole,
    Long approverId,
    ApprovalStepStatus status,
    String comment,
    Instant dueAt,
    Instant decidedAt
) {
    public static ApprovalStepDto from(ApprovalStep step) {
        return new ApprovalStepDto(
            step.getId(),
            step.getRequisitionId(),
            step.getSequence(),
            step.getApproverRole(),
            step.getApproverId(),
            step.getStatus(),
            step.getComment(),
            step.getDueAt(),
            step.getDecidedAt()
        );
    }
}
