package com.procura.requisition.repo;

import com.procura.requisition.domain.Requisition;
import com.procura.requisition.domain.RequisitionStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface RequisitionRepository extends JpaRepository<Requisition, Long> {

    Optional<Requisition> findByRequisitionNumber(String requisitionNumber);

    Page<Requisition> findByDepartmentId(Long departmentId, Pageable pageable);

    Page<Requisition> findByRequesterId(Long requesterId, Pageable pageable);

    @Query("SELECT COUNT(r) FROM Requisition r")
    long countTotalRequisitions();

    List<Requisition> findByStatus(RequisitionStatus status);

    @Query("SELECT r FROM Requisition r WHERE r.id IN :ids")
    List<Requisition> findAllByIds(@Param("ids") List<Long> ids);
}
