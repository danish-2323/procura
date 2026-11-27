package com.procura.budget.service;

import com.procura.budget.domain.BudgetEntryType;
import com.procura.budget.domain.BudgetLedgerEntry;
import com.procura.budget.dto.BudgetSummaryDto;
import com.procura.budget.repo.BudgetLedgerRepository;
import com.procura.department.domain.Department;
import com.procura.department.repo.DepartmentRepository;
import com.procura.shared.exception.BusinessRuleException;
import com.procura.shared.exception.ResourceNotFoundException;
import com.procura.shared.money.MoneyUtils;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.Optional;

@Slf4j
@Service
@RequiredArgsConstructor
public class BudgetService {

    private final BudgetLedgerRepository budgetLedgerRepository;
    private final DepartmentRepository departmentRepository;

    @Transactional(readOnly = true)
    public BudgetSummaryDto getDepartmentBudgetSummary(Long departmentId) {
        Department department = departmentRepository.findById(departmentId)
            .filter(d -> !d.getIsDeleted())
            .orElseThrow(() -> new ResourceNotFoundException("Department", departmentId));

        BigDecimal allocated = department.getBudgetTotal();
        BigDecimal reservedSum = budgetLedgerRepository.sumAmountByDepartmentAndType(departmentId, BudgetEntryType.RESERVE);
        BigDecimal releasedSum = budgetLedgerRepository.sumAmountByDepartmentAndType(departmentId, BudgetEntryType.RELEASE);
        BigDecimal netReserved = MoneyUtils.round(reservedSum.subtract(releasedSum).max(BigDecimal.ZERO));

        BigDecimal committedSum = budgetLedgerRepository.sumAmountByDepartmentAndType(departmentId, BudgetEntryType.COMMIT);
        BigDecimal uncommittedSum = budgetLedgerRepository.sumAmountByDepartmentAndType(departmentId, BudgetEntryType.UNCOMMIT);
        BigDecimal netCommitted = MoneyUtils.round(committedSum.subtract(uncommittedSum).max(BigDecimal.ZERO));

        BigDecimal spentSum = MoneyUtils.round(budgetLedgerRepository.sumAmountByDepartmentAndType(departmentId, BudgetEntryType.SPEND));

        BigDecimal totalUsed = netReserved.add(netCommitted).add(spentSum);
        BigDecimal available = MoneyUtils.round(allocated.subtract(totalUsed));

        return new BudgetSummaryDto(
            departmentId,
            department.getName(),
            allocated,
            netReserved,
            netCommitted,
            spentSum,
            available,
            department.getCurrency()
        );
    }

    /**
     * BR-08: Approval fails with BUDGET_EXCEEDED if remaining available budget is insufficient.
     */
    @Transactional(readOnly = true)
    public void checkBudgetAvailability(Long departmentId, BigDecimal requiredAmount) {
        BudgetSummaryDto summary = getDepartmentBudgetSummary(departmentId);
        if (summary.available().compareTo(requiredAmount) < 0) {
            log.warn("BR-08: Budget exceeded for department {}. Required: {}, Available: {}",
                departmentId, requiredAmount, summary.available());
            throw new BusinessRuleException(
                "BR-08",
                String.format("BUDGET_EXCEEDED: Requisition amount (%s %s) exceeds available departmental budget (%s %s). Available budget is insufficient.",
                    MoneyUtils.format(requiredAmount), summary.currency(),
                    MoneyUtils.format(summary.available()), summary.currency())
            );
        }
    }

    /**
     * BR-21: Budget ledger is immutable, insert-only with unique business_ref.
     * BR-22: Final requisition approval = RESERVE.
     * BR-26: Ledger actions are idempotent via unique business_ref.
     * BR-27: All ledger entries carry currency (INR MVP default).
     */
    @Transactional
    public BudgetLedgerEntry reserveBudget(Long departmentId, BigDecimal amount, String businessRef, Long userId) {
        return recordLedgerEntry(departmentId, BudgetEntryType.RESERVE, amount, businessRef, userId, null);
    }

    /**
     * BR-22: Cancel requisition = RELEASE.
     * BR-26: Idempotent via unique business_ref.
     */
    @Transactional
    public BudgetLedgerEntry releaseBudget(Long departmentId, BigDecimal amount, String businessRef, Long userId) {
        return recordLedgerEntry(departmentId, BudgetEntryType.RELEASE, amount, businessRef, userId, null);
    }

    @Transactional
    public BudgetLedgerEntry commitBudget(Long departmentId, BigDecimal amount, String businessRef, Long userId) {
        return recordLedgerEntry(departmentId, BudgetEntryType.COMMIT, amount, businessRef, userId, null);
    }

    @Transactional
    public BudgetLedgerEntry uncommitBudget(Long departmentId, BigDecimal amount, String businessRef, Long userId) {
        return recordLedgerEntry(departmentId, BudgetEntryType.UNCOMMIT, amount, businessRef, userId, null);
    }

    @Transactional
    public BudgetLedgerEntry spendBudget(Long departmentId, BigDecimal amount, String businessRef, Long userId) {
        return recordLedgerEntry(departmentId, BudgetEntryType.SPEND, amount, businessRef, userId, null);
    }

    private BudgetLedgerEntry recordLedgerEntry(
        Long departmentId,
        BudgetEntryType entryType,
        BigDecimal amount,
        String businessRef,
        Long userId,
        Long reversesEntryId
    ) {
        // Idempotency check per BR-26
        Optional<BudgetLedgerEntry> existing = budgetLedgerRepository.findByBusinessRef(businessRef);
        if (existing.isPresent()) {
            log.info("BR-26: Budget ledger entry with businessRef '{}' already processed. Returning existing entry.", businessRef);
            return existing.get();
        }

        Department dept = departmentRepository.findById(departmentId)
            .filter(d -> !d.getIsDeleted())
            .orElseThrow(() -> new ResourceNotFoundException("Department", departmentId));

        BudgetLedgerEntry entry = BudgetLedgerEntry.builder()
            .departmentId(departmentId)
            .entryType(entryType)
            .amount(MoneyUtils.round(amount))
            .currency(dept.getCurrency() != null ? dept.getCurrency() : MoneyUtils.DEFAULT_CURRENCY)
            .businessRef(businessRef)
            .createdBy(userId)
            .reversesEntryId(reversesEntryId)
            .build();

        return budgetLedgerRepository.save(entry);
    }
}
