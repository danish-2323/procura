package com.procura.approval.service;

import com.procura.approval.domain.ApprovalRule;
import com.procura.approval.domain.ApprovalStep;
import com.procura.approval.domain.ApprovalStepStatus;
import com.procura.approval.dto.ApprovalResolutionResult;
import com.procura.approval.dto.ApprovalStepDto;
import com.procura.approval.repo.ApprovalRuleRepository;
import com.procura.approval.repo.ApprovalStepRepository;
import com.procura.shared.exception.BusinessRuleException;
import com.procura.shared.exception.ResourceNotFoundException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
public class ApprovalService {

    private final ApprovalRuleRepository approvalRuleRepository;
    private final ApprovalStepRepository approvalStepRepository;

    private static final int DEFAULT_DUE_HOURS = 48;

    @Transactional
    public List<ApprovalStepDto> generateApprovalChain(Long requisitionId, Long departmentId, BigDecimal totalAmount) {
        List<ApprovalRule> rules = approvalRuleRepository.findApplicableRules(totalAmount, departmentId);

        if (rules.isEmpty()) {
            // Default rule fallback: Department Manager
            rules = List.of(ApprovalRule.builder()
                .minAmount(BigDecimal.ZERO)
                .maxAmount(new BigDecimal("999999999.99"))
                .sequence(1)
                .approverRole("DEPARTMENT_MANAGER")
                .build());
        }

        Instant dueAt = Instant.now().plus(DEFAULT_DUE_HOURS, ChronoUnit.HOURS);
        List<ApprovalStep> steps = rules.stream().map(rule -> ApprovalStep.builder()
            .requisitionId(requisitionId)
            .sequence(rule.getSequence())
            .approverRole(rule.getApproverRole())
            .status(ApprovalStepStatus.PENDING)
            .dueAt(dueAt)
            .build()
        ).toList();

        List<ApprovalStep> saved = approvalStepRepository.saveAll(steps);
        return saved.stream().map(ApprovalStepDto::from).toList();
    }

    @Transactional(readOnly = true)
    public List<ApprovalStepDto> getStepsForRequisition(Long requisitionId) {
        return approvalStepRepository.findByRequisitionIdOrderBySequenceAsc(requisitionId).stream()
            .map(ApprovalStepDto::from)
            .toList();
    }

    /**
     * BR-04: Approval steps must be completed in sequence.
     * BR-05: Approver cannot approve same step twice / concurrent resolution.
     */
    @Transactional
    public ApprovalResolutionResult approveStep(
        Long requisitionId,
        Integer requestedSequence,
        Long currentUserId,
        String currentUserRole,
        String comment
    ) {
        List<ApprovalStep> allSteps = approvalStepRepository.findByRequisitionIdOrderBySequenceAsc(requisitionId);
        if (allSteps.isEmpty()) {
            throw new ResourceNotFoundException("Approval steps for requisition", requisitionId);
        }

        // Find active pending step
        ApprovalStep activePendingStep = allSteps.stream()
            .filter(s -> s.getStatus() == ApprovalStepStatus.PENDING)
            .findFirst()
            .orElseThrow(() -> new BusinessRuleException(
                "BR-05",
                "Requisition approval steps have already been resolved."
            ));

        // BR-04: Enforce strict sequence
        if (requestedSequence != null && !requestedSequence.equals(activePendingStep.getSequence())) {
            throw new BusinessRuleException(
                "BR-04",
                String.format("Approval steps must be completed in sequence. Current pending step is %d, requested step was %d.",
                    activePendingStep.getSequence(), requestedSequence)
            );
        }

        // BR-05: Enforce role permission
        if (!currentUserRole.equals(activePendingStep.getApproverRole()) && !currentUserRole.equals("SUPER_ADMIN")) {
            throw new BusinessRuleException(
                "BR-05",
                String.format("User with role '%s' cannot approve step requiring '%s'.",
                    currentUserRole, activePendingStep.getApproverRole())
            );
        }

        // Update active step
        activePendingStep.setStatus(ApprovalStepStatus.APPROVED);
        activePendingStep.setApproverId(currentUserId);
        activePendingStep.setDecidedAt(Instant.now());
        activePendingStep.setComment(comment != null ? comment.trim() : null);
        approvalStepRepository.save(activePendingStep);

        // Check if there are further pending steps
        boolean hasMoreSteps = allSteps.stream()
            .anyMatch(s -> s.getSequence() > activePendingStep.getSequence() && s.getStatus() == ApprovalStepStatus.PENDING);

        if (hasMoreSteps) {
            return ApprovalResolutionResult.ADVANCED;
        } else {
            return ApprovalResolutionResult.FINAL_APPROVAL;
        }
    }

    /**
     * Reject current active step.
     */
    @Transactional
    public ApprovalResolutionResult rejectStep(
        Long requisitionId,
        Integer requestedSequence,
        Long currentUserId,
        String currentUserRole,
        String reason
    ) {
        if (reason == null || reason.isBlank()) {
            throw new IllegalArgumentException("Rejection reason is mandatory");
        }

        List<ApprovalStep> allSteps = approvalStepRepository.findByRequisitionIdOrderBySequenceAsc(requisitionId);
        if (allSteps.isEmpty()) {
            throw new ResourceNotFoundException("Approval steps for requisition", requisitionId);
        }

        ApprovalStep activePendingStep = allSteps.stream()
            .filter(s -> s.getStatus() == ApprovalStepStatus.PENDING)
            .findFirst()
            .orElseThrow(() -> new BusinessRuleException(
                "BR-05",
                "Requisition approval steps have already been resolved."
            ));

        if (requestedSequence != null && !requestedSequence.equals(activePendingStep.getSequence())) {
            throw new BusinessRuleException(
                "BR-04",
                String.format("Approval steps must be completed in sequence. Current pending step is %d.",
                    activePendingStep.getSequence())
            );
        }

        if (!currentUserRole.equals(activePendingStep.getApproverRole()) && !currentUserRole.equals("SUPER_ADMIN")) {
            throw new BusinessRuleException(
                "BR-05",
                String.format("User with role '%s' cannot reject step requiring '%s'.",
                    currentUserRole, activePendingStep.getApproverRole())
            );
        }

        activePendingStep.setStatus(ApprovalStepStatus.REJECTED);
        activePendingStep.setApproverId(currentUserId);
        activePendingStep.setDecidedAt(Instant.now());
        activePendingStep.setComment(reason.trim());
        approvalStepRepository.save(activePendingStep);

        return ApprovalResolutionResult.REJECTED;
    }

    @Transactional(readOnly = true)
    public List<ApprovalStepDto> getPendingStepsForRole(String role) {
        return approvalStepRepository.findPendingStepsByRole(role).stream()
            .map(ApprovalStepDto::from)
            .toList();
    }
}
