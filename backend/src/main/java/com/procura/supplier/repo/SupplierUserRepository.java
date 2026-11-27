package com.procura.supplier.repo;

import com.procura.supplier.domain.SupplierUser;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface SupplierUserRepository extends JpaRepository<SupplierUser, Long> {

    Optional<SupplierUser> findByUserId(Long userId);

    Optional<SupplierUser> findBySupplierId(Long supplierId);
}
