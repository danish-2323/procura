package com.procura.invoice.domain;

import com.procura.purchaseorder.domain.PurchaseOrder;
import com.procura.supplier.domain.Supplier;
import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(name = "duplicate_invoice_queue")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class DuplicateInvoiceQueue {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "supplier_id", nullable = false)
    private Supplier supplier;

    @Column(name = "normalized_invoice_number", nullable = false, length = 100)
    private String normalizedInvoiceNumber;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "attempted_po_id")
    private PurchaseOrder attemptedPo;

    @Column(name = "attempted_amount", precision = 15, scale = 2)
    private BigDecimal attemptedAmount;

    @Column(name = "status", nullable = false, length = 30)
    @Builder.Default
    private String status = "PENDING_REVIEW";

    @Column(name = "notes", columnDefinition = "TEXT")
    private String notes;

    @Column(name = "detected_at", nullable = false, updatable = false)
    @Builder.Default
    private Instant detectedAt = Instant.now();
}
