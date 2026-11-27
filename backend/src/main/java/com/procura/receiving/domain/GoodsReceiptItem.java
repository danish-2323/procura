package com.procura.receiving.domain;

import com.procura.purchaseorder.domain.PurchaseOrderItem;
import jakarta.persistence.*;
import lombok.*;

@Entity
@Table(name = "goods_receipt_items")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class GoodsReceiptItem {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "goods_receipt_id", nullable = false)
    private GoodsReceipt goodsReceipt;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "po_item_id", nullable = false)
    private PurchaseOrderItem poItem;

    @Column(name = "accepted_qty", nullable = false)
    @Builder.Default
    private Integer acceptedQty = 0;

    @Column(name = "damaged_qty", nullable = false)
    @Builder.Default
    private Integer damagedQty = 0;

    @Column(name = "missing_qty", nullable = false)
    @Builder.Default
    private Integer missingQty = 0;

    @Column(name = "remarks", columnDefinition = "TEXT")
    private String remarks;

    public int getTotalReceived() {
        return (acceptedQty != null ? acceptedQty : 0) +
               (damagedQty != null ? damagedQty : 0) +
               (missingQty != null ? missingQty : 0);
    }
}
