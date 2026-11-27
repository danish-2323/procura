package com.procura.budget.repo;

import com.procura.budget.domain.BudgetEntryType;
import com.procura.budget.domain.BudgetLedgerEntry;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

@Repository
public interface BudgetLedgerRepository extends JpaRepository<BudgetLedgerEntry, Long> {

    Optional<BudgetLedgerEntry> findByBusinessRef(String businessRef);

    boolean existsByBusinessRef(String businessRef);

    List<BudgetLedgerEntry> findAllByDepartmentIdOrderByCreatedAtDesc(Long departmentId);

    @Query("SELECT COALESCE(SUM(b.amount), 0.00) FROM BudgetLedgerEntry b WHERE b.departmentId = :deptId AND b.entryType = :entryType")
    BigDecimal sumAmountByDepartmentAndType(@Param("deptId") Long deptId, @Param("entryType") BudgetEntryType entryType);
}
