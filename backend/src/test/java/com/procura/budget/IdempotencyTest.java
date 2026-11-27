package com.procura.budget;

import com.procura.budget.domain.BudgetLedgerEntry;
import com.procura.budget.repo.BudgetLedgerRepository;
import com.procura.budget.service.BudgetService;
import com.procura.department.domain.Department;
import com.procura.department.repo.DepartmentRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
class IdempotencyTest {

    @Autowired
    private BudgetService budgetService;

    @Autowired
    private BudgetLedgerRepository budgetLedgerRepository;

    @Autowired
    private DepartmentRepository departmentRepository;

    @Test
    @DisplayName("BR-26: Ledger operations are idempotent via unique business_ref")
    void br26_ledgerIdempotency() {
        Department dept = departmentRepository.findByNameAndIsDeletedFalse("Engineering")
            .orElseGet(() -> departmentRepository.save(Department.builder()
                .name("Engineering")
                .budgetTotal(BigDecimal.valueOf(5000000))
                .currency("INR")
                .fiscalYear("2026-2027")
                .isDeleted(false)
                .build()));

        String idempotencyRef = "REQ-2026-9999:RESERVE";

        // First reservation
        BudgetLedgerEntry first = budgetService.reserveBudget(dept.getId(), BigDecimal.valueOf(25000), idempotencyRef, 1L);
        assertThat(first.getId()).isNotNull();

        // Duplicate call with exact same business_ref
        BudgetLedgerEntry duplicate = budgetService.reserveBudget(dept.getId(), BigDecimal.valueOf(25000), idempotencyRef, 1L);

        // Must return the existing entry without inserting a second row
        assertThat(duplicate.getId()).isEqualTo(first.getId());
        assertThat(budgetLedgerRepository.findAllByDepartmentIdOrderByCreatedAtDesc(dept.getId())
            .stream().filter(e -> e.getBusinessRef().equals(idempotencyRef)).count()).isEqualTo(1);
    }
}
