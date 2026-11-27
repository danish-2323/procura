package com.procura.requisition;

import com.procura.approval.domain.ApprovalStep;
import com.procura.approval.domain.ApprovalStepStatus;
import com.procura.approval.repo.ApprovalStepRepository;
import com.procura.budget.repo.BudgetLedgerRepository;
import com.procura.catalog.domain.Category;
import com.procura.catalog.repo.CategoryRepository;
import com.procura.department.domain.Department;
import com.procura.department.repo.DepartmentRepository;
import com.procura.requisition.domain.Requisition;
import com.procura.requisition.domain.RequisitionStatus;
import com.procura.requisition.dto.ApproveRequisitionRequest;
import com.procura.requisition.dto.CreateRequisitionItemRequest;
import com.procura.requisition.dto.CreateRequisitionRequest;
import com.procura.requisition.dto.RequisitionDto;
import com.procura.requisition.repo.RequisitionRepository;
import com.procura.requisition.service.RequisitionService;
import com.procura.security.CurrentUser;
import com.procura.shared.exception.BusinessRuleException;
import com.procura.user.domain.Role;
import com.procura.user.domain.User;
import com.procura.user.domain.UserStatus;
import com.procura.user.repo.RoleRepository;
import com.procura.user.repo.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@ActiveProfiles("test")
class RequisitionTransactionRollbackTest {

    @Autowired
    private RequisitionService requisitionService;

    @Autowired
    private RequisitionRepository requisitionRepository;

    @Autowired
    private ApprovalStepRepository approvalStepRepository;

    @Autowired
    private BudgetLedgerRepository budgetLedgerRepository;

    @Autowired
    private DepartmentRepository departmentRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private CategoryRepository categoryRepository;

    @Autowired
    private RoleRepository roleRepository;

    @Autowired
    private PlatformTransactionManager transactionManager;

    private User requester;
    private User approver;
    private Department smallBudgetDept;
    private Category itCategory;
    private CurrentUser approverPrincipal;
    private CurrentUser requesterPrincipal;

    @BeforeEach
    void setup() {
        TransactionTemplate tx = new TransactionTemplate(transactionManager);
        tx.execute(status -> {
            Role employeeRole = roleRepository.findByName("EMPLOYEE")
                .orElseGet(() -> roleRepository.save(Role.builder().name("EMPLOYEE").build()));
            Role directorRole = roleRepository.findByName("DIRECTOR")
                .orElseGet(() -> roleRepository.save(Role.builder().name("DIRECTOR").build()));

            // Small budget department with only 10,000 INR
            smallBudgetDept = departmentRepository.save(Department.builder()
                .name("LowBudget-" + System.currentTimeMillis())
                .budgetTotal(BigDecimal.valueOf(10000))
                .currency("INR")
                .fiscalYear("2026-2027")
                .isDeleted(false)
                .build());

            requester = userRepository.save(User.builder()
                .email("rollback.req." + System.currentTimeMillis() + "@procura.local")
                .fullName("Rollback Requester")
                .role(employeeRole)
                .department(smallBudgetDept)
                .status(UserStatus.ACTIVE)
                .passwordHash("DummyPasswordHash123")
                .isDeleted(false)
                .build());

            approver = userRepository.save(User.builder()
                .email("rollback.app." + System.currentTimeMillis() + "@procura.local")
                .fullName("Rollback Director")
                .role(directorRole)
                .department(smallBudgetDept)
                .status(UserStatus.ACTIVE)
                .passwordHash("DummyPasswordHash123")
                .isDeleted(false)
                .build());

            itCategory = categoryRepository.findByName("IT & Hardware")
                .orElseGet(() -> categoryRepository.save(Category.builder()
                    .name("IT & Hardware")
                    .description("IT Equipment")
                    .build()));

            return null;
        });

        requesterPrincipal = CurrentUser.builder()
            .id(requester.getId())
            .email(requester.getEmail())
            .role("EMPLOYEE")
            .departmentId(smallBudgetDept.getId())
            .active(true)
            .build();

        approverPrincipal = CurrentUser.builder()
            .id(approver.getId())
            .email(approver.getEmail())
            .role("SUPER_ADMIN") // SUPER_ADMIN can resolve any step
            .departmentId(smallBudgetDept.getId())
            .active(true)
            .build();
    }

    @Test
    @DisplayName("Transaction Rollback: Failure during final approval (budget exceeded) completely rolls back step and requisition status")
    void transactionRollbackOnBudgetExceeded() {
        TransactionTemplate tx = new TransactionTemplate(transactionManager);

        // 1. Create and submit requisition for 35,000 INR (exceeds 10,000 INR budget, generates 1 step)
        Long requisitionId = tx.execute(status -> {
            CreateRequisitionRequest createReq = new CreateRequisitionRequest(
                smallBudgetDept.getId(),
                "Over-budget purchase",
                LocalDate.now().plusDays(10),
                List.of(new CreateRequisitionItemRequest(itCategory.getId(), null, "Office Laser Printer", 1, BigDecimal.valueOf(35000)))
            );

            RequisitionDto draft = requisitionService.createDraft(createReq, requesterPrincipal, "127.0.0.1", "trace-tx");
            RequisitionDto submitted = requisitionService.submitRequisition(draft.id(), requesterPrincipal, "127.0.0.1", "trace-tx");
            return submitted.id();
        });

        long initialLedgerCount = budgetLedgerRepository.count();

        // 2. Attempt final approval -> Should fail with BUDGET_EXCEEDED
        ApproveRequisitionRequest approveReq = new ApproveRequisitionRequest(null, "Approving over-budget request");

        assertThatThrownBy(() -> requisitionService.approveRequisition(
            requisitionId, approveReq, approverPrincipal, "127.0.0.1", "trace-tx-fail"
        ))
            .isInstanceOf(BusinessRuleException.class)
            .hasMessageContaining("BUDGET_EXCEEDED");

        // 3. Verify in a fresh transaction that EVERYTHING was rolled back!
        tx.execute(status -> {
            Requisition reqAfterFail = requisitionRepository.findById(requisitionId).orElseThrow();
            // Requisition status MUST remain PENDING_APPROVAL, NOT APPROVED
            assertThat(reqAfterFail.getStatus()).isEqualTo(RequisitionStatus.PENDING_APPROVAL);

            // Approval step MUST remain PENDING, NOT APPROVED
            List<ApprovalStep> steps = approvalStepRepository.findByRequisitionIdOrderBySequenceAsc(requisitionId);
            assertThat(steps).allMatch(s -> s.getStatus() == ApprovalStepStatus.PENDING);

            // No entries inserted into budget_ledger
            long finalLedgerCount = budgetLedgerRepository.count();
            assertThat(finalLedgerCount).isEqualTo(initialLedgerCount);

            return null;
        });
    }
}
