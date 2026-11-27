package com.procura.approval.repo;

import com.procura.approval.domain.ApprovalStep;
import com.procura.approval.domain.ApprovalStepStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface ApprovalStepRepository extends JpaRepository<ApprovalStep, Long> {

    List<ApprovalStep> findByRequisitionIdOrderBySequenceAsc(Long requisitionId);

    Optional<ApprovalStep> findByRequisitionIdAndSequence(Long requisitionId, Integer sequence);

    Optional<ApprovalStep> findFirstByRequisitionIdAndStatusOrderBySequenceAsc(
        Long requisitionId,
        ApprovalStepStatus status
    );

    @Query("""
        SELECT s FROM ApprovalStep s
        WHERE s.status = 'PENDING'
          AND s.approverRole = :role
        ORDER BY s.dueAt ASC
    """)
    List<ApprovalStep> findPendingStepsByRole(@Param("role") String role);
}
