package com.procura.rfq.repo;

import com.procura.rfq.domain.QuotationScore;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface QuotationScoreRepository extends JpaRepository<QuotationScore, Long> {
    Optional<QuotationScore> findByQuotationId(Long quotationId);
}
