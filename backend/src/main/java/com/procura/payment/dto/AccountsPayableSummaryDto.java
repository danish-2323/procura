package com.procura.payment.dto;

import java.math.BigDecimal;

public record AccountsPayableSummaryDto(
    BigDecimal totalOutstandingPayable,
    BigDecimal totalReadyForPayment,
    BigDecimal totalScheduled,
    BigDecimal totalPaidThisMonth,
    long pendingApprovalsCount,
    long failedPaymentsCount,
    long eligibleInvoicesCount
) {}
