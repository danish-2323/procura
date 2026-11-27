package com.procura.rfq.repo;

import com.procura.rfq.domain.Rfq;
import com.procura.rfq.domain.RfqStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

@Repository
public interface RfqRepository extends JpaRepository<Rfq, Long> {

    Optional<Rfq> findByRfqNumber(String rfqNumber);

    Optional<Rfq> findByRequisitionId(Long requisitionId);

    List<Rfq> findByStatusAndDeadlineBefore(RfqStatus status, Instant now);

    @Query("""
        SELECT r FROM Rfq r
        WHERE (:status IS NULL OR r.status = :status)
          AND (:search IS NULL OR LOWER(r.rfqNumber) LIKE LOWER(CONCAT('%', :search, '%')))
    """)
    Page<Rfq> searchRfqs(
            @Param("status") RfqStatus status,
            @Param("search") String search,
            Pageable pageable
    );

    @Query("""
        SELECT DISTINCT r FROM Rfq r
        JOIN r.invitedSuppliers rs
        WHERE rs.supplier.id = :supplierId
          AND (r.status IN ('PUBLISHED', 'CLOSED', 'AWARDED'))
    """)
    Page<Rfq> findInvitedRfqsForSupplier(
            @Param("supplierId") Long supplierId,
            Pageable pageable
    );
}
