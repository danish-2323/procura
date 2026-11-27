package com.procura.supplier.repo;

import com.procura.supplier.domain.Supplier;
import com.procura.supplier.domain.SupplierStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface SupplierRepository extends JpaRepository<Supplier, Long> {

    Optional<Supplier> findByEmail(String email);

    Optional<Supplier> findByTaxId(String taxId);

    List<Supplier> findByVerificationStatusAndBlacklistedFalse(SupplierStatus status);

    @Query("""
        SELECT s FROM Supplier s
        WHERE (:status IS NULL OR s.verificationStatus = :status)
          AND (:search IS NULL OR LOWER(s.companyName) LIKE LOWER(CONCAT('%', :search, '%'))
               OR LOWER(s.email) LIKE LOWER(CONCAT('%', :search, '%'))
               OR LOWER(s.taxId) LIKE LOWER(CONCAT('%', :search, '%')))
    """)
    Page<Supplier> searchSuppliers(
            @Param("status") SupplierStatus status,
            @Param("search") String search,
            Pageable pageable
    );
}
