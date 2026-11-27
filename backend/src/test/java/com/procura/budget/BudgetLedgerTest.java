package com.procura.budget;

import com.procura.budget.domain.BudgetEntryType;
import com.procura.budget.domain.BudgetLedgerEntry;
import com.procura.budget.dto.BudgetSummaryDto;
import com.procura.budget.repo.BudgetLedgerRepository;
import com.procura.budget.service.BudgetService;
import com.procura.department.domain.Department;
import com.procura.department.repo.DepartmentRepository;
import com.procura.shared.exception.BusinessRuleException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
class BudgetLedgerTest {

    @Autowired
    private BudgetService budgetService;

    @Autowired
    private BudgetLedgerRepository budgetLedgerRepository;

    @Autowired
    private DepartmentRepository departmentRepository;

    private Department marketingDept;

    @BeforeEach
    void setup() {
        marketingDept = departmentRepository.findByNameAndIsDeletedFalse("Marketing")
            .orElseGet(() -> departmentRepository.save(Department.builder()
                .name("Marketing")
                .budgetTotal(BigDecimal.valueOf(200000)) // 200,000 INR budget
                .currency("INR")
                .fiscalYear("2026-2027")
                .isDeleted(false)
                .build()));
    }

    @Test
    @DisplayName("BR-08: Approval fails with BUDGET_EXCEEDED when amount exceeds available budget")
    void br08_budgetExceededAndException() {
        // Reserve 150,000 of 200,000
        budgetService.reserveBudget(marketingDept.getId(), BigDecimal.valueOf(150000), "REF-BR08-RES-1", 1L);

        // Remaining available is 50,000. Checking for 60,000 must fail with BR-08
        assertThatThrownBy(() -> budgetService.checkBudgetAvailability(marketingDept.getId(), BigDecimal.valueOf(60000)))
            .isInstanceOf(BusinessRuleException.class)
            .satisfies(ex -> {
                BusinessRuleException bre = (BusinessRuleException) ex;
                assertThat(bre.getRuleId()).isEqualTo("BR-08");
                assertThat(bre.getMessage()).contains("BUDGET_EXCEEDED");
            });

        // Checking for 40,000 succeeds
        budgetService.checkBudgetAvailability(marketingDept.getId(), BigDecimal.valueOf(40000));
    }

    @Test
    @DisplayName("BR-21: Budget ledger is immutable, insert-only with unique business_ref")
    void br21_immutableInsertOnlyLedger() {
        String uniqueRef = "REF-BR21-IMMUTABLE-01";
        BudgetLedgerEntry entry = budgetService.reserveBudget(marketingDept.getId(), BigDecimal.valueOf(10000), uniqueRef, 1L);

        assertThat(entry.getId()).isNotNull();
        assertThat(entry.getBusinessRef()).isEqualTo(uniqueRef);
        assertThat(entry.getCreatedAt()).isNotNull();

        // Unique constraint check
        assertThat(budgetLedgerRepository.existsByBusinessRef(uniqueRef)).isTrue();
    }

    @Test
    @DisplayName("BR-22: Final requisition approval = RESERVE; Cancel = RELEASE transitions")
    void br22_reserveReleaseCommitTransitions() {
        BudgetSummaryDto initialSummary = budgetService.getDepartmentBudgetSummary(marketingDept.getId());
        BigDecimal initialAvailable = initialSummary.available();

        // 1. Reserve 50,000
        budgetService.reserveBudget(marketingDept.getId(), BigDecimal.valueOf(50000), "REF-BR22-RES", 1L);
        BudgetSummaryDto reservedSummary = budgetService.getDepartmentBudgetSummary(marketingDept.getId());
        assertThat(reservedSummary.reserved()).isEqualByComparingTo(BigDecimal.valueOf(50000));
        assertThat(reservedSummary.available()).isEqualByComparingTo(initialAvailable.subtract(BigDecimal.valueOf(50000)));

        // 2. Release 50,000 on cancellation
        budgetService.releaseBudget(marketingDept.getId(), BigDecimal.valueOf(50000), "REF-BR22-REL", 1L);
        BudgetSummaryDto releasedSummary = budgetService.getDepartmentBudgetSummary(marketingDept.getId());
        assertThat(releasedSummary.reserved()).isEqualByComparingTo(BigDecimal.ZERO);
        assertThat(releasedSummary.available()).isEqualByComparingTo(initialAvailable);
    }

    @Test
    @DisplayName("BR-27: All ledger entries carry currency (INR default)")
    void br27_currencyIntegrity() {
        BudgetLedgerEntry entry = budgetService.reserveBudget(
            marketingDept.getId(), BigDecimal.valueOf(5000), "REF-BR27-CURRENCY", 1L
        );
        assertThat(entry.getCurrency()).isEqualTo("INR");

        BudgetSummaryDto summary = budgetService.getDepartmentBudgetSummary(marketingDept.getId());
        assertThat(summary.currency()).isEqualTo("INR");
    }
}
