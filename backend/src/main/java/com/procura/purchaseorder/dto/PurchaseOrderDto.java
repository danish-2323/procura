package com.procura.purchaseorder.dto;

import com.procura.purchaseorder.domain.PurchaseOrder;
import com.procura.purchaseorder.domain.PurchaseOrderStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public record PurchaseOrderDto(
    Long id,
    String poNumber,
    Integer version,
    Long supplierId,
    String supplierCompanyName,
    Long requisitionId,
    String requisitionNumber,
    Long quotationId,
    Long shipToWarehouseId,
    String shipToWarehouseName,
    PurchaseOrderStatus status,
    BigDecimal subtotal,
    BigDecimal taxTotal,
    BigDecimal grandTotal,
    String currency,
    List<PurchaseOrderItemDto> items,
    Instant createdAt,
    Instant updatedAt
) {
    public static PurchaseOrderDto from(PurchaseOrder po) {
        return new PurchaseOrderDto(
            po.getId(),
            po.getPoNumber(),
            po.getVersion(),
            po.getSupplier().getId(),
            po.getSupplier().getCompanyName(),
            po.getRequisition().getId(),
            po.getRequisition().getRequisitionNumber(),
            po.getQuotation() != null ? po.getQuotation().getId() : null,
            po.getShipToWarehouse().getId(),
            po.getShipToWarehouse().getName(),
            po.getStatus(),
            po.getSubtotal(),
            po.getTaxTotal(),
            po.getGrandTotal(),
            po.getCurrency(),
            po.getItems().stream().map(PurchaseOrderItemDto::from).toList(),
            po.getCreatedAt(),
            po.getUpdatedAt()
        );
    }
}
