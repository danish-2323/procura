package com.procura.payment.service;

import com.procura.invoice.domain.Invoice;
import com.procura.invoice.domain.InvoiceStatus;
import com.procura.invoice.repo.InvoiceRepository;
import com.procura.payment.domain.*;
import com.procura.payment.dto.*;
import com.procura.payment.provider.PaymentProvider;
import com.procura.payment.provider.ProviderPaymentRequest;
import com.procura.payment.provider.ProviderPaymentResponse;
import com.procura.payment.repo.*;
import com.procura.security.CurrentUser;
import com.procura.shared.audit.AuditService;
import com.procura.shared.audit.AuditableAction;
import com.procura.shared.exception.BusinessRuleException;
import com.procura.shared.exception.ResourceNotFoundException;
import com.procura.shared.money.MoneyUtils;
import com.procura.supplier.domain.Supplier;
import com.procura.supplier.repo.SupplierRepository;
import com.procura.supplier.repo.SupplierUserRepository;
import com.procura.user.domain.User;
import com.procura.user.repo.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.*;

@Slf4j
@Service
@RequiredArgsConstructor
public class PaymentService {

    private final PaymentRepository paymentRepository;
    private final PaymentAllocationRepository allocationRepository;
    private final PaymentApprovalRepository approvalRepository;
    private final PaymentAttemptRepository attemptRepository;
    private final RemittanceAdviceRepository remittanceRepository;
    private final SupplierPaymentProfileRepository profileRepository;
    private final InvoiceRepository invoiceRepository;
    private final SupplierRepository supplierRepository;
    private final SupplierUserRepository supplierUserRepository;
    private final UserRepository userRepository;
    private final PaymentProvider paymentProvider;
    private final AuditService auditService;
    private final PaymentApprovalPolicyRepository policyRepository;
    private final PaymentOutboxRepository outboxRepository;

    /**
     * BR-32, BR-33, BR-36: Create Payment Instruction.
     * Validates that invoices are READY_FOR_PAYMENT or PARTIALLY_PAID.
     * Validates that allocated amounts do not exceed outstanding payable balances.
     */
    @Transactional
    public PaymentDto createPayment(CreatePaymentRequest req, CurrentUser currentUser) {
        Supplier supplier = supplierRepository.findById(req.supplierId())
            .orElseThrow(() -> new ResourceNotFoundException("Supplier", req.supplierId()));

        User creator = userRepository.findById(currentUser.getId())
            .orElseThrow(() -> new ResourceNotFoundException("User", currentUser.getId()));

        String ref = "PAY-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        BigDecimal totalAmount = BigDecimal.ZERO;

        Payment payment = Payment.builder()
            .paymentReference(ref)
            .supplier(supplier)
            .currency("INR")
            .amount(BigDecimal.ZERO)
            .paymentMethod(req.paymentMethod() != null ? req.paymentMethod() : "NEFT")
            .status(PaymentStatus.DRAFT)
            .scheduledDate(req.scheduledDate())
            .createdBy(creator)
            .build();

        for (CreatePaymentRequest.CreatePaymentAllocationRequest allocReq : req.allocations()) {
            Invoice invoice = invoiceRepository.findByIdForUpdate(allocReq.invoiceId())
                .orElseThrow(() -> new ResourceNotFoundException("Invoice", allocReq.invoiceId()));

            // BR-32: Only invoices in READY_FOR_PAYMENT or PARTIALLY_PAID can be paid
            if (invoice.getStatus() != InvoiceStatus.READY_FOR_PAYMENT && invoice.getStatus() != InvoiceStatus.PARTIALLY_PAID) {
                throw new BusinessRuleException(
                    "BR-32",
                    String.format("BR-32: PAYMENT_INELIGIBLE: Invoice %s is in status %s. Only READY_FOR_PAYMENT or PARTIALLY_PAID invoices can be paid.",
                        invoice.getInvoiceNumber(), invoice.getStatus())
                );
            }

            // Verify invoice belongs to the payment's supplier
            if (!invoice.getSupplier().getId().equals(supplier.getId())) {
                throw new BusinessRuleException(
                    "INVALID_SUPPLIER_INVOICE",
                    "Invoice " + invoice.getInvoiceNumber() + " belongs to a different supplier."
                );
            }

            // BR-33: Calculate outstanding payable amount
            BigDecimal committedOrSettledAmount = allocationRepository.sumAllocatedAmountByInvoiceId(invoice.getId());
            BigDecimal outstanding = invoice.getTotal().subtract(committedOrSettledAmount);

            if (allocReq.amount().compareTo(BigDecimal.ZERO) <= 0) {
                throw new BusinessRuleException("INVALID_AMOUNT", "Payment allocation must be positive.");
            }

            if (allocReq.amount().compareTo(outstanding) > 0) {
                log.warn("BR-33 Violation: Attempted to allocate {} on invoice {} with outstanding balance {}",
                    allocReq.amount(), invoice.getInvoiceNumber(), outstanding);
                throw new BusinessRuleException(
                    "BR-33",
                    String.format("BR-33: ALLOCATION_EXCEEDS_OUTSTANDING: Allocation amount %s exceeds outstanding invoice balance %s for invoice %s.",
                        MoneyUtils.format(allocReq.amount()), MoneyUtils.format(outstanding), invoice.getInvoiceNumber())
                );
            }

            totalAmount = totalAmount.add(allocReq.amount());

            PaymentAllocation alloc = PaymentAllocation.builder()
                .payment(payment)
                .invoice(invoice)
                .allocatedAmount(MoneyUtils.round(allocReq.amount()))
                .allocationStatus("ALLOCATED")
                .build();
            payment.addAllocation(alloc);

            // Set department from invoice's PO requisition if not explicitly specified
            if (payment.getDepartment() == null && invoice.getPurchaseOrder().getRequisition() != null) {
                payment.setDepartment(invoice.getPurchaseOrder().getRequisition().getDepartment());
            }
        }

        payment.setAmount(MoneyUtils.round(totalAmount));
        Payment saved = paymentRepository.save(payment);

        auditService.recordStandalone(
            currentUser.getId(), null, AuditableAction.REQUISITION_CREATED, "PAYMENT", saved.getId(),
            null, "DRAFT_CREATED: " + saved.getPaymentReference(), null, null
        );

        return PaymentDto.from(saved);
    }

    /**
     * Submit payment for approval: DRAFT -> PENDING_APPROVAL.
     */
    @Transactional
    public PaymentDto submitPaymentForApproval(Long id, CurrentUser user) {
        Payment payment = paymentRepository.findById(id)
            .orElseThrow(() -> new ResourceNotFoundException("Payment", id));

        if (payment.getStatus() != PaymentStatus.DRAFT) {
            throw new BusinessRuleException("INVALID_STATUS", "Only DRAFT payments can be submitted for approval.");
        }

        payment.setStatus(PaymentStatus.PENDING_APPROVAL);
        payment.setUpdatedAt(Instant.now());
        Payment saved = paymentRepository.save(payment);

        auditService.recordStandalone(
            user.getId(), null, AuditableAction.REQUISITION_CREATED, "PAYMENT", saved.getId(),
            "DRAFT", "PENDING_APPROVAL", null, null
        );

        return PaymentDto.from(saved);
    }

    /**
     * BR-35: Approve Payment Instruction.
     * Segregation of duties: Creator cannot approve their own payment instruction.
     */
    @Transactional
    public PaymentDto approvePayment(Long id, String comments, CurrentUser currentUser) {
        Payment payment = paymentRepository.findById(id)
            .orElseThrow(() -> new ResourceNotFoundException("Payment", id));

        if (payment.getStatus() != PaymentStatus.PENDING_APPROVAL) {
            throw new BusinessRuleException("INVALID_STATUS", "Payment must be in PENDING_APPROVAL status to be approved.");
        }

        // BR-35: Segregation of duties check - Creator cannot approve
        if (payment.getCreatedBy().getId().equals(currentUser.getId())) {
            log.warn("BR-35 Violation: User {} attempted to self-approve payment {}", currentUser.getUsername(), payment.getPaymentReference());
            throw new BusinessRuleException(
                "BR-35",
                "BR-35: SELF_APPROVAL_PROHIBITED: Segregation of duties policy prohibits approving your own payment instruction."
            );
        }

        // Multi-tier approval policy resolution
        List<PaymentApprovalPolicy> policies = policyRepository.findApplicablePolicies(
            payment.getCurrency(),
            payment.getAmount()
        );

        int currentSequence = payment.getApprovals().size() + 1;

        if (!policies.isEmpty()) {
            // Find required policy for this level
            int requiredLevel = currentSequence;
            PaymentApprovalPolicy levelPolicy = policies.stream()
                .filter(p -> p.getApprovalLevel() == requiredLevel)
                .findFirst()
                .orElse(null);

            if (levelPolicy != null) {
                // Role verification for this approval tier
                if (currentUser.getRole() == null || !currentUser.getRole().equalsIgnoreCase(levelPolicy.getRequiredRole())) {
                    log.warn("Role mismatch for payment approval: Required {}, got {}", levelPolicy.getRequiredRole(), currentUser.getRole());
                    throw new BusinessRuleException(
                        "INSUFFICIENT_APPROVAL_ROLE",
                        String.format("INSUFFICIENT_APPROVAL_ROLE: Payment level %d requires role %s, but user has role %s",
                            requiredLevel, levelPolicy.getRequiredRole(), currentUser.getRole())
                    );
                }
            }
        }

        User approver = userRepository.findById(currentUser.getId())
            .orElseThrow(() -> new ResourceNotFoundException("User", currentUser.getId()));

        // Record approval history
        PaymentApproval approval = PaymentApproval.builder()
            .payment(payment)
            .approver(approver)
            .decision("APPROVED")
            .comments(comments != null ? comments : "Approved for disbursement")
            .sequence(currentSequence)
            .build();
        approvalRepository.save(approval);
        payment.getApprovals().add(approval);

        // Determine if all approval tiers are satisfied
        boolean allTiersSatisfied = true;
        if (!policies.isEmpty()) {
            int maxRequiredLevel = policies.stream().mapToInt(PaymentApprovalPolicy::getApprovalLevel).max().orElse(1);
            if (payment.getApprovals().size() < maxRequiredLevel) {
                allTiersSatisfied = false;
            }
        }

        if (allTiersSatisfied) {
            payment.setStatus(PaymentStatus.APPROVED);
            payment.setApprovedBy(approver);
            payment.setApprovedAt(Instant.now());
            log.info("Payment {} fully APPROVED after {} level(s)", payment.getPaymentReference(), payment.getApprovals().size());
        } else {
            log.info("Payment {} partially approved (Level {} done, awaiting next tier)", payment.getPaymentReference(), currentSequence);
        }
        payment.setUpdatedAt(Instant.now());

        Payment saved = paymentRepository.save(payment);

        auditService.recordStandalone(
            currentUser.getId(), null, AuditableAction.REQUISITION_APPROVED, "PAYMENT", saved.getId(),
            "PENDING_APPROVAL", allTiersSatisfied ? "APPROVED" : "PARTIALLY_APPROVED_L" + currentSequence, null, null
        );

        return PaymentDto.from(saved);
    }

    /**
     * Reject Payment Instruction: PENDING_APPROVAL -> REJECTED.
     */
    @Transactional
    public PaymentDto rejectPayment(Long id, String comments, CurrentUser currentUser) {
        Payment payment = paymentRepository.findById(id)
            .orElseThrow(() -> new ResourceNotFoundException("Payment", id));

        if (payment.getStatus() != PaymentStatus.PENDING_APPROVAL) {
            throw new BusinessRuleException("INVALID_STATUS", "Payment must be in PENDING_APPROVAL status to be rejected.");
        }

        if (comments == null || comments.trim().isEmpty()) {
            throw new BusinessRuleException("REJECTION_REASON_REQUIRED", "A detailed rejection reason is required.");
        }

        User approver = userRepository.findById(currentUser.getId())
            .orElseThrow(() -> new ResourceNotFoundException("User", currentUser.getId()));

        payment.setStatus(PaymentStatus.REJECTED);
        payment.setFailureReason("REJECTED: " + comments.trim());
        payment.setUpdatedAt(Instant.now());

        PaymentApproval approval = PaymentApproval.builder()
            .payment(payment)
            .approver(approver)
            .decision("REJECTED")
            .comments(comments.trim())
            .sequence(payment.getApprovals().size() + 1)
            .build();
        approvalRepository.save(approval);

        Payment saved = paymentRepository.save(payment);

        auditService.recordStandalone(
            currentUser.getId(), null, AuditableAction.REQUISITION_REJECTED, "PAYMENT", saved.getId(),
            "PENDING_APPROVAL", "REJECTED: " + comments.trim(), null, null
        );

        return PaymentDto.from(saved);
    }

    /**
     * Schedule payment: APPROVED -> SCHEDULED.
     */
    @Transactional
    public PaymentDto schedulePayment(Long id, java.time.LocalDate date, CurrentUser user) {
        Payment payment = paymentRepository.findById(id)
            .orElseThrow(() -> new ResourceNotFoundException("Payment", id));

        if (payment.getStatus() != PaymentStatus.APPROVED && payment.getStatus() != PaymentStatus.FAILED) {
            throw new BusinessRuleException("INVALID_STATUS", "Only APPROVED or FAILED payments can be scheduled.");
        }

        payment.setStatus(PaymentStatus.SCHEDULED);
        payment.setScheduledDate(date != null ? date : java.time.LocalDate.now());
        payment.setUpdatedAt(Instant.now());

        Payment saved = paymentRepository.save(payment);
        return PaymentDto.from(saved);
    }

    /**
     * Cancel payment: DRAFT | PENDING_APPROVAL | APPROVED | SCHEDULED -> CANCELLED.
     */
    @Transactional
    public PaymentDto cancelPayment(Long id, String reason, CurrentUser user) {
        Payment payment = paymentRepository.findById(id)
            .orElseThrow(() -> new ResourceNotFoundException("Payment", id));

        if (payment.getStatus() == PaymentStatus.PROCESSING || payment.getStatus() == PaymentStatus.PAID) {
            throw new BusinessRuleException("CANNOT_CANCEL", "Cannot cancel payment in status: " + payment.getStatus());
        }

        payment.setStatus(PaymentStatus.CANCELLED);
        payment.setFailureReason("CANCELLED: " + reason);
        payment.setUpdatedAt(Instant.now());

        Payment saved = paymentRepository.save(payment);
        return PaymentDto.from(saved);
    }

    /**
     * BR-34, BR-36, BR-37, BR-38, BR-39: Execute Payment Instruction.
     * Integrates with PaymentProvider abstraction.
     * Enforces that NO SECOND BUDGET SPEND is recorded (Budget was already spent in Phase 5).
     * Handles idempotency, failure states, retry counts, and advances invoices to PARTIALLY_PAID or PAID.
     */
    @Transactional
    public PaymentDto executePayment(Long id, String optionalIdempotencyKey, CurrentUser currentUser) {
        Payment payment = paymentRepository.findById(id)
            .orElseThrow(() -> new ResourceNotFoundException("Payment", id));

        // If already paid, return existing state (Idempotent per BR-36, BR-37)
        if (payment.getStatus() == PaymentStatus.PAID) {
            log.info("BR-36: Payment {} already executed and settled. Returning current state.", payment.getPaymentReference());
            return PaymentDto.from(payment);
        }

        if (payment.getStatus() != PaymentStatus.APPROVED &&
            payment.getStatus() != PaymentStatus.SCHEDULED &&
            payment.getStatus() != PaymentStatus.FAILED) {
            throw new BusinessRuleException(
                "BR-37",
                "BR-37: PAYMENT_NOT_AUTHORIZED: Payment must be APPROVED or SCHEDULED before execution. Current: " + payment.getStatus()
            );
        }

        // BR-34: Supplier payment profile must exist and be VERIFIED
        SupplierPaymentProfile profile = profileRepository.findBySupplierId(payment.getSupplier().getId())
            .orElseThrow(() -> new BusinessRuleException(
                "BR-34",
                "BR-34: UNVERIFIED_PAYMENT_PROFILE: Supplier " + payment.getSupplier().getCompanyName() + " has no configured payment destination profile."
            ));

        if (!profile.getIsVerified()) {
            log.warn("BR-34 Violation: Payment {} blocked because supplier profile is not verified", payment.getPaymentReference());
            throw new BusinessRuleException(
                "BR-34",
                "BR-34: UNVERIFIED_PAYMENT_PROFILE: Payment profile for supplier " + payment.getSupplier().getCompanyName() + " is UNVERIFIED."
            );
        }

        // Stable logical idempotency key per payment instruction
        String idempotencyKey = payment.getIdempotencyKey();
        if (idempotencyKey == null) {
            idempotencyKey = optionalIdempotencyKey != null ? optionalIdempotencyKey : "IDEMP-" + payment.getPaymentReference();
            payment.setIdempotencyKey(idempotencyKey);
        }

        // Record attempt
        int attemptNumber = payment.getRetryCount() + 1;

        payment.setStatus(PaymentStatus.PROCESSING);
        payment.setInitiatedAt(Instant.now());
        payment.setRetryCount(attemptNumber);
        paymentRepository.save(payment);

        // Record execution intent into Payment Outbox for durable tracking
        PaymentOutbox outbox = outboxRepository.findByPaymentId(payment.getId()).orElse(null);
        if (outbox == null) {
            String eventRef = "OUTBOX-" + payment.getPaymentReference() + "-" + System.nanoTime();
            outbox = outboxRepository.saveAndFlush(PaymentOutbox.builder()
                .eventReference(eventRef)
                .payment(payment)
                .idempotencyKey(payment.getIdempotencyKey())
                .status(OutboxStatus.CLAIMED)
                .claimedBy("SYNC_EXECUTION")
                .claimedAt(Instant.now())
                .build());
        } else {
            outbox.setUpdatedAt(Instant.now());
            outbox = outboxRepository.saveAndFlush(outbox);
        }

        ProviderPaymentRequest providerReq = new ProviderPaymentRequest(
            payment.getPaymentReference(),
            payment.getAmount(),
            payment.getCurrency(),
            profile.getBeneficiaryName(),
            profile.getBankName(),
            profile.getAccountNumberMasked(),
            profile.getRoutingIdentifier(),
            idempotencyKey
        );

        ProviderPaymentResponse response = paymentProvider.initiatePayment(providerReq);

        PaymentAttempt attempt = PaymentAttempt.builder()
            .payment(payment)
            .attemptNumber(attemptNumber)
            .idempotencyKey(idempotencyKey)
            .providerReference(response.providerTransactionRef())
            .status(response.success() ? "SUCCESS" : "FAILED")
            .responseCode(response.responseCode())
            .sanitizedResponse(response.message())
            .build();
        attemptRepository.save(attempt);
        payment.getAttempts().add(attempt);

        if (response.success()) {
            payment.setStatus(PaymentStatus.PAID);
            payment.setExecutedAt(Instant.now());
            payment.setProviderTransactionRef(response.providerTransactionRef());
            payment.setFailureReason(null);
            payment.setUpdatedAt(Instant.now());

            // BR-39: Update invoice statuses (READY_FOR_PAYMENT -> PARTIALLY_PAID or PAID)
            for (PaymentAllocation alloc : payment.getAllocations()) {
                alloc.setAllocationStatus("SETTLED");
                Invoice inv = alloc.getInvoice();
                BigDecimal priorSettled = allocationRepository.sumSettledAmountByInvoiceIdExcludingPayment(inv.getId(), payment.getId());
                BigDecimal totalSettledOnInvoice = priorSettled.add(alloc.getAllocatedAmount());

                if (totalSettledOnInvoice.compareTo(inv.getTotal()) >= 0) {
                    inv.setStatus(InvoiceStatus.PAID);
                    log.info("Invoice {} is now fully PAID (Total: {})", inv.getInvoiceNumber(), inv.getTotal());
                } else {
                    inv.setStatus(InvoiceStatus.PARTIALLY_PAID);
                    log.info("Invoice {} is PARTIALLY_PAID (Settled: {}, Total: {})",
                        inv.getInvoiceNumber(), totalSettledOnInvoice, inv.getTotal());
                }
                inv.setUpdatedAt(Instant.now());
                invoiceRepository.save(inv);
            }

            // CRITICAL FINANCIAL INVARIANT: NO BUDGET SPEND IS RECORDED HERE (BR-25 expense already recorded in Phase 5)

            // BR-41: Generate Remittance Advice
            generateRemittanceAdvice(payment);

            outbox.setStatus(OutboxStatus.COMPLETED);
            outbox.setUpdatedAt(Instant.now());
            outboxRepository.save(outbox);

            auditService.recordStandalone(
                currentUser.getId(), null, AuditableAction.REQUISITION_APPROVED, "PAYMENT", payment.getId(),
                "PROCESSING", "PAID: " + response.providerTransactionRef(), null, null
            );

        } else {
            // BR-38: Handle payment failure safely without altering invoice balances or budget
            payment.setStatus(PaymentStatus.FAILED);
            payment.setFailureReason(response.message());
            payment.setUpdatedAt(Instant.now());
            log.warn("BR-38: Payment {} failed via provider: {}", payment.getPaymentReference(), response.message());

            outbox.setStatus(OutboxStatus.FAILED);
            outbox.setLastError(response.message());
            outbox.setUpdatedAt(Instant.now());
            outboxRepository.save(outbox);

            auditService.recordStandalone(
                currentUser.getId(), null, AuditableAction.REQUISITION_REJECTED, "PAYMENT", payment.getId(),
                "PROCESSING", "FAILED: " + response.message(), null, null
            );
        }

        Payment saved = paymentRepository.save(payment);
        return PaymentDto.from(saved);
    }

    private void generateRemittanceAdvice(Payment payment) {
        String remRef = "REM-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        RemittanceAdvice advice = RemittanceAdvice.builder()
            .remittanceReference(remRef)
            .payment(payment)
            .supplier(payment.getSupplier())
            .recipientEmail(payment.getSupplier().getEmail() != null ? payment.getSupplier().getEmail() : "ap@" + payment.getSupplier().getCompanyName().toLowerCase().replaceAll("\\s+", "") + ".local")
            .deliveryStatus("SENT")
            .deliveryNotes("Dispatched automatically via Procura Remittance Engine")
            .build();
        remittanceRepository.save(advice);
        log.info("BR-41: Generated Remittance Advice {} for Payment {}", remRef, payment.getPaymentReference());
    }

    @Transactional(readOnly = true)
    public List<PaymentDto> getAllPayments(PaymentStatus status) {
        List<Payment> list = status != null ? paymentRepository.findByStatus(status) : paymentRepository.findAll();
        return list.stream().map(PaymentDto::from).toList();
    }

    @Transactional(readOnly = true)
    public PaymentDto getPaymentById(Long id) {
        return paymentRepository.findById(id)
            .map(PaymentDto::from)
            .orElseThrow(() -> new ResourceNotFoundException("Payment", id));
    }

    /**
     * BR-40: Strict supplier isolation for payments.
     */
    @Transactional(readOnly = true)
    public List<PaymentDto> getSupplierPayments(CurrentUser user) {
        Long supplierId = supplierUserRepository.findByUserId(user.getId())
            .map(su -> su.getSupplier().getId())
            .orElseThrow(() -> new BusinessRuleException("BR-11", "No linked supplier account found for user: " + user.getUsername()));

        return paymentRepository.findBySupplierId(supplierId).stream()
            .map(PaymentDto::from)
            .toList();
    }

    /**
     * BR-40: Strict supplier isolation for payment detail lookup.
     */
    @Transactional(readOnly = true)
    public PaymentDto getSupplierPaymentById(Long id, CurrentUser user) {
        Long supplierId = supplierUserRepository.findByUserId(user.getId())
            .map(su -> su.getSupplier().getId())
            .orElseThrow(() -> new BusinessRuleException("BR-11", "No linked supplier account found for user: " + user.getUsername()));

        Payment payment = paymentRepository.findById(id)
            .orElseThrow(() -> new ResourceNotFoundException("Payment", id));

        if (!payment.getSupplier().getId().equals(supplierId)) {
            log.warn("BR-40 Violation: Supplier user {} attempted to access payment {} belonging to supplier {}",
                user.getUsername(), id, payment.getSupplier().getId());
            throw new BusinessRuleException("BR-40", "BR-40: Access denied: You can only view payments issued to your supplier.");
        }

        return PaymentDto.from(payment);
    }
}
