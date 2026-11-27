package com.procura.payment.service;

import com.procura.payment.domain.Payment;
import com.procura.payment.domain.PaymentBatch;
import com.procura.payment.domain.PaymentBatchStatus;
import com.procura.payment.domain.PaymentStatus;
import com.procura.payment.dto.CreatePaymentBatchRequest;
import com.procura.payment.dto.PaymentBatchDto;
import com.procura.payment.repo.PaymentBatchRepository;
import com.procura.payment.repo.PaymentRepository;
import com.procura.security.CurrentUser;
import com.procura.shared.audit.AuditService;
import com.procura.shared.audit.AuditableAction;
import com.procura.shared.exception.BusinessRuleException;
import com.procura.shared.exception.ResourceNotFoundException;
import com.procura.shared.money.MoneyUtils;
import com.procura.user.domain.User;
import com.procura.user.repo.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class PaymentBatchService {

    private final PaymentBatchRepository batchRepository;
    private final PaymentRepository paymentRepository;
    private final UserRepository userRepository;
    private final PaymentService paymentService;
    private final AuditService auditService;

    @Transactional
    public PaymentBatchDto createBatch(CreatePaymentBatchRequest req, CurrentUser user) {
        User creator = userRepository.findById(user.getId())
            .orElseThrow(() -> new ResourceNotFoundException("User", user.getId()));

        String batchRef = "BATCH-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        List<Payment> payments = paymentRepository.findAllById(req.paymentIds());

        BigDecimal total = BigDecimal.ZERO;
        for (Payment p : payments) {
            if (p.getStatus() != PaymentStatus.DRAFT && p.getStatus() != PaymentStatus.APPROVED) {
                throw new BusinessRuleException("INVALID_PAYMENT_STATUS", "Payment " + p.getPaymentReference() + " cannot be added to a batch in status: " + p.getStatus());
            }
            total = total.add(p.getAmount());
        }

        PaymentBatch batch = PaymentBatch.builder()
            .batchReference(batchRef)
            .batchName(req.batchName().trim())
            .status(PaymentBatchStatus.DRAFT)
            .totalAmount(MoneyUtils.round(total))
            .createdBy(creator)
            .build();

        for (Payment p : payments) {
            p.setBatch(batch);
            batch.getPayments().add(p);
        }

        PaymentBatch saved = batchRepository.save(batch);

        auditService.recordStandalone(
            user.getId(), null, AuditableAction.REQUISITION_CREATED, "PAYMENT_BATCH", saved.getId(),
            null, "BATCH_CREATED: " + saved.getBatchReference(), null, null
        );

        return PaymentBatchDto.from(saved);
    }

    @Transactional
    public PaymentBatchDto submitBatchForApproval(Long batchId, CurrentUser user) {
        PaymentBatch batch = batchRepository.findById(batchId)
            .orElseThrow(() -> new ResourceNotFoundException("PaymentBatch", batchId));

        batch.setStatus(PaymentBatchStatus.PENDING_APPROVAL);
        batch.setUpdatedAt(Instant.now());
        PaymentBatch saved = batchRepository.save(batch);
        return PaymentBatchDto.from(saved);
    }

    @Transactional
    public PaymentBatchDto approveBatch(Long batchId, CurrentUser user) {
        PaymentBatch batch = batchRepository.findById(batchId)
            .orElseThrow(() -> new ResourceNotFoundException("PaymentBatch", batchId));

        if (batch.getCreatedBy().getId().equals(user.getId())) {
            throw new BusinessRuleException("BR-35", "BR-35: SELF_APPROVAL_PROHIBITED: Cannot approve payment batch created by yourself.");
        }

        User approver = userRepository.findById(user.getId())
            .orElseThrow(() -> new ResourceNotFoundException("User", user.getId()));

        batch.setStatus(PaymentBatchStatus.APPROVED);
        batch.setApprovedBy(approver);
        batch.setApprovedAt(Instant.now());
        batch.setUpdatedAt(Instant.now());

        // Also advance individual batch payments to APPROVED
        for (Payment p : batch.getPayments()) {
            if (p.getStatus() == PaymentStatus.DRAFT || p.getStatus() == PaymentStatus.PENDING_APPROVAL) {
                p.setStatus(PaymentStatus.APPROVED);
                p.setApprovedBy(approver);
                p.setApprovedAt(Instant.now());
                paymentRepository.save(p);
            }
        }

        PaymentBatch saved = batchRepository.save(batch);
        return PaymentBatchDto.from(saved);
    }

    /**
     * Executes individual payments in the batch independently (fault-tolerant batch execution per Section 8).
     */
    @Transactional
    public PaymentBatchDto executeBatch(Long batchId, CurrentUser user) {
        PaymentBatch batch = batchRepository.findById(batchId)
            .orElseThrow(() -> new ResourceNotFoundException("PaymentBatch", batchId));

        if (batch.getStatus() != PaymentBatchStatus.APPROVED) {
            throw new BusinessRuleException("INVALID_STATUS", "Only APPROVED batches can be executed.");
        }

        batch.setStatus(PaymentBatchStatus.PROCESSING);
        batchRepository.save(batch);

        boolean anyFailed = false;
        boolean allSuccess = true;

        for (Payment p : batch.getPayments()) {
            try {
                var executedDto = paymentService.executePayment(p.getId(), null, user);
                if (executedDto.status() != PaymentStatus.PAID) {
                    anyFailed = true;
                    allSuccess = false;
                }
            } catch (Exception ex) {
                log.error("Failed executing payment {} in batch {}", p.getPaymentReference(), batch.getBatchReference(), ex);
                anyFailed = true;
                allSuccess = false;
            }
        }

        if (allSuccess) {
            batch.setStatus(PaymentBatchStatus.COMPLETED);
        } else if (anyFailed) {
            batch.setStatus(PaymentBatchStatus.PARTIALLY_FAILED);
        }

        batch.setExecutedAt(Instant.now());
        batch.setUpdatedAt(Instant.now());
        PaymentBatch saved = batchRepository.save(batch);

        return PaymentBatchDto.from(saved);
    }

    @Transactional(readOnly = true)
    public List<PaymentBatchDto> getAllBatches(PaymentBatchStatus status) {
        List<PaymentBatch> list = status != null ? batchRepository.findByStatus(status) : batchRepository.findAll();
        return list.stream().map(PaymentBatchDto::from).toList();
    }

    @Transactional(readOnly = true)
    public PaymentBatchDto getBatchById(Long id) {
        return batchRepository.findById(id)
            .map(PaymentBatchDto::from)
            .orElseThrow(() -> new ResourceNotFoundException("PaymentBatch", id));
    }
}
