package com.procura.payment.repo;

import com.procura.payment.domain.PaymentApproval;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface PaymentApprovalRepository extends JpaRepository<PaymentApproval, Long> {
    List<PaymentApproval> findByPaymentIdOrderBySequenceAsc(Long paymentId);
}
