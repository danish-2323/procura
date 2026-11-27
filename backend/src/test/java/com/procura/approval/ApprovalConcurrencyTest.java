package com.procura.approval;

import com.procura.approval.dto.ApprovalResolutionResult;
import com.procura.approval.service.ApprovalService;
import com.procura.shared.exception.BusinessRuleException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
class ApprovalConcurrencyTest {

    @Autowired
    private ApprovalService approvalService;

    @Test
    @DisplayName("BR-05: Approver cannot approve same step twice / already resolved step cannot be re-approved")
    void br05_idempotentAndConcurrentResolve() {
        Long requisitionId = 8888L;
        // Total amount 25,000 INR -> Single step approval: Department Manager
        approvalService.generateApprovalChain(requisitionId, 1L, BigDecimal.valueOf(25000));

        // First resolution succeeds
        ApprovalResolutionResult result1 = approvalService.approveStep(
            requisitionId, 1, 10L, "DEPARTMENT_MANAGER", "First approval"
        );
        assertThat(result1).isEqualTo(ApprovalResolutionResult.FINAL_APPROVAL);

        // Second attempt to approve the same step must throw BR-05 exception
        assertThatThrownBy(() -> approvalService.approveStep(
            requisitionId, 1, 10L, "DEPARTMENT_MANAGER", "Duplicate concurrent approval"
        ))
            .isInstanceOf(BusinessRuleException.class)
            .satisfies(ex -> {
                BusinessRuleException bre = (BusinessRuleException) ex;
                assertThat(bre.getRuleId()).isEqualTo("BR-05");
                assertThat(bre.getMessage()).contains("already been resolved");
            });
    }
}
