package com.procura.payment.domain;

import com.procura.supplier.domain.Supplier;
import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;

@Entity
@Table(name = "remittance_advices")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class RemittanceAdvice {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "remittance_reference", nullable = false, unique = true)
    private String remittanceReference;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "payment_id", nullable = false)
    private Payment payment;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "supplier_id", nullable = false)
    private Supplier supplier;

    @Column(name = "recipient_email", nullable = false)
    private String recipientEmail;

    @Column(name = "delivery_status", nullable = false)
    @Builder.Default
    private String deliveryStatus = "SENT"; // PENDING, SENT, FAILED

    @Column(name = "delivery_notes")
    private String deliveryNotes;

    @Column(name = "sent_at", nullable = false, updatable = false)
    @Builder.Default
    private Instant sentAt = Instant.now();
}
