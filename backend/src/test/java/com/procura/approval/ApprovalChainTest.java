package com.procura.approval;

import com.procura.approval.dto.ApprovalResolutionResult;
import com.procura.approval.dto.ApprovalStepDto;
import com.procura.approval.service.ApprovalService;
import com.procura.shared.exception.BusinessRuleException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
class ApprovalChainTest {

    @Autowired
    private ApprovalService approvalService;

    @Autowired
    private com.procura.approval.repo.ApprovalRuleRepository approvalRuleRepository;

    @org.junit.jupiter.api.BeforeEach
    void setupRules() {
        if (approvalRuleRepository.count() == 0) {
            approvalRuleRepository.save(com.procura.approval.domain.ApprovalRule.builder()
                .minAmount(BigDecimal.ZERO)
                .maxAmount(new BigDecimal("50000.00"))
                .sequence(1)
                .approverRole("DEPARTMENT_MANAGER")
                .build());

            approvalRuleRepository.save(com.procura.approval.domain.ApprovalRule.builder()
                .minAmount(new BigDecimal("50000.01"))
                .maxAmount(new BigDecimal("500000.00"))
                .sequence(1)
                .approverRole("DEPARTMENT_MANAGER")
                .build());

            approvalRuleRepository.save(com.procura.approval.domain.ApprovalRule.builder()
                .minAmount(new BigDecimal("50000.01"))
                .maxAmount(new BigDecimal("500000.00"))
                .sequence(2)
                .approverRole("FINANCE_MANAGER")
                .build());
        }
    }

    @Test
    @DisplayName("BR-04: Approval steps must be completed in sequence")
    void br04_stepsMustBeCompletedInSequence() {
        Long requisitionId = 9999L;
        // Total amount 150,000 INR triggers multi-tier approval: Step 1 (Dept Mgr), Step 2 (Finance Mgr)
        List<ApprovalStepDto> steps = approvalService.generateApprovalChain(requisitionId, 1L, BigDecimal.valueOf(150000));
        assertThat(steps).hasSizeGreaterThanOrEqualTo(2);

        // Attempting to approve Step 2 first must throw BR-04 exception
        assertThatThrownBy(() -> approvalService.approveStep(
            requisitionId, 2, 50L, "FINANCE_MANAGER", "Finance approving out of turn"
        ))
            .isInstanceOf(BusinessRuleException.class)
            .satisfies(ex -> {
                BusinessRuleException bre = (BusinessRuleException) ex;
                assertThat(bre.getRuleId()).isEqualTo("BR-04");
                assertThat(bre.getMessage()).contains("in sequence");
            });

        // Approving Step 1 succeeds and advances chain
        ApprovalResolutionResult step1Result = approvalService.approveStep(
            requisitionId, 1, 40L, "DEPARTMENT_MANAGER", "Department Head approved"
        );
        assertThat(step1Result).isEqualTo(ApprovalResolutionResult.ADVANCED);

        // Now Step 2 can be approved
        ApprovalResolutionResult step2Result = approvalService.approveStep(
            requisitionId, 2, 50L, "FINANCE_MANAGER", "Finance approved"
        );
        assertThat(step2Result).isEqualTo(ApprovalResolutionResult.FINAL_APPROVAL);
    }
}
