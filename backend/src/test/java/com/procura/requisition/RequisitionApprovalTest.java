package com.procura.requisition;

import com.procura.catalog.domain.Category;
import com.procura.catalog.repo.CategoryRepository;
import com.procura.department.domain.Department;
import com.procura.department.repo.DepartmentRepository;
import com.procura.requisition.dto.ApproveRequisitionRequest;
import com.procura.requisition.dto.CreateRequisitionItemRequest;
import com.procura.requisition.dto.CreateRequisitionRequest;
import com.procura.requisition.dto.RequisitionDto;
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
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
class RequisitionApprovalTest {

    @Autowired
    private RequisitionService requisitionService;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private DepartmentRepository departmentRepository;

    @Autowired
    private CategoryRepository categoryRepository;

    @Autowired
    private RoleRepository roleRepository;

    private User employeeUser;
    private Department engineeringDept;
    private Category itCategory;

    @BeforeEach
    void setup() {
        Role employeeRole = roleRepository.findByName("EMPLOYEE")
            .orElseGet(() -> roleRepository.save(Role.builder().name("EMPLOYEE").build()));

        engineeringDept = departmentRepository.findByNameAndIsDeletedFalse("Engineering")
            .orElseGet(() -> departmentRepository.save(Department.builder()
                .name("Engineering")
                .budgetTotal(BigDecimal.valueOf(5000000))
                .currency("INR")
                .fiscalYear("2026-2027")
                .isDeleted(false)
                .build()));

        employeeUser = userRepository.findByEmailAndIsDeletedFalse("creator.test@procura.local")
            .orElseGet(() -> userRepository.save(User.builder()
                .email("creator.test@procura.local")
                .fullName("Creator Test")
                .role(employeeRole)
                .department(engineeringDept)
                .status(UserStatus.ACTIVE)
                .passwordHash("DummyPasswordHash123")
                .isDeleted(false)
                .build()));

        itCategory = categoryRepository.findByName("IT & Hardware")
            .orElseGet(() -> categoryRepository.save(Category.builder()
                .name("IT & Hardware")
                .description("IT Equipment")
                .build()));
    }

    @Test
    @DisplayName("BR-01: Requisition cannot be approved by its creator")
    void br01_creatorCannotApprove() {
        CurrentUser creator = CurrentUser.builder()
            .id(employeeUser.getId())
            .email(employeeUser.getEmail())
            .role("DEPARTMENT_MANAGER") // even if assigned manager role
            .departmentId(engineeringDept.getId())
            .active(true)
            .build();

        CreateRequisitionRequest createReq = new CreateRequisitionRequest(
            engineeringDept.getId(),
            "Purchase dev workstations",
            LocalDate.now().plusDays(10),
            List.of(new CreateRequisitionItemRequest(itCategory.getId(), null, "Dell XPS 15", 2, BigDecimal.valueOf(150000)))
        );

        RequisitionDto draft = requisitionService.createDraft(createReq, creator, "127.0.0.1", "trace-br01");
        RequisitionDto submitted = requisitionService.submitRequisition(draft.id(), creator, "127.0.0.1", "trace-br01");

        // Creator attempts to approve own requisition
        ApproveRequisitionRequest approveReq = new ApproveRequisitionRequest(1, "Self approval attempt");
        assertThatThrownBy(() -> requisitionService.approveRequisition(submitted.id(), approveReq, creator, "127.0.0.1", "trace-br01"))
            .isInstanceOf(BusinessRuleException.class)
            .satisfies(ex -> {
                BusinessRuleException bre = (BusinessRuleException) ex;
                assertThat(bre.getRuleId()).isEqualTo("BR-01");
                assertThat(bre.getMessage()).contains("creator");
            });
    }
}
