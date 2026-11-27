package com.procura.invoice.service;

import com.procura.budget.service.BudgetService;
import com.procura.invoice.domain.DuplicateInvoiceQueue;
import com.procura.invoice.domain.Invoice;
import com.procura.invoice.domain.InvoiceItem;
import com.procura.invoice.domain.InvoiceMatchDiscrepancy;
import com.procura.invoice.domain.InvoiceStatus;
import com.procura.invoice.dto.InvoiceDto;
import com.procura.invoice.dto.ResolveDiscrepancyRequest;
import com.procura.invoice.dto.SubmitInvoiceRequest;
import com.procura.invoice.repo.DuplicateInvoiceQueueRepository;
import com.procura.invoice.repo.InvoiceItemRepository;
import com.procura.invoice.repo.InvoiceMatchDiscrepancyRepository;
import com.procura.invoice.repo.InvoiceRepository;
import com.procura.purchaseorder.domain.PurchaseOrder;
import com.procura.purchaseorder.domain.PurchaseOrderItem;
import com.procura.purchaseorder.domain.PurchaseOrderStatus;
import com.procura.purchaseorder.repo.PurchaseOrderItemRepository;
import com.procura.purchaseorder.repo.PurchaseOrderRepository;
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
import java.math.RoundingMode;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;

@Slf4j
@Service
@RequiredArgsConstructor
public class InvoiceService {

    private final InvoiceRepository invoiceRepository;
    private final InvoiceItemRepository invoiceItemRepository;
    private final InvoiceMatchDiscrepancyRepository discrepancyRepository;
    private final DuplicateInvoiceQueueRepository duplicateInvoiceQueueRepository;
    private final PurchaseOrderRepository purchaseOrderRepository;
    private final PurchaseOrderItemRepository purchaseOrderItemRepository;
    private final SupplierRepository supplierRepository;
    private final SupplierUserRepository supplierUserRepository;
    private final UserRepository userRepository;
    private final ThreeWayMatchingService threeWayMatchingService;
    private final BudgetService budgetService;
    private final AuditService auditService;

    /**
     * BR-14: Supplier invoice uniqueness and 30-day duplicate detection.
     * Normalized comparisons: case-insensitive, trimmed.
     */
    @Transactional
    public InvoiceDto submitInvoice(SubmitInvoiceRequest req, CurrentUser currentUser) {
        Supplier supplier = supplierRepository.findById(req.supplierId())
            .orElseThrow(() -> new ResourceNotFoundException("Supplier", req.supplierId()));

        PurchaseOrder po = purchaseOrderRepository.findById(req.purchaseOrderId())
            .orElseThrow(() -> new ResourceNotFoundException("PurchaseOrder", req.purchaseOrderId()));

        if (!po.getSupplier().getId().equals(supplier.getId())) {
            throw new BusinessRuleException(
                "INVALID_PO_SUPPLIER",
                "Purchase order " + po.getPoNumber() + " was not issued to supplier " + supplier.getCompanyName()
            );
        }

        // BR-14: Uniqueness & 30-day duplicate detection
        String normalizedNumber = req.invoiceNumber().trim().toUpperCase();
        Optional<Invoice> exactDuplicate = invoiceRepository.findDuplicateNormalized(supplier.getId(), normalizedNumber);

        if (exactDuplicate.isPresent()) {
            log.warn("BR-14 Violation: Supplier {} attempted duplicate invoice submission: {}", supplier.getCompanyName(), normalizedNumber);
            // Log to duplicate detection queue
            duplicateInvoiceQueueRepository.save(DuplicateInvoiceQueue.builder()
                .supplier(supplier)
                .normalizedInvoiceNumber(normalizedNumber)
                .attemptedPo(po)
                .notes("Attempted exact duplicate invoice number for supplier within 30-day monitoring window.")
                .build());

            throw new BusinessRuleException(
                "BR-14",
                String.format("DUPLICATE_INVOICE: Invoice number '%s' has already been submitted by %s. Duplicate submissions are blocked (BR-14).",
                    req.invoiceNumber(), supplier.getCompanyName())
            );
        }

        // 30-day duplicate window check for recent submissions
        List<Invoice> recentInvoices = invoiceRepository.findRecentBySupplier(supplier.getId(), Instant.now().minus(30, ChronoUnit.DAYS));
        boolean similarRecent = recentInvoices.stream()
            .anyMatch(i -> i.getInvoiceNumber().trim().equalsIgnoreCase(normalizedNumber));
        if (similarRecent) {
            throw new BusinessRuleException("BR-14", "DUPLICATE_INVOICE: Invoice number matches recent submission within 30 days.");
        }

        Invoice invoice = Invoice.builder()
            .invoiceNumber(req.invoiceNumber().trim())
            .supplier(supplier)
            .purchaseOrder(po)
            .currency(req.currency() != null ? req.currency() : po.getCurrency())
            .status(InvoiceStatus.EXTRACTED)
            .build();

        for (SubmitInvoiceRequest.SubmitInvoiceItemRequest itemReq : req.items()) {
            PurchaseOrderItem poItem = purchaseOrderItemRepository.findById(itemReq.poItemId())
                .orElseThrow(() -> new ResourceNotFoundException("PurchaseOrderItem", itemReq.poItemId()));

            BigDecimal taxRate = itemReq.taxRate() != null ? itemReq.taxRate() : BigDecimal.valueOf(18.00);
            BigDecimal lineSubtotal = itemReq.unitPrice().multiply(BigDecimal.valueOf(itemReq.quantity()));
            BigDecimal tax = lineSubtotal.multiply(taxRate).divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP);
            BigDecimal lineTotal = lineSubtotal.add(tax);

            InvoiceItem item = InvoiceItem.builder()
                .poItem(poItem)
                .description(itemReq.description())
                .quantity(itemReq.quantity())
                .unitPrice(MoneyUtils.round(itemReq.unitPrice()))
                .taxRate(taxRate)
                .lineTotal(MoneyUtils.round(lineTotal))
                .build();

            invoice.addItem(item);
        }

        invoice.recalculateTotals();
        Invoice saved = invoiceRepository.save(invoice);

        // Run automated 3-Way Matching immediately
        saved = threeWayMatchingService.executeThreeWayMatch(saved);

        auditService.recordStandalone(
            currentUser.getId(), null, AuditableAction.REQUISITION_CREATED, "INVOICE", saved.getId(),
            null, "SUBMITTED: " + saved.getInvoiceNumber(), null, null
        );

        return InvoiceDto.from(saved);
    }

    /**
     * BR-15: Discrepancy override with mandatory justification by authorized finance user.
     */
    @Transactional
    public InvoiceDto resolveDiscrepancy(Long discrepancyId, ResolveDiscrepancyRequest req, CurrentUser user) {
        if (req.justification() == null || req.justification().trim().isEmpty()) {
            throw new BusinessRuleException("BR-15", "BR-15: OVERRIDE_JUSTIFICATION_REQUIRED: A detailed business justification is mandatory to override a matching discrepancy.");
        }

        InvoiceMatchDiscrepancy discrepancy = discrepancyRepository.findById(discrepancyId)
            .orElseThrow(() -> new ResourceNotFoundException("InvoiceMatchDiscrepancy", discrepancyId));

        User financeUser = userRepository.findById(user.getId())
            .orElseThrow(() -> new ResourceNotFoundException("User", user.getId()));

        discrepancy.setIsResolved(true);
        discrepancy.setResolutionJustification(req.justification().trim());
        discrepancy.setResolvedBy(financeUser);
        discrepancy.setResolvedAt(Instant.now());
        discrepancyRepository.save(discrepancy);

        Invoice invoice = discrepancy.getInvoice();
        // Check if all discrepancies are resolved
        List<InvoiceMatchDiscrepancy> unresolved = discrepancyRepository.findByInvoiceIdAndIsResolvedFalse(invoice.getId());
        if (unresolved.isEmpty()) {
            invoice.setStatus(InvoiceStatus.MATCHED);
            invoice.setUpdatedAt(Instant.now());
            invoiceRepository.save(invoice);
        }

        auditService.recordStandalone(
            user.getId(), null, AuditableAction.CONFIG_CHANGED, "INVOICE_DISCREPANCY", discrepancy.getId(),
            "UNRESOLVED", "OVERRIDDEN: " + req.justification().trim(), null, null
        );

        return InvoiceDto.from(invoice);
    }

    /**
     * BR-15 & BR-25 & BR-26 & BR-27: Final Invoice Approval & Financial Settlement
     * - BR-15: Invoices with unresolved DISCREPANCY cannot be approved.
     * - BR-25: COMMIT -> SPEND in budget ledger.
     * - BR-26: Release unused commitments through UNCOMMIT.
     * - BR-27: Atomic financial settlement transitioning status to READY_FOR_PAYMENT.
     */
    @Transactional
    public InvoiceDto approveInvoice(Long invoiceId, CurrentUser user) {
        Invoice invoice = invoiceRepository.findById(invoiceId)
            .orElseThrow(() -> new ResourceNotFoundException("Invoice", invoiceId));

        if (invoice.getStatus() == InvoiceStatus.APPROVED || invoice.getStatus() == InvoiceStatus.READY_FOR_PAYMENT) {
            log.info("Invoice {} already approved. Returning existing status.", invoice.getInvoiceNumber());
            return InvoiceDto.from(invoice);
        }

        // BR-15: Block approval if any unresolved discrepancies exist
        List<InvoiceMatchDiscrepancy> unresolved = discrepancyRepository.findByInvoiceIdAndIsResolvedFalse(invoice.getId());
        if (!unresolved.isEmpty() || invoice.getStatus() == InvoiceStatus.DISCREPANCY) {
            log.warn("BR-15 Violation: Attempted to approve invoice {} with unresolved discrepancies", invoice.getInvoiceNumber());
            throw new BusinessRuleException(
                "BR-15",
                "BR-15: DISCREPANCY_APPROVAL_BLOCKED: Invoice cannot be approved while matching discrepancies remain unresolved without an authorized finance override."
            );
        }

        PurchaseOrder po = invoice.getPurchaseOrder();
        Long departmentId = po.getRequisition().getDepartment().getId();

        // BR-25: Transition committed amount to SPEND
        String uncommitRef = "INV-UNCOMMIT-" + invoice.getInvoiceNumber();
        budgetService.uncommitBudget(departmentId, invoice.getTotal(), uncommitRef, user.getId());

        String spendRef = "INV-SPEND-" + invoice.getInvoiceNumber();
        budgetService.spendBudget(departmentId, invoice.getTotal(), spendRef, user.getId());

        // BR-26: Check if PO is fully billed / settled; if cumulative invoice total < committed total, uncommit residual
        BigDecimal totalInvoicedOnPo = invoiceRepository.findByPurchaseOrderId(po.getId()).stream()
            .filter(i -> i.getStatus() == InvoiceStatus.APPROVED || i.getStatus() == InvoiceStatus.READY_FOR_PAYMENT || i.getId().equals(invoice.getId()))
            .map(Invoice::getTotal)
            .reduce(BigDecimal.ZERO, BigDecimal::add);

        if (totalInvoicedOnPo.compareTo(po.getGrandTotal()) < 0 &&
            (po.getStatus() == PurchaseOrderStatus.FULLY_RECEIVED || po.getStatus() == PurchaseOrderStatus.CLOSED)) {
            BigDecimal residualCommitment = po.getGrandTotal().subtract(totalInvoicedOnPo);
            String residualUncommitRef = "PO-RESIDUAL-UNCOMMIT-" + po.getPoNumber();
            budgetService.uncommitBudget(departmentId, residualCommitment, residualUncommitRef, user.getId());
            log.info("BR-26: Released unused PO commitment of {} for PO {}", residualCommitment, po.getPoNumber());
        }

        // Advance Invoice to READY_FOR_PAYMENT
        invoice.setStatus(InvoiceStatus.READY_FOR_PAYMENT);
        invoice.setUpdatedAt(Instant.now());
        Invoice saved = invoiceRepository.save(invoice);

        auditService.recordStandalone(
            user.getId(), null, AuditableAction.REQUISITION_APPROVED, "INVOICE", saved.getId(),
            "MATCHED", "READY_FOR_PAYMENT", null, null
        );

        return InvoiceDto.from(saved);
    }

    @Transactional(readOnly = true)
    public List<InvoiceDto> getAllInvoices(InvoiceStatus status) {
        List<Invoice> list = status != null ? invoiceRepository.findByStatus(status) : invoiceRepository.findAll();
        return list.stream().map(InvoiceDto::from).toList();
    }

    @Transactional(readOnly = true)
    public InvoiceDto getInvoiceById(Long id) {
        return invoiceRepository.findById(id)
            .map(InvoiceDto::from)
            .orElseThrow(() -> new ResourceNotFoundException("Invoice", id));
    }

    /**
     * BR-11: Strict supplier isolation for invoices.
     */
    @Transactional(readOnly = true)
    public List<InvoiceDto> getSupplierInvoices(CurrentUser user) {
        Long supplierId = supplierUserRepository.findByUserId(user.getId())
            .map(su -> su.getSupplier().getId())
            .orElseThrow(() -> new BusinessRuleException("BR-11", "No linked supplier account found for user: " + user.getUsername()));

        return invoiceRepository.findBySupplierId(supplierId).stream()
            .map(InvoiceDto::from)
            .toList();
    }

    /**
     * BR-11: Strict supplier isolation for individual invoice details.
     */
    @Transactional(readOnly = true)
    public InvoiceDto getSupplierInvoiceById(Long id, CurrentUser user) {
        Long supplierId = supplierUserRepository.findByUserId(user.getId())
            .map(su -> su.getSupplier().getId())
            .orElseThrow(() -> new BusinessRuleException("BR-11", "No linked supplier account found for user: " + user.getUsername()));

        Invoice invoice = invoiceRepository.findById(id)
            .orElseThrow(() -> new ResourceNotFoundException("Invoice", id));

        if (!invoice.getSupplier().getId().equals(supplierId)) {
            log.warn("BR-11 Violation: Supplier {} attempted to access invoice {} owned by supplier {}",
                user.getUsername(), id, invoice.getSupplier().getId());
            throw new BusinessRuleException("BR-11", "BR-11: Access denied: You can only view invoices submitted by your supplier.");
        }

        return InvoiceDto.from(invoice);
    }
}
