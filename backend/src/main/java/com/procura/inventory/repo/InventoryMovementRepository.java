package com.procura.inventory.repo;

import com.procura.inventory.domain.InventoryMovement;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface InventoryMovementRepository extends JpaRepository<InventoryMovement, Long> {
    List<InventoryMovement> findByInventoryIdOrderByCreatedAtDesc(Long inventoryId);
    List<InventoryMovement> findByReferenceTypeAndReferenceId(String referenceType, Long referenceId);
}
