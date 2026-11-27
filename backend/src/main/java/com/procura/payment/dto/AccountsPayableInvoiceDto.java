package com.procura.payment.dto;

import java.math.BigDecimal;
import java.time.Instant;

public record AccountsPayableInvoiceDto(
    Long invoiceId,
    String invoiceNumber,
    Long supplierId,
    String supplierName,
    Long departmentId,
    String departmentName,
    BigDecimal approvedAmount,
    BigDecimal amountPaid,
    BigDecimal outstandingAmount,
    String paymentStatus, // READY_FOR_PAYMENT, PARTIALLY_PAID, PAID
    String currency,
    Instant createdAt
) {}
