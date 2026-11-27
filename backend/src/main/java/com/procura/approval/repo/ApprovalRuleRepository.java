package com.procura.approval.repo;

import com.procura.approval.domain.ApprovalRule;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.util.List;

@Repository
public interface ApprovalRuleRepository extends JpaRepository<ApprovalRule, Long> {

    @Query("""
        SELECT r FROM ApprovalRule r
        WHERE :amount >= r.minAmount AND :amount <= r.maxAmount
          AND (r.departmentId IS NULL OR r.departmentId = :deptId)
        ORDER BY r.sequence ASC
    """)
    List<ApprovalRule> findApplicableRules(
        @Param("amount") BigDecimal amount,
        @Param("deptId") Long deptId
    );
}
