package com.procura.rfq.domain;

import com.procura.requisition.domain.RequisitionItem;
import jakarta.persistence.*;
import lombok.*;

@Entity
@Table(name = "rfq_items")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class RfqItem {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "rfq_id", nullable = false)
    private Rfq rfq;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "requisition_item_id", nullable = false)
    private RequisitionItem requisitionItem;

    @Column(name = "quantity", nullable = false)
    private Integer quantity;
}
