package com.procura.payment.repo;

import com.procura.payment.domain.PaymentBatch;
import com.procura.payment.domain.PaymentBatchStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface PaymentBatchRepository extends JpaRepository<PaymentBatch, Long> {
    Optional<PaymentBatch> findByBatchReference(String batchReference);
    List<PaymentBatch> findByStatus(PaymentBatchStatus status);
}
