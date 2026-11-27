package com.procura.rfq.domain;

import com.procura.supplier.domain.Supplier;
import jakarta.persistence.*;
import lombok.*;

import java.io.Serializable;
import java.time.Instant;

@Entity
@Table(name = "rfq_suppliers")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class RfqSupplier {

    @EmbeddedId
    private RfqSupplierId id;

    @ManyToOne(fetch = FetchType.LAZY)
    @MapsId("rfqId")
    @JoinColumn(name = "rfq_id", nullable = false)
    private Rfq rfq;

    @ManyToOne(fetch = FetchType.LAZY)
    @MapsId("supplierId")
    @JoinColumn(name = "supplier_id", nullable = false)
    private Supplier supplier;

    @Column(name = "invited_at", nullable = false)
    @Builder.Default
    private Instant invitedAt = Instant.now();

    @Embeddable
    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @EqualsAndHashCode
    public static class RfqSupplierId implements Serializable {
        private Long rfqId;
        private Long supplierId;
    }
}
