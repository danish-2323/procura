package com.procura.payment.repo;

import com.procura.payment.domain.Payment;
import com.procura.payment.domain.PaymentStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface PaymentRepository extends JpaRepository<Payment, Long> {
    Optional<Payment> findByPaymentReference(String paymentReference);
    List<Payment> findBySupplierId(Long supplierId);
    List<Payment> findByStatus(PaymentStatus status);
    List<Payment> findByBatchId(Long batchId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT p FROM Payment p WHERE p.id = :id")
    Optional<Payment> findByIdForUpdate(@Param("id") Long id);

    @Query("SELECT p FROM Payment p LEFT JOIN FETCH p.allocations a LEFT JOIN FETCH a.invoice JOIN FETCH p.supplier WHERE p.id = :id")
    Optional<Payment> findByIdWithDetails(@Param("id") Long id);

    @Query("SELECT p FROM Payment p JOIN FETCH p.supplier WHERE p.id = :id")
    Optional<Payment> findByIdWithSupplier(@Param("id") Long id);
}

