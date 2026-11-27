package com.procura.payment.repo;

import com.procura.payment.domain.OutboxStatus;
import com.procura.payment.domain.PaymentOutbox;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

@Repository
public interface PaymentOutboxRepository extends JpaRepository<PaymentOutbox, Long> {

    Optional<PaymentOutbox> findByEventReference(String eventReference);

    Optional<PaymentOutbox> findByPaymentId(Long paymentId);

    @Query("SELECT o FROM PaymentOutbox o WHERE o.status = :status OR (o.status = 'CLAIMED' AND o.claimedAt < :staleThreshold) ORDER BY o.createdAt ASC")
    List<PaymentOutbox> findPendingOrStale(
        @Param("status") OutboxStatus status,
        @Param("staleThreshold") Instant staleThreshold,
        Pageable pageable
    );
}
