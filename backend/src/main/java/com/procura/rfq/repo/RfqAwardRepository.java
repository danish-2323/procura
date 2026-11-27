package com.procura.rfq.repo;

import com.procura.rfq.domain.RfqAward;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface RfqAwardRepository extends JpaRepository<RfqAward, Long> {
    List<RfqAward> findByRfqId(Long rfqId);
    boolean existsByRfqId(Long rfqId);
}
