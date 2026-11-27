package com.procura.payment.service;

import com.procura.invoice.domain.Invoice;
import com.procura.invoice.domain.InvoiceStatus;
import com.procura.invoice.repo.InvoiceRepository;
import com.procura.payment.domain.Payment;
import com.procura.payment.domain.PaymentStatus;
import com.procura.payment.dto.AccountsPayableInvoiceDto;
import com.procura.payment.dto.AccountsPayableSummaryDto;
import com.procura.payment.repo.PaymentAllocationRepository;
import com.procura.payment.repo.PaymentRepository;
import com.procura.shared.money.MoneyUtils;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
public class AccountsPayableService {

    private final InvoiceRepository invoiceRepository;
    private final PaymentAllocationRepository allocationRepository;
    private final PaymentRepository paymentRepository;

    @Transactional(readOnly = true)
    public AccountsPayableSummaryDto getSummary() {
        List<Invoice> allInvoices = invoiceRepository.findAll();

        BigDecimal totalOutstanding = BigDecimal.ZERO;
        BigDecimal totalReady = BigDecimal.ZERO;
        long eligibleCount = 0;

        for (Invoice inv : allInvoices) {
            if (inv.getStatus() == InvoiceStatus.READY_FOR_PAYMENT || inv.getStatus() == InvoiceStatus.PARTIALLY_PAID) {
                eligibleCount++;
                BigDecimal settled = allocationRepository.sumSettledAmountByInvoiceId(inv.getId());
                BigDecimal out = inv.getTotal().subtract(settled).max(BigDecimal.ZERO);
                totalOutstanding = totalOutstanding.add(out);

                if (inv.getStatus() == InvoiceStatus.READY_FOR_PAYMENT) {
                    totalReady = totalReady.add(inv.getTotal());
                }
            }
        }

        List<Payment> scheduledPayments = paymentRepository.findByStatus(PaymentStatus.SCHEDULED);
        BigDecimal totalScheduled = scheduledPayments.stream()
            .map(Payment::getAmount)
            .reduce(BigDecimal.ZERO, BigDecimal::add);

        // Paid this month
        Instant monthAgo = Instant.now().minus(30, ChronoUnit.DAYS);
        List<Payment> paidPayments = paymentRepository.findByStatus(PaymentStatus.PAID);
        BigDecimal totalPaidThisMonth = paidPayments.stream()
            .filter(p -> p.getExecutedAt() != null && p.getExecutedAt().isAfter(monthAgo))
            .map(Payment::getAmount)
            .reduce(BigDecimal.ZERO, BigDecimal::add);

        long pendingApprovals = paymentRepository.findByStatus(PaymentStatus.PENDING_APPROVAL).size();
        long failedCount = paymentRepository.findByStatus(PaymentStatus.FAILED).size();

        return new AccountsPayableSummaryDto(
            MoneyUtils.round(totalOutstanding),
            MoneyUtils.round(totalReady),
            MoneyUtils.round(totalScheduled),
            MoneyUtils.round(totalPaidThisMonth),
            pendingApprovals,
            failedCount,
            eligibleCount
        );
    }

    @Transactional(readOnly = true)
    public List<AccountsPayableInvoiceDto> getAccountsPayableInvoices() {
        List<Invoice> invoices = invoiceRepository.findAll();
        List<AccountsPayableInvoiceDto> result = new ArrayList<>();

        for (Invoice inv : invoices) {
            if (inv.getStatus() == InvoiceStatus.READY_FOR_PAYMENT ||
                inv.getStatus() == InvoiceStatus.PARTIALLY_PAID ||
                inv.getStatus() == InvoiceStatus.PAID) {

                BigDecimal settled = allocationRepository.sumSettledAmountByInvoiceId(inv.getId());
                BigDecimal outstanding = inv.getTotal().subtract(settled).max(BigDecimal.ZERO);

                Long deptId = (inv.getPurchaseOrder() != null && inv.getPurchaseOrder().getRequisition() != null)
                    ? inv.getPurchaseOrder().getRequisition().getDepartment().getId() : null;
                String deptName = (inv.getPurchaseOrder() != null && inv.getPurchaseOrder().getRequisition() != null)
                    ? inv.getPurchaseOrder().getRequisition().getDepartment().getName() : "General";

                result.add(new AccountsPayableInvoiceDto(
                    inv.getId(),
                    inv.getInvoiceNumber(),
                    inv.getSupplier().getId(),
                    inv.getSupplier().getCompanyName(),
                    deptId,
                    deptName,
                    inv.getTotal(),
                    settled,
                    outstanding,
                    inv.getStatus().name(),
                    inv.getCurrency(),
                    inv.getCreatedAt()
                ));
            }
        }

        return result;
    }
}
