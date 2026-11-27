package com.procura.requisition.service;

import com.procura.approval.dto.ApprovalResolutionResult;
import com.procura.approval.dto.ApprovalStepDto;
import com.procura.approval.service.ApprovalService;
import com.procura.budget.service.BudgetService;
import com.procura.catalog.domain.Category;
import com.procura.catalog.repo.CategoryRepository;
import com.procura.department.domain.Department;
import com.procura.department.repo.DepartmentRepository;
import com.procura.requisition.domain.Requisition;
import com.procura.requisition.domain.RequisitionItem;
import com.procura.requisition.domain.RequisitionStateMachine;
import com.procura.requisition.domain.RequisitionStatus;
import com.procura.requisition.dto.*;
import com.procura.requisition.repo.RequisitionRepository;
import com.procura.security.CurrentUser;
import com.procura.security.DepartmentScope;
import com.procura.shared.audit.AuditService;
import com.procura.shared.audit.AuditableAction;
import com.procura.shared.exception.BusinessRuleException;
import com.procura.shared.exception.ResourceNotFoundException;
import com.procura.shared.money.MoneyUtils;
import com.procura.shared.pagination.PagedResponse;
import com.procura.shared.pagination.PaginationParams;
import com.procura.user.domain.User;
import com.procura.user.repo.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.Year;
import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
public class RequisitionService {

    private final RequisitionRepository requisitionRepository;
    private final CategoryRepository categoryRepository;
    private final DepartmentRepository departmentRepository;
    private final UserRepository userRepository;
    private final ApprovalService approvalService;
    private final BudgetService budgetService;
    private final RequisitionStateMachine stateMachine;
    private final DepartmentScope departmentScope;
    private final AuditService auditService;

    @Transactional
    public RequisitionDto createDraft(CreateRequisitionRequest req, CurrentUser currentUser, String clientIp, String traceId) {
        departmentScope.validateDepartmentAccess(currentUser, req.departmentId());

        Department department = departmentRepository.findById(req.departmentId())
            .filter(d -> !d.getIsDeleted())
            .orElseThrow(() -> new ResourceNotFoundException("Department", req.departmentId()));

        User requester = userRepository.findById(currentUser.getId())
            .filter(u -> !u.getIsDeleted())
            .orElseThrow(() -> new ResourceNotFoundException("User", currentUser.getId()));

        String reqNumber = generateRequisitionNumber();

        Requisition requisition = Requisition.builder()
            .requisitionNumber(reqNumber)
            .requester(requester)
            .department(department)
            .status(RequisitionStatus.DRAFT)
            .currency(department.getCurrency() != null ? department.getCurrency() : MoneyUtils.DEFAULT_CURRENCY)
            .justification(req.justification().trim())
            .neededBy(req.neededBy())
            .build();

        for (CreateRequisitionItemRequest itemReq : req.items()) {
            Category category = categoryRepository.findById(itemReq.categoryId())
                .orElseThrow(() -> new ResourceNotFoundException("Category", itemReq.categoryId()));

            RequisitionItem item = RequisitionItem.builder()
                .category(category)
                .catalogItemId(itemReq.catalogItemId())
                .name(itemReq.name().trim())
                .quantity(itemReq.quantity())
                .estimatedPrice(MoneyUtils.round(itemReq.estimatedPrice()))
                .build();

            requisition.addItem(item);
        }

        requisition.recalculateTotal();
        Requisition saved = requisitionRepository.save(requisition);

        auditService.recordStandalone(
            currentUser.getId(), department.getId(), AuditableAction.REQUISITION_CREATED,
            "REQUISITION", saved.getId(), null, "Created draft " + reqNumber, clientIp, traceId
        );

        return RequisitionDto.from(saved, List.of());
    }

    /**
     * BR-02: Requisition cannot be edited after submission (DRAFT only).
     */
    @Transactional
    public RequisitionDto updateDraft(Long id, UpdateRequisitionRequest req, CurrentUser currentUser, String clientIp, String traceId) {
        Requisition requisition = requisitionRepository.findById(id)
            .orElseThrow(() -> new ResourceNotFoundException("Requisition", id));

        departmentScope.validateDepartmentAccess(currentUser, requisition.getDepartment().getId());

        if (requisition.getStatus() != RequisitionStatus.DRAFT) {
            log.warn("BR-02 violation: Attempt to edit requisition {} in state {}", id, requisition.getStatus());
            throw new BusinessRuleException(
                "BR-02",
                String.format("Requisition cannot be edited after submission (DRAFT only). Current status is %s.",
                    requisition.getStatus())
            );
        }

        requisition.setJustification(req.justification().trim());
        requisition.setNeededBy(req.neededBy());
        requisition.setUpdatedAt(Instant.now());

        requisition.getItems().clear();
        for (CreateRequisitionItemRequest itemReq : req.items()) {
            Category category = categoryRepository.findById(itemReq.categoryId())
                .orElseThrow(() -> new ResourceNotFoundException("Category", itemReq.categoryId()));

            RequisitionItem item = RequisitionItem.builder()
                .category(category)
                .catalogItemId(itemReq.catalogItemId())
                .name(itemReq.name().trim())
                .quantity(itemReq.quantity())
                .estimatedPrice(MoneyUtils.round(itemReq.estimatedPrice()))
                .build();

            requisition.addItem(item);
        }

        requisition.recalculateTotal();
        Requisition saved = requisitionRepository.save(requisition);

        return RequisitionDto.from(saved, List.of());
    }

    @Transactional
    public RequisitionDto submitRequisition(Long id, CurrentUser currentUser, String clientIp, String traceId) {
        Requisition requisition = requisitionRepository.findById(id)
            .orElseThrow(() -> new ResourceNotFoundException("Requisition", id));

        departmentScope.validateDepartmentAccess(currentUser, requisition.getDepartment().getId());

        stateMachine.validateTransition(requisition.getStatus(), RequisitionStatus.PENDING_APPROVAL);

        if (requisition.getItems().isEmpty()) {
            throw new IllegalStateException("Cannot submit requisition without items");
        }

        requisition.recalculateTotal();
        requisition.setStatus(RequisitionStatus.PENDING_APPROVAL);
        requisition.setUpdatedAt(Instant.now());
        Requisition saved = requisitionRepository.save(requisition);

        List<ApprovalStepDto> steps = approvalService.generateApprovalChain(
            saved.getId(), saved.getDepartment().getId(), saved.getTotalAmount()
        );

        auditService.recordStandalone(
            currentUser.getId(), saved.getDepartment().getId(), AuditableAction.REQUISITION_SUBMITTED,
            "REQUISITION", saved.getId(), "DRAFT", "PENDING_APPROVAL", clientIp, traceId
        );

        return RequisitionDto.from(saved, steps);
    }

    /**
     * BR-01: Requisition cannot be approved by its creator.
     * BR-04: Approval steps must be completed in sequence.
     * BR-05: Approver cannot approve same step twice / concurrent resolution.
     * BR-08: Approval fails with BUDGET_EXCEEDED; Finance exception audited.
     * BR-22: Final req approval = RESERVE.
     */
    @Transactional
    public RequisitionDto approveRequisition(Long id, ApproveRequisitionRequest req, CurrentUser currentUser, String clientIp, String traceId) {
        Requisition requisition = requisitionRepository.findById(id)
            .orElseThrow(() -> new ResourceNotFoundException("Requisition", id));

        // BR-01: Creator cannot approve own requisition
        if (requisition.getRequester().getId().equals(currentUser.getId())) {
            log.warn("BR-01 violation: User {} attempted to approve own requisition {}", currentUser.getId(), id);
            throw new BusinessRuleException(
                "BR-01",
                "Requisition cannot be approved by its creator."
            );
        }

        if (requisition.getStatus() != RequisitionStatus.PENDING_APPROVAL) {
            throw new BusinessRuleException(
                "BR-05",
                String.format("Requisition is not pending approval. Current status is %s.", requisition.getStatus())
            );
        }

        ApprovalResolutionResult result = approvalService.approveStep(
            id, req.sequence(), currentUser.getId(), currentUser.getRole(), req.comment()
        );

        if (result == ApprovalResolutionResult.FINAL_APPROVAL) {
            // BR-08: Check budget availability before final approval
            budgetService.checkBudgetAvailability(requisition.getDepartment().getId(), requisition.getTotalAmount());

            // BR-22 & BR-26 & BR-27: Reserve budget entry
            String businessRef = "REQ-" + requisition.getRequisitionNumber() + ":RESERVE";
            budgetService.reserveBudget(
                requisition.getDepartment().getId(),
                requisition.getTotalAmount(),
                businessRef,
                currentUser.getId()
            );

            stateMachine.validateTransition(requisition.getStatus(), RequisitionStatus.APPROVED);
            requisition.setStatus(RequisitionStatus.APPROVED);
            requisition.setUpdatedAt(Instant.now());
            requisitionRepository.save(requisition);

            auditService.recordStandalone(
                currentUser.getId(), requisition.getDepartment().getId(), AuditableAction.REQUISITION_APPROVED,
                "REQUISITION", requisition.getId(), "PENDING_APPROVAL", "APPROVED", clientIp, traceId
            );
        }

        List<ApprovalStepDto> steps = approvalService.getStepsForRequisition(id);
        return RequisitionDto.from(requisition, steps);
    }

    @Transactional
    public RequisitionDto rejectRequisition(Long id, RejectRequisitionRequest req, CurrentUser currentUser, String clientIp, String traceId) {
        Requisition requisition = requisitionRepository.findById(id)
            .orElseThrow(() -> new ResourceNotFoundException("Requisition", id));

        if (requisition.getStatus() != RequisitionStatus.PENDING_APPROVAL) {
            throw new BusinessRuleException(
                "BR-05",
                String.format("Requisition cannot be rejected in state %s", requisition.getStatus())
            );
        }

        approvalService.rejectStep(
            id, req.sequence(), currentUser.getId(), currentUser.getRole(), req.reason()
        );

        stateMachine.validateTransition(requisition.getStatus(), RequisitionStatus.REJECTED);
        requisition.setStatus(RequisitionStatus.REJECTED);
        requisition.setUpdatedAt(Instant.now());
        Requisition saved = requisitionRepository.save(requisition);

        auditService.recordStandalone(
            currentUser.getId(), saved.getDepartment().getId(), AuditableAction.REQUISITION_REJECTED,
            "REQUISITION", saved.getId(), "PENDING_APPROVAL", "REJECTED (Reason: " + req.reason() + ")", clientIp, traceId
        );

        List<ApprovalStepDto> steps = approvalService.getStepsForRequisition(id);
        return RequisitionDto.from(saved, steps);
    }

    /**
     * BR-22: Cancel = RELEASE reserved funds if requisition was APPROVED.
     */
    @Transactional
    public RequisitionDto cancelRequisition(Long id, CancelRequisitionRequest req, CurrentUser currentUser, String clientIp, String traceId) {
        Requisition requisition = requisitionRepository.findById(id)
            .orElseThrow(() -> new ResourceNotFoundException("Requisition", id));

        departmentScope.validateDepartmentAccess(currentUser, requisition.getDepartment().getId());

        RequisitionStatus previousStatus = requisition.getStatus();
        stateMachine.validateTransition(previousStatus, RequisitionStatus.CANCELLED);

        if (previousStatus == RequisitionStatus.APPROVED) {
            String releaseBusinessRef = "REQ-" + requisition.getRequisitionNumber() + ":RELEASE";
            budgetService.releaseBudget(
                requisition.getDepartment().getId(),
                requisition.getTotalAmount(),
                releaseBusinessRef,
                currentUser.getId()
            );
        }

        requisition.setStatus(RequisitionStatus.CANCELLED);
        requisition.setUpdatedAt(Instant.now());
        Requisition saved = requisitionRepository.save(requisition);

        auditService.recordStandalone(
            currentUser.getId(), saved.getDepartment().getId(), AuditableAction.REQUISITION_CANCELLED,
            "REQUISITION", saved.getId(), previousStatus.name(), "CANCELLED", clientIp, traceId
        );

        List<ApprovalStepDto> steps = approvalService.getStepsForRequisition(id);
        return RequisitionDto.from(saved, steps);
    }

    @Transactional
    public RequisitionDto cloneRequisition(Long id, CurrentUser currentUser, String clientIp, String traceId) {
        Requisition source = requisitionRepository.findById(id)
            .orElseThrow(() -> new ResourceNotFoundException("Requisition", id));

        departmentScope.validateDepartmentAccess(currentUser, source.getDepartment().getId());

        String newReqNumber = generateRequisitionNumber();
        User requester = userRepository.findById(currentUser.getId())
            .filter(u -> !u.getIsDeleted())
            .orElseThrow(() -> new ResourceNotFoundException("User", currentUser.getId()));

        Requisition clone = Requisition.builder()
            .requisitionNumber(newReqNumber)
            .requester(requester)
            .department(source.getDepartment())
            .status(RequisitionStatus.DRAFT)
            .currency(source.getCurrency())
            .justification("Cloned from " + source.getRequisitionNumber() + ": " + source.getJustification())
            .neededBy(source.getNeededBy())
            .build();

        for (RequisitionItem item : source.getItems()) {
            RequisitionItem clonedItem = RequisitionItem.builder()
                .category(item.getCategory())
                .catalogItemId(item.getCatalogItemId())
                .name(item.getName())
                .quantity(item.getQuantity())
                .estimatedPrice(item.getEstimatedPrice())
                .build();
            clone.addItem(clonedItem);
        }

        clone.recalculateTotal();
        Requisition saved = requisitionRepository.save(clone);

        auditService.recordStandalone(
            currentUser.getId(), saved.getDepartment().getId(), AuditableAction.REQUISITION_CREATED,
            "REQUISITION", saved.getId(), null, "Cloned from " + source.getRequisitionNumber() + " -> " + newReqNumber, clientIp, traceId
        );

        return RequisitionDto.from(saved, List.of());
    }

    @Transactional(readOnly = true)
    public RequisitionDto getRequisition(Long id, CurrentUser currentUser) {
        Requisition requisition = requisitionRepository.findById(id)
            .orElseThrow(() -> new ResourceNotFoundException("Requisition", id));

        departmentScope.validateDepartmentAccess(currentUser, requisition.getDepartment().getId());

        List<ApprovalStepDto> steps = approvalService.getStepsForRequisition(id);
        return RequisitionDto.from(requisition, steps);
    }

    @Transactional(readOnly = true)
    public PagedResponse<RequisitionDto> listRequisitions(PaginationParams params, CurrentUser currentUser) {
        Page<Requisition> page;
        if (currentUser.getDepartmentId() != null && "EMPLOYEE".equals(currentUser.getRole())) {
            page = requisitionRepository.findByDepartmentId(currentUser.getDepartmentId(), params.toPageable());
        } else {
            page = requisitionRepository.findAll(params.toPageable());
        }

        return PagedResponse.from(page.map(r -> {
            List<ApprovalStepDto> steps = approvalService.getStepsForRequisition(r.getId());
            return RequisitionDto.from(r, steps);
        }));
    }

    @Transactional(readOnly = true)
    public List<RequisitionDto> getApprovalInbox(CurrentUser currentUser) {
        List<ApprovalStepDto> pendingSteps = approvalService.getPendingStepsForRole(currentUser.getRole());
        List<Long> requisitionIds = pendingSteps.stream().map(ApprovalStepDto::requisitionId).distinct().toList();

        if (requisitionIds.isEmpty()) {
            return List.of();
        }

        return requisitionRepository.findAllByIds(requisitionIds).stream()
            .filter(r -> r.getStatus() == RequisitionStatus.PENDING_APPROVAL)
            .map(r -> {
                List<ApprovalStepDto> steps = approvalService.getStepsForRequisition(r.getId());
                return RequisitionDto.from(r, steps);
            })
            .toList();
    }

    private synchronized String generateRequisitionNumber() {
        int currentYear = Year.now().getValue();
        long count = requisitionRepository.countTotalRequisitions() + 1;
        return String.format("REQ-%d-%05d", currentYear, count);
    }
}
