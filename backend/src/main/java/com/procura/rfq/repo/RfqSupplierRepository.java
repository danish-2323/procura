package com.procura.rfq.repo;

import com.procura.rfq.domain.RfqSupplier;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface RfqSupplierRepository extends JpaRepository<RfqSupplier, RfqSupplier.RfqSupplierId> {

    List<RfqSupplier> findByRfqId(Long rfqId);

    Optional<RfqSupplier> findByRfqIdAndSupplierId(Long rfqId, Long supplierId);
}
