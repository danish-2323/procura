package com.procura.payment.repo;

import com.procura.payment.domain.SupplierPaymentProfile;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface SupplierPaymentProfileRepository extends JpaRepository<SupplierPaymentProfile, Long> {
    Optional<SupplierPaymentProfile> findBySupplierId(Long supplierId);
}
