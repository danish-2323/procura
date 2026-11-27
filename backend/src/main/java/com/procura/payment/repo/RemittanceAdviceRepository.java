package com.procura.payment.repo;

import com.procura.payment.domain.RemittanceAdvice;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface RemittanceAdviceRepository extends JpaRepository<RemittanceAdvice, Long> {
    Optional<RemittanceAdvice> findByRemittanceReference(String remittanceReference);
    List<RemittanceAdvice> findBySupplierId(Long supplierId);
    Optional<RemittanceAdvice> findByPaymentId(Long paymentId);
}
