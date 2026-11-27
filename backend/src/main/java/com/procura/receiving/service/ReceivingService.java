package com.procura.receiving.service;

import com.procura.department.domain.Warehouse;
import com.procura.department.repo.WarehouseRepository;
import com.procura.inventory.service.InventoryService;
import com.procura.purchaseorder.domain.PurchaseOrder;
import com.procura.purchaseorder.domain.PurchaseOrderItem;
import com.procura.purchaseorder.domain.PurchaseOrderStatus;
import com.procura.purchaseorder.repo.PurchaseOrderItemRepository;
import com.procura.purchaseorder.repo.PurchaseOrderRepository;
import com.procura.receiving.domain.GoodsReceipt;
import com.procura.receiving.domain.GoodsReceiptItem;
import com.procura.receiving.dto.CreateGoodsReceiptRequest;
import com.procura.receiving.dto.GoodsReceiptDto;
import com.procura.receiving.repo.GoodsReceiptItemRepository;
import com.procura.receiving.repo.GoodsReceiptRepository;
import com.procura.security.CurrentUser;
import com.procura.shared.audit.AuditService;
import com.procura.shared.audit.AuditableAction;
import com.procura.shared.exception.BusinessRuleException;
import com.procura.shared.exception.ResourceNotFoundException;
import com.procura.user.domain.User;
import com.procura.user.repo.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class ReceivingService {

    private final GoodsReceiptRepository goodsReceiptRepository;
    private final GoodsReceiptItemRepository goodsReceiptItemRepository;
    private final PurchaseOrderRepository purchaseOrderRepository;
    private final PurchaseOrderItemRepository purchaseOrderItemRepository;
    private final WarehouseRepository warehouseRepository;
    private final UserRepository userRepository;
    private final InventoryService inventoryService;
    private final AuditService auditService;

    /**
     * BR-13: Received quantity per line cannot exceed ordered minus previously received.
     * BR-29: Receipt segregation: accepted=available stock, damaged=quarantine, missing=short.
     * PO Lifecycle: Updates PO to PARTIALLY_RECEIVED or FULLY_RECEIVED.
     */
    @Transactional
    public GoodsReceiptDto createGoodsReceipt(CreateGoodsReceiptRequest req, CurrentUser currentUser) {
        PurchaseOrder po = purchaseOrderRepository.findById(req.purchaseOrderId())
            .orElseThrow(() -> new ResourceNotFoundException("PurchaseOrder", req.purchaseOrderId()));

        if (po.getStatus() != PurchaseOrderStatus.CONFIRMED &&
            po.getStatus() != PurchaseOrderStatus.PARTIALLY_RECEIVED) {
            throw new BusinessRuleException(
                "RECEIPT_PO_NOT_CONFIRMED",
                "RECEIPT_PO_NOT_CONFIRMED: Cannot receive goods for Purchase Order in status: " + po.getStatus() +
                ". Goods can only be received against CONFIRMED or PARTIALLY_RECEIVED POs."
            );
        }

        Warehouse warehouse = req.warehouseId() != null
            ? warehouseRepository.findById(req.warehouseId()).orElse(po.getShipToWarehouse())
            : po.getShipToWarehouse();

        User user = userRepository.findById(currentUser.getId())
            .orElseThrow(() -> new ResourceNotFoundException("User", currentUser.getId()));

        String receiptNumber = "GR-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();

        GoodsReceipt receipt = GoodsReceipt.builder()
            .receiptNumber(receiptNumber)
            .purchaseOrder(po)
            .warehouse(warehouse)
            .receivedBy(user)
            .build();

        for (CreateGoodsReceiptRequest.CreateGoodsReceiptItemRequest itemReq : req.items()) {
            PurchaseOrderItem poItem = purchaseOrderItemRepository.findById(itemReq.poItemId())
                .orElseThrow(() -> new ResourceNotFoundException("PurchaseOrderItem", itemReq.poItemId()));

            if (!poItem.getPurchaseOrder().getId().equals(po.getId())) {
                throw new BusinessRuleException(
                    "INVALID_PO_ITEM",
                    "Item " + poItem.getName() + " does not belong to PO " + po.getPoNumber()
                );
            }

            int accepted = itemReq.acceptedQty() != null ? itemReq.acceptedQty() : 0;
            int damaged = itemReq.damagedQty() != null ? itemReq.damagedQty() : 0;
            int missing = itemReq.missingQty() != null ? itemReq.missingQty() : 0;

            if (accepted < 0 || damaged < 0 || missing < 0) {
                throw new BusinessRuleException("INVALID_QTY", "Received quantities cannot be negative.");
            }

            int currentReceiptTotal = accepted + damaged + missing;
            if (currentReceiptTotal <= 0) {
                throw new BusinessRuleException("INVALID_QTY", "Total received quantity for item " + poItem.getName() + " must be greater than zero.");
            }

            // BR-13 Check: Calculate previously received quantity for this PO item
            List<GoodsReceiptItem> previousItems = goodsReceiptItemRepository.findByPoItemId(poItem.getId());
            int previouslyReceived = previousItems.stream()
                .mapToInt(GoodsReceiptItem::getTotalReceived)
                .sum();

            int remainingAllowed = poItem.getQuantity() - previouslyReceived;
            if (currentReceiptTotal > remainingAllowed) {
                log.warn("BR-13 Violation: Item {} ordered: {}, previously received: {}, attempting to receive: {}, allowed: {}",
                    poItem.getName(), poItem.getQuantity(), previouslyReceived, currentReceiptTotal, remainingAllowed);
                throw new BusinessRuleException(
                    "BR-13",
                    String.format("BR-13: OVER_RECEIVING: Received quantity (%d) for item '%s' exceeds remaining ordered quantity (%d). Ordered: %d, Previously received: %d.",
                        currentReceiptTotal, poItem.getName(), remainingAllowed, poItem.getQuantity(), previouslyReceived)
                );
            }

            GoodsReceiptItem grItem = GoodsReceiptItem.builder()
                .poItem(poItem)
                .acceptedQty(accepted)
                .damagedQty(damaged)
                .missingQty(missing)
                .remarks(itemReq.remarks())
                .build();

            receipt.addItem(grItem);
        }

        GoodsReceipt savedReceipt = goodsReceiptRepository.save(receipt);

        // BR-29 & Inventory Intake: Record stock updates in Inventory module
        for (GoodsReceiptItem grItem : savedReceipt.getItems()) {
            Long catalogItemId = (grItem.getPoItem().getRequisitionItem() != null)
                ? grItem.getPoItem().getRequisitionItem().getCatalogItemId()
                : null;

            inventoryService.recordGoodsReceiptIntake(
                catalogItemId,
                grItem.getPoItem().getName(),
                warehouse.getId(),
                grItem.getAcceptedQty(),
                grItem.getDamagedQty(),
                savedReceipt.getId(),
                savedReceipt.getReceiptNumber()
            );
        }

        // PO Receiving Status Evaluation
        updatePoReceivingStatus(po);

        auditService.recordStandalone(
            currentUser.getId(), null, AuditableAction.REQUISITION_APPROVED, "GOODS_RECEIPT", savedReceipt.getId(),
            null, "CREATED: " + savedReceipt.getReceiptNumber(), null, null
        );

        return GoodsReceiptDto.from(savedReceipt);
    }

    private void updatePoReceivingStatus(PurchaseOrder po) {
        boolean allLinesFullyReceived = true;
        boolean anyLineReceived = false;

        for (PurchaseOrderItem poItem : po.getItems()) {
            List<GoodsReceiptItem> grItems = goodsReceiptItemRepository.findByPoItemId(poItem.getId());
            int totalReceived = grItems.stream().mapToInt(GoodsReceiptItem::getTotalReceived).sum();

            if (totalReceived > 0) {
                anyLineReceived = true;
            }
            if (totalReceived < poItem.getQuantity()) {
                allLinesFullyReceived = false;
            }
        }

        if (allLinesFullyReceived) {
            po.setStatus(PurchaseOrderStatus.FULLY_RECEIVED);
        } else if (anyLineReceived) {
            po.setStatus(PurchaseOrderStatus.PARTIALLY_RECEIVED);
        }

        po.setUpdatedAt(Instant.now());
        purchaseOrderRepository.save(po);
    }

    @Transactional(readOnly = true)
    public List<GoodsReceiptDto> getAllReceipts() {
        return goodsReceiptRepository.findAllByOrderByReceivedAtDesc().stream()
            .map(GoodsReceiptDto::from)
            .toList();
    }

    @Transactional(readOnly = true)
    public List<GoodsReceiptDto> getReceiptsByPurchaseOrder(Long poId) {
        return goodsReceiptRepository.findByPurchaseOrderId(poId).stream()
            .map(GoodsReceiptDto::from)
            .toList();
    }

    @Transactional(readOnly = true)
    public GoodsReceiptDto getReceiptById(Long id) {
        return goodsReceiptRepository.findById(id)
            .map(GoodsReceiptDto::from)
            .orElseThrow(() -> new ResourceNotFoundException("GoodsReceipt", id));
    }
}
