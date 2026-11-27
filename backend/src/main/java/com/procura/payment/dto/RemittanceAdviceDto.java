package com.procura.payment.dto;

import com.procura.payment.domain.RemittanceAdvice;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public record RemittanceAdviceDto(
    Long id,
    String remittanceReference,
    Long paymentId,
    String paymentReference,
    Long supplierId,
    String supplierName,
    String recipientEmail,
    String deliveryStatus,
    String deliveryNotes,
    Instant sentAt,
    BigDecimal totalAmount,
    String currency,
    String paymentMethod,
    List<RemittanceLineDto> lines
) {
    public record RemittanceLineDto(
        String invoiceNumber,
        BigDecimal amountPaid
    ) {}

    public static RemittanceAdviceDto from(RemittanceAdvice r) {
        var payment = r.getPayment();
        var lines = payment.getAllocations().stream()
            .map(a -> new RemittanceLineDto(a.getInvoice().getInvoiceNumber(), a.getAllocatedAmount()))
            .toList();

        return new RemittanceAdviceDto(
            r.getId(),
            r.getRemittanceReference(),
            payment.getId(),
            payment.getPaymentReference(),
            r.getSupplier().getId(),
            r.getSupplier().getCompanyName(),
            r.getRecipientEmail(),
            r.getDeliveryStatus(),
            r.getDeliveryNotes(),
            r.getSentAt(),
            payment.getAmount(),
            payment.getCurrency(),
            payment.getPaymentMethod(),
            lines
        );
    }
}
