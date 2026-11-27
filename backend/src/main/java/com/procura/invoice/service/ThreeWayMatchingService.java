package com.procura.invoice.service;

import com.procura.config.service.ConfigService;
import com.procura.invoice.domain.Invoice;
import com.procura.invoice.domain.InvoiceItem;
import com.procura.invoice.domain.InvoiceMatchDiscrepancy;
import com.procura.invoice.domain.InvoiceStatus;
import com.procura.invoice.repo.InvoiceItemRepository;
import com.procura.invoice.repo.InvoiceMatchDiscrepancyRepository;
import com.procura.invoice.repo.InvoiceRepository;
import com.procura.purchaseorder.domain.PurchaseOrder;
import com.procura.purchaseorder.domain.PurchaseOrderItem;
import com.procura.receiving.domain.GoodsReceiptItem;
import com.procura.receiving.repo.GoodsReceiptItemRepository;
import com.procura.shared.money.MoneyUtils;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
public class ThreeWayMatchingService {

    private final InvoiceRepository invoiceRepository;
    private final InvoiceItemRepository invoiceItemRepository;
    private final InvoiceMatchDiscrepancyRepository discrepancyRepository;
    private final GoodsReceiptItemRepository goodsReceiptItemRepository;
    private final ConfigService configService;

    /**
     * BR-28: Cumulative 3-Way Match comparing PO, Goods Receipts, and Invoice.
     * Price tolerance: Configurable (default 2.0%)
     * Quantity tolerance: Configurable (default 0.0%)
     */
    @Transactional
    public Invoice executeThreeWayMatch(Invoice invoice) {
        log.info("Executing 3-way match for Invoice: {} (PO: {})", invoice.getInvoiceNumber(), invoice.getPurchaseOrder().getPoNumber());
        invoice.setStatus(InvoiceStatus.MATCHING);

        // Fetch tolerance settings
        String priceTolStr = configService.getSetting("PRICE_TOLERANCE_PERCENTAGE", "2.0");
        String qtyTolStr = configService.getSetting("QUANTITY_TOLERANCE_PERCENTAGE", "0.0");
        BigDecimal priceTolPct = new BigDecimal(priceTolStr);
        BigDecimal qtyTolPct = new BigDecimal(qtyTolStr);

        PurchaseOrder po = invoice.getPurchaseOrder();
        List<InvoiceMatchDiscrepancy> newDiscrepancies = new ArrayList<>();

        for (InvoiceItem invItem : invoice.getItems()) {
            PurchaseOrderItem poItem = invItem.getPoItem();
            if (poItem == null) {
                // Item does not map to PO line
                InvoiceMatchDiscrepancy disc = InvoiceMatchDiscrepancy.builder()
                    .invoice(invoice)
                    .invoiceItem(invItem)
                    .discrepancyType("UNMAPPED_ITEM")
                    .expectedValue("Valid PO Item")
                    .actualValue("No PO Item")
                    .varianceAmount(invItem.getLineTotal())
                    .reason("Invoice line item '" + invItem.getDescription() + "' does not map to any item on PO " + po.getPoNumber())
                    .build();
                newDiscrepancies.add(disc);
                continue;
            }

            // 1. Price Matching (with tolerance)
            BigDecimal poUnitPrice = poItem.getUnitPrice();
            BigDecimal invUnitPrice = invItem.getUnitPrice();
            BigDecimal priceDiff = invUnitPrice.subtract(poUnitPrice);
            BigDecimal priceDiffAbs = priceDiff.abs();

            BigDecimal maxAllowedPriceVariance = poUnitPrice.multiply(priceTolPct).divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP);

            if (priceDiff.compareTo(maxAllowedPriceVariance) > 0) {
                // Price exceeds tolerance
                InvoiceMatchDiscrepancy disc = InvoiceMatchDiscrepancy.builder()
                    .invoice(invoice)
                    .invoiceItem(invItem)
                    .discrepancyType("PRICE_VARIANCE")
                    .expectedValue("PO Price: " + MoneyUtils.format(poUnitPrice) + " (Max: " + MoneyUtils.format(poUnitPrice.add(maxAllowedPriceVariance)) + ")")
                    .actualValue("Invoice Price: " + MoneyUtils.format(invUnitPrice))
                    .varianceAmount(priceDiff.multiply(BigDecimal.valueOf(invItem.getQuantity())))
                    .reason(String.format("Unit price %s exceeds PO unit price %s beyond allowed %s%% tolerance (limit: %s)",
                        MoneyUtils.format(invUnitPrice), MoneyUtils.format(poUnitPrice), priceTolPct, MoneyUtils.format(poUnitPrice.add(maxAllowedPriceVariance))))
                    .build();
                newDiscrepancies.add(disc);
            }

            // 2. Quantity Matching: Compare against ACCEPTED receipt quantities only (BR-28, BR-29)
            List<GoodsReceiptItem> receiptItems = goodsReceiptItemRepository.findByPoItemId(poItem.getId());
            int totalAcceptedQty = receiptItems.stream()
                .mapToInt(GoodsReceiptItem::getAcceptedQty)
                .sum();

            // Calculate cumulative quantities already invoiced on PREVIOUS approved/matched invoices for this PO line
            List<InvoiceItem> previousInvoiceItems = invoiceItemRepository.findByPoItemId(poItem.getId()).stream()
                .filter(ii -> !ii.getInvoice().getId().equals(invoice.getId()))
                .filter(ii -> ii.getInvoice().getStatus() == InvoiceStatus.APPROVED ||
                              ii.getInvoice().getStatus() == InvoiceStatus.READY_FOR_PAYMENT ||
                              ii.getInvoice().getStatus() == InvoiceStatus.MATCHED)
                .toList();

            int previouslyInvoicedQty = previousInvoiceItems.stream()
                .mapToInt(InvoiceItem::getQuantity)
                .sum();

            int cumulativeInvoicedQty = previouslyInvoicedQty + invItem.getQuantity();

            if (cumulativeInvoicedQty > totalAcceptedQty) {
                // Invoicing beyond accepted goods receipts
                int overQty = cumulativeInvoicedQty - totalAcceptedQty;
                InvoiceMatchDiscrepancy disc = InvoiceMatchDiscrepancy.builder()
                    .invoice(invoice)
                    .invoiceItem(invItem)
                    .discrepancyType("QUANTITY_VARIANCE")
                    .expectedValue("Accepted GR Qty: " + totalAcceptedQty + " (Prev Invoiced: " + previouslyInvoicedQty + ")")
                    .actualValue("Cumulative Invoiced Qty: " + cumulativeInvoicedQty)
                    .varianceAmount(poItem.getUnitPrice().multiply(BigDecimal.valueOf(overQty)))
                    .reason(String.format("Cumulative invoiced quantity (%d) exceeds warehouse accepted receipt quantity (%d). Damaged and short goods are excluded (BR-28, BR-29).",
                        cumulativeInvoicedQty, totalAcceptedQty))
                    .build();
                newDiscrepancies.add(disc);
            }
        }

        // Save discrepancies
        if (!newDiscrepancies.isEmpty()) {
            discrepancyRepository.saveAll(newDiscrepancies);
            invoice.getDiscrepancies().addAll(newDiscrepancies);
            invoice.setStatus(InvoiceStatus.DISCREPANCY);
            log.warn("Invoice {} has {} matching discrepancies", invoice.getInvoiceNumber(), newDiscrepancies.size());
        } else {
            invoice.setStatus(InvoiceStatus.MATCHED);
            log.info("Invoice {} successfully MATCHED within tolerances", invoice.getInvoiceNumber());
        }

        invoice.setUpdatedAt(Instant.now());
        return invoiceRepository.save(invoice);
    }
}
