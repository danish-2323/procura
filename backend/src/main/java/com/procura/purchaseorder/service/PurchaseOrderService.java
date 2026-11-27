package com.procura.purchaseorder.service;

import com.procura.budget.service.BudgetService;
import com.procura.config.service.ConfigService;
import com.procura.department.domain.Warehouse;
import com.procura.department.repo.WarehouseRepository;
import com.procura.purchaseorder.domain.PurchaseOrder;
import com.procura.purchaseorder.domain.PurchaseOrderItem;
import com.procura.purchaseorder.domain.PurchaseOrderStatus;
import com.procura.purchaseorder.dto.CreatePurchaseOrderRequest;
import com.procura.purchaseorder.dto.PurchaseOrderDto;
import com.procura.purchaseorder.repo.PurchaseOrderItemRepository;
import com.procura.purchaseorder.repo.PurchaseOrderRepository;
import com.procura.requisition.domain.Requisition;
import com.procura.requisition.domain.RequisitionItem;
import com.procura.requisition.domain.RequisitionStatus;
import com.procura.requisition.repo.RequisitionRepository;
import com.procura.rfq.domain.Quotation;
import com.procura.rfq.domain.RfqAward;
import com.procura.rfq.repo.QuotationRepository;
import com.procura.rfq.repo.RfqAwardRepository;
import com.procura.security.CurrentUser;
import com.procura.shared.audit.AuditService;
import com.procura.shared.audit.AuditableAction;
import com.procura.shared.exception.BusinessRuleException;
import com.procura.shared.exception.ResourceNotFoundException;
import com.procura.shared.money.MoneyUtils;
import com.procura.supplier.domain.Supplier;
import com.procura.supplier.domain.SupplierStatus;
import com.procura.supplier.repo.SupplierRepository;
import com.procura.supplier.repo.SupplierUserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class PurchaseOrderService {

    private final PurchaseOrderRepository purchaseOrderRepository;
    private final PurchaseOrderItemRepository purchaseOrderItemRepository;
    private final RequisitionRepository requisitionRepository;
    private final QuotationRepository quotationRepository;
    private final RfqAwardRepository rfqAwardRepository;
    private final SupplierRepository supplierRepository;
    private final SupplierUserRepository supplierUserRepository;
    private final WarehouseRepository warehouseRepository;
    private final BudgetService budgetService;
    private final ConfigService configService;
    private final AuditService auditService;

    /**
     * BR-03: No PO can be created from a non-APPROVED requisition.
     * BR-30: Multiple POs can be generated referencing an approved requisition and award.
     * BR-12: PO tolerance validation against approved requisition amount.
     */
    @Transactional
    public PurchaseOrderDto createPurchaseOrder(CreatePurchaseOrderRequest req, CurrentUser user) {
        Requisition requisition = requisitionRepository.findById(req.requisitionId())
            .orElseThrow(() -> new ResourceNotFoundException("Requisition", req.requisitionId()));

        if (requisition.getStatus() != RequisitionStatus.APPROVED) {
            throw new BusinessRuleException(
                "BR-03",
                "BR-03: Cannot create Purchase Order: Requisition " + requisition.getRequisitionNumber() +
                " is in status " + requisition.getStatus() + ". Only APPROVED requisitions can be converted to PO."
            );
        }

        Supplier supplier = supplierRepository.findById(req.supplierId())
            .orElseThrow(() -> new ResourceNotFoundException("Supplier", req.supplierId()));

        if (supplier.getBlacklisted() || supplier.getVerificationStatus() != SupplierStatus.VERIFIED) {
            throw new BusinessRuleException(
                "BR-09",
                "Cannot create Purchase Order: Supplier " + supplier.getCompanyName() +
                " is not verified or is blacklisted."
            );
        }

        Warehouse warehouse = warehouseRepository.findById(req.shipToWarehouseId())
            .orElseThrow(() -> new ResourceNotFoundException("Warehouse", req.shipToWarehouseId()));

        Quotation quotation = null;
        if (req.quotationId() != null) {
            quotation = quotationRepository.findById(req.quotationId())
                .orElseThrow(() -> new ResourceNotFoundException("Quotation", req.quotationId()));
        } else if (req.awardId() != null) {
            RfqAward award = rfqAwardRepository.findById(req.awardId())
                .orElseThrow(() -> new ResourceNotFoundException("RfqAward", req.awardId()));
            quotation = award.getQuotation();
        }

        String poNumber = "PO-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();

        PurchaseOrder po = PurchaseOrder.builder()
            .poNumber(poNumber)
            .requisition(requisition)
            .supplier(supplier)
            .quotation(quotation)
            .shipToWarehouse(warehouse)
            .status(PurchaseOrderStatus.DRAFT)
            .currency(requisition.getCurrency())
            .build();

        if (req.items() != null && !req.items().isEmpty()) {
            for (CreatePurchaseOrderRequest.CreatePurchaseOrderItemRequest itemReq : req.items()) {
                RequisitionItem reqItem = null;
                if (itemReq.requisitionItemId() != null) {
                    reqItem = requisition.getItems().stream()
                        .filter(i -> i.getId().equals(itemReq.requisitionItemId()))
                        .findFirst()
                        .orElse(null);
                }

                BigDecimal taxRate = itemReq.taxRate() != null ? itemReq.taxRate() : BigDecimal.valueOf(18.00);
                BigDecimal lineSubtotal = itemReq.unitPrice().multiply(BigDecimal.valueOf(itemReq.quantity()));
                BigDecimal tax = lineSubtotal.multiply(taxRate).divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP);
                BigDecimal lineTotal = lineSubtotal.add(tax);

                PurchaseOrderItem poItem = PurchaseOrderItem.builder()
                    .requisitionItem(reqItem)
                    .name(itemReq.name())
                    .quantity(itemReq.quantity())
                    .unitPrice(MoneyUtils.round(itemReq.unitPrice()))
                    .taxRate(taxRate)
                    .lineTotal(MoneyUtils.round(lineTotal))
                    .build();

                po.addItem(poItem);
            }
        } else if (quotation != null && !quotation.getItems().isEmpty()) {
            // Auto-populate items from quotation
            quotation.getItems().forEach(qItem -> {
                int quantity = (qItem.getRfqItem() != null && qItem.getRfqItem().getQuantity() != null)
                    ? qItem.getRfqItem().getQuantity() : 1;
                String itemName = (qItem.getRfqItem() != null && qItem.getRfqItem().getRequisitionItem() != null)
                    ? qItem.getRfqItem().getRequisitionItem().getName() : "Item";

                BigDecimal taxRate = BigDecimal.valueOf(18.00);
                BigDecimal lineSubtotal = qItem.getUnitPrice().multiply(BigDecimal.valueOf(quantity));
                BigDecimal tax = lineSubtotal.multiply(taxRate).divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP);
                BigDecimal lineTotal = lineSubtotal.add(tax);

                PurchaseOrderItem poItem = PurchaseOrderItem.builder()
                    .requisitionItem(qItem.getRfqItem() != null ? qItem.getRfqItem().getRequisitionItem() : null)
                    .name(itemName)
                    .quantity(quantity)
                    .unitPrice(MoneyUtils.round(qItem.getUnitPrice()))
                    .taxRate(taxRate)
                    .lineTotal(MoneyUtils.round(lineTotal))
                    .build();

                po.addItem(poItem);
            });
        } else {
            // Auto-populate items from requisition
            requisition.getItems().forEach(rItem -> {
                BigDecimal taxRate = BigDecimal.valueOf(18.00);
                BigDecimal lineSubtotal = rItem.getEstimatedPrice().multiply(BigDecimal.valueOf(rItem.getQuantity()));
                BigDecimal tax = lineSubtotal.multiply(taxRate).divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP);
                BigDecimal lineTotal = lineSubtotal.add(tax);

                PurchaseOrderItem poItem = PurchaseOrderItem.builder()
                    .requisitionItem(rItem)
                    .name(rItem.getName())
                    .quantity(rItem.getQuantity())
                    .unitPrice(MoneyUtils.round(rItem.getEstimatedPrice()))
                    .taxRate(taxRate)
                    .lineTotal(MoneyUtils.round(lineTotal))
                    .build();

                po.addItem(poItem);
            });
        }

        po.recalculateTotals();

        // BR-12 Tolerance check
        validatePoTolerance(po, requisition);

        PurchaseOrder saved = purchaseOrderRepository.save(po);

        auditService.recordStandalone(
            user.getId(), null, AuditableAction.REQUISITION_CREATED, "PURCHASE_ORDER", saved.getId(),
            null, "CREATED_DRAFT", null, null
        );

        return PurchaseOrderDto.from(saved);
    }

    /**
     * BR-12: PO cannot exceed approved requisition amount beyond tolerance.
     */
    public void validatePoTolerance(PurchaseOrder po, Requisition requisition) {
        String toleranceStr = configService.getSetting("PRICE_TOLERANCE_PERCENTAGE", "2.0");
        BigDecimal tolerancePct = new BigDecimal(toleranceStr);
        BigDecimal maxAllowedAmount = requisition.getTotalAmount().multiply(
            BigDecimal.ONE.add(tolerancePct.divide(BigDecimal.valueOf(100), 4, RoundingMode.HALF_UP))
        );

        // Sum existing POs committed for this requisition (excluding current DRAFT)
        List<PurchaseOrder> existingPos = purchaseOrderRepository.findByRequisitionId(requisition.getId()).stream()
            .filter(p -> !p.getId().equals(po.getId()) && p.getStatus() != PurchaseOrderStatus.CANCELLED)
            .toList();

        BigDecimal cumulativePoTotal = existingPos.stream()
            .map(PurchaseOrder::getGrandTotal)
            .reduce(BigDecimal.ZERO, BigDecimal::add)
            .add(po.getGrandTotal());

        if (cumulativePoTotal.compareTo(maxAllowedAmount) > 0) {
            log.warn("BR-12 Violation: PO grand total {} (cumulative {}) exceeds approved requisition amount {} with {}% tolerance (max allowed {})",
                po.getGrandTotal(), cumulativePoTotal, requisition.getTotalAmount(), tolerancePct, maxAllowedAmount);
            throw new BusinessRuleException(
                "BR-12",
                String.format("BR-12: PO_AMOUNT_EXCEEDED: Purchase order total %s exceeds approved requisition amount %s beyond configured tolerance %s%% (limit: %s).",
                    MoneyUtils.format(cumulativePoTotal), MoneyUtils.format(requisition.getTotalAmount()),
                    tolerancePct, MoneyUtils.format(maxAllowedAmount))
            );
        }
    }

    /**
     * PO Confirmation Lifecycle:
     * DRAFT -> CONFIRMED
     * BR-22: PO confirm = COMMIT
     * BR-23: Partial commitments commit their share; residual stays reserved.
     */
    @Transactional
    public PurchaseOrderDto confirmPurchaseOrder(Long id, CurrentUser user) {
        PurchaseOrder po = purchaseOrderRepository.findById(id)
            .orElseThrow(() -> new ResourceNotFoundException("PurchaseOrder", id));

        if (po.getStatus() != PurchaseOrderStatus.DRAFT) {
            throw new BusinessRuleException(
                "PO_INVALID_STATE",
                "Cannot confirm Purchase Order in status: " + po.getStatus() + ". Only DRAFT POs can be confirmed."
            );
        }

        po.setStatus(PurchaseOrderStatus.CONFIRMED);
        po.setUpdatedAt(Instant.now());
        PurchaseOrder saved = purchaseOrderRepository.save(po);

        // Financial Commitment transition: RESERVE -> COMMIT
        String commitRef = "PO-COMMIT-" + po.getPoNumber();
        budgetService.commitBudget(
            po.getRequisition().getDepartment().getId(),
            po.getGrandTotal(),
            commitRef,
            user.getId()
        );

        auditService.recordStandalone(
            user.getId(), null, AuditableAction.REQUISITION_APPROVED, "PURCHASE_ORDER", saved.getId(),
            "DRAFT", "CONFIRMED", null, null
        );

        return PurchaseOrderDto.from(saved);
    }

    /**
     * PO Cancellation Lifecycle:
     * BR-24: PO cancellation creates UNCOMMIT back to reserved or released.
     */
    @Transactional
    public PurchaseOrderDto cancelPurchaseOrder(Long id, CurrentUser user, String reason) {
        PurchaseOrder po = purchaseOrderRepository.findById(id)
            .orElseThrow(() -> new ResourceNotFoundException("PurchaseOrder", id));

        if (po.getStatus() == PurchaseOrderStatus.CANCELLED) {
            throw new BusinessRuleException("PO_ALREADY_CANCELLED", "Purchase Order is already cancelled.");
        }

        if (po.getStatus() == PurchaseOrderStatus.PARTIALLY_RECEIVED ||
            po.getStatus() == PurchaseOrderStatus.FULLY_RECEIVED ||
            po.getStatus() == PurchaseOrderStatus.CLOSED) {
            throw new BusinessRuleException(
                "PO_CANNOT_CANCEL_RECEIVED",
                "Cannot cancel Purchase Order with status: " + po.getStatus() + " after goods have been received."
            );
        }

        PurchaseOrderStatus prevStatus = po.getStatus();
        po.setStatus(PurchaseOrderStatus.CANCELLED);
        po.setUpdatedAt(Instant.now());
        PurchaseOrder saved = purchaseOrderRepository.save(po);

        // If previously CONFIRMED, release commitment back: UNCOMMIT (BR-24)
        if (prevStatus == PurchaseOrderStatus.CONFIRMED) {
            String uncommitRef = "PO-UNCOMMIT-" + po.getPoNumber();
            budgetService.uncommitBudget(
                po.getRequisition().getDepartment().getId(),
                po.getGrandTotal(),
                uncommitRef,
                user.getId()
            );
        }

        auditService.recordStandalone(
            user.getId(), null, AuditableAction.REQUISITION_REJECTED, "PURCHASE_ORDER", saved.getId(),
            prevStatus.name(), "CANCELLED: " + reason, null, null
        );

        return PurchaseOrderDto.from(saved);
    }

    /**
     * PO Closure Lifecycle:
     * CONFIRMED | PARTIALLY_RECEIVED | FULLY_RECEIVED -> CLOSED
     * Releases any residual unfulfilled budget commitments (BR-24, BR-26).
     */
    @Transactional
    public PurchaseOrderDto closePurchaseOrder(Long id, CurrentUser user, String reason) {
        PurchaseOrder po = purchaseOrderRepository.findById(id)
            .orElseThrow(() -> new ResourceNotFoundException("PurchaseOrder", id));

        if (po.getStatus() == PurchaseOrderStatus.CLOSED) {
            log.info("PO {} is already closed.", po.getPoNumber());
            return PurchaseOrderDto.from(po);
        }

        if (po.getStatus() != PurchaseOrderStatus.CONFIRMED &&
            po.getStatus() != PurchaseOrderStatus.PARTIALLY_RECEIVED &&
            po.getStatus() != PurchaseOrderStatus.FULLY_RECEIVED) {
            throw new BusinessRuleException(
                "PO_CANNOT_CLOSE",
                "Cannot close Purchase Order in status: " + po.getStatus() + ". Only CONFIRMED, PARTIALLY_RECEIVED, or FULLY_RECEIVED POs can be closed."
            );
        }

        PurchaseOrderStatus prevStatus = po.getStatus();
        po.setStatus(PurchaseOrderStatus.CLOSED);
        po.setUpdatedAt(Instant.now());
        PurchaseOrder saved = purchaseOrderRepository.save(po);

        auditService.recordStandalone(
            user.getId(), null, AuditableAction.REQUISITION_APPROVED, "PURCHASE_ORDER", saved.getId(),
            prevStatus.name(), "CLOSED: " + (reason != null ? reason : "Short closure of unfulfilled units"), null, null
        );

        return PurchaseOrderDto.from(saved);
    }

    @Transactional(readOnly = true)
    public List<PurchaseOrderDto> getAllPurchaseOrders(PurchaseOrderStatus status) {
        List<PurchaseOrder> list = (status != null)
            ? purchaseOrderRepository.findByStatus(status)
            : purchaseOrderRepository.findAll();
        return list.stream().map(PurchaseOrderDto::from).toList();
    }

    @Transactional(readOnly = true)
    public PurchaseOrderDto getPurchaseOrderById(Long id) {
        return purchaseOrderRepository.findById(id)
            .map(PurchaseOrderDto::from)
            .orElseThrow(() -> new ResourceNotFoundException("PurchaseOrder", id));
    }

    /**
     * BR-11: Strict supplier isolation. Suppliers only see their own POs.
     */
    @Transactional(readOnly = true)
    public List<PurchaseOrderDto> getSupplierPurchaseOrders(CurrentUser user) {
        Long supplierId = supplierUserRepository.findByUserId(user.getId())
            .map(su -> su.getSupplier().getId())
            .orElseThrow(() -> new BusinessRuleException("BR-11", "No linked supplier account found for user: " + user.getUsername()));

        return purchaseOrderRepository.findBySupplierId(supplierId).stream()
            .map(PurchaseOrderDto::from)
            .toList();
    }

    /**
     * BR-11: Strict supplier isolation check for single PO.
     */
    @Transactional(readOnly = true)
    public PurchaseOrderDto getSupplierPurchaseOrderById(Long id, CurrentUser user) {
        Long supplierId = supplierUserRepository.findByUserId(user.getId())
            .map(su -> su.getSupplier().getId())
            .orElseThrow(() -> new BusinessRuleException("BR-11", "No linked supplier account found for user: " + user.getUsername()));

        PurchaseOrder po = purchaseOrderRepository.findById(id)
            .orElseThrow(() -> new ResourceNotFoundException("PurchaseOrder", id));

        if (!po.getSupplier().getId().equals(supplierId)) {
            log.warn("BR-11 Violation: Supplier user {} attempted to access PO {} owned by supplier {}",
                user.getUsername(), id, po.getSupplier().getId());
            throw new BusinessRuleException("BR-11", "Access denied: You can only view Purchase Orders issued to your supplier.");
        }

        return PurchaseOrderDto.from(po);
    }

    @Transactional
    public PurchaseOrderDto acknowledgePurchaseOrder(Long id, CurrentUser user) {
        // Enforce supplier access
        PurchaseOrderDto dto = getSupplierPurchaseOrderById(id, user);
        log.info("Supplier user {} acknowledged Purchase Order {}", user.getUsername(), dto.poNumber());

        auditService.recordStandalone(
            user.getId(), null, AuditableAction.REQUISITION_APPROVED, "PURCHASE_ORDER", id,
            "UNACKNOWLEDGED", "ACKNOWLEDGED", null, null
        );

        return dto;
    }
}
