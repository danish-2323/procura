package com.procura.payment.repo;

import com.procura.payment.domain.PaymentApprovalPolicy;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.util.List;

@Repository
public interface PaymentApprovalPolicyRepository extends JpaRepository<PaymentApprovalPolicy, Long> {

    @Query("SELECT p FROM PaymentApprovalPolicy p WHERE p.currency = :currency " +
           "AND :amount >= p.minAmount " +
           "AND (p.maxAmount IS NULL OR :amount <= p.maxAmount) " +
           "ORDER BY p.approvalLevel ASC")
    List<PaymentApprovalPolicy> findApplicablePolicies(
        @Param("currency") String currency,
        @Param("amount") BigDecimal amount
    );

    List<PaymentApprovalPolicy> findByCurrencyOrderByMinAmountAscApprovalLevelAsc(String currency);
}
