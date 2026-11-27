package com.procura.rfq.repo;

import com.procura.rfq.domain.Quotation;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface QuotationRepository extends JpaRepository<Quotation, Long> {

    List<Quotation> findByRfqId(Long rfqId);

    List<Quotation> findBySupplierId(Long supplierId);

    Optional<Quotation> findByRfqIdAndSupplierId(Long rfqId, Long supplierId);
}
