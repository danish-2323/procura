package com.procura.rfq.domain;

import com.procura.requisition.domain.RequisitionItem;
import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;

@Entity
@Table(name = "rfq_awards")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class RfqAward {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "rfq_id", nullable = false)
    private Rfq rfq;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "quotation_id", nullable = false)
    private Quotation quotation;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "requisition_item_id", nullable = false)
    private RequisitionItem requisitionItem;

    @Column(name = "awarded_qty", nullable = false)
    private Integer awardedQty;

    @Column(name = "created_at", nullable = false, updatable = false)
    @Builder.Default
    private Instant createdAt = Instant.now();
}
