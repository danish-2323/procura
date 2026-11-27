package com.procura.requisition;

import com.procura.catalog.domain.Category;
import com.procura.catalog.repo.CategoryRepository;
import com.procura.department.domain.Department;
import com.procura.department.repo.DepartmentRepository;
import com.procura.requisition.domain.RequisitionStatus;
import com.procura.requisition.dto.CreateRequisitionItemRequest;
import com.procura.requisition.dto.CreateRequisitionRequest;
import com.procura.requisition.dto.RequisitionDto;
import com.procura.requisition.dto.UpdateRequisitionRequest;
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
class RequisitionLifecycleTest {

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

    private User requester;
    private Department department;
    private Category category;
    private CurrentUser requesterPrincipal;

    @BeforeEach
    void setup() {
        Role employeeRole = roleRepository.findByName("EMPLOYEE")
            .orElseGet(() -> roleRepository.save(Role.builder().name("EMPLOYEE").build()));

        department = departmentRepository.findByNameAndIsDeletedFalse("Engineering")
            .orElseGet(() -> departmentRepository.save(Department.builder()
                .name("Engineering")
                .budgetTotal(BigDecimal.valueOf(5000000))
                .currency("INR")
                .fiscalYear("2026-2027")
                .isDeleted(false)
                .build()));

        requester = userRepository.findByEmailAndIsDeletedFalse("lifecycle.requester@procura.local")
            .orElseGet(() -> userRepository.save(User.builder()
                .email("lifecycle.requester@procura.local")
                .fullName("Lifecycle Requester")
                .role(employeeRole)
                .department(department)
                .status(UserStatus.ACTIVE)
                .passwordHash("DummyPasswordHash123")
                .isDeleted(false)
                .build()));

        category = categoryRepository.findByName("IT & Hardware")
            .orElseGet(() -> categoryRepository.save(Category.builder()
                .name("IT & Hardware")
                .description("IT Equipment")
                .build()));

        requesterPrincipal = CurrentUser.builder()
            .id(requester.getId())
            .email(requester.getEmail())
            .role("EMPLOYEE")
            .departmentId(department.getId())
            .active(true)
            .build();
    }

    @Test
    @DisplayName("BR-02: Requisition cannot be edited after submission (DRAFT only)")
    void br02_onlyDraftIsEditable() {
        CreateRequisitionRequest createReq = new CreateRequisitionRequest(
            department.getId(),
            "Monitors for team",
            LocalDate.now().plusDays(7),
            List.of(new CreateRequisitionItemRequest(category.getId(), null, "Dell UltraSharp 27", 3, BigDecimal.valueOf(35000)))
        );

        RequisitionDto draft = requisitionService.createDraft(createReq, requesterPrincipal, "127.0.0.1", "trace-br02");
        assertThat(draft.status()).isEqualTo(RequisitionStatus.DRAFT);

        // Edit while still in DRAFT succeeds
        UpdateRequisitionRequest updateDraftReq = new UpdateRequisitionRequest(
            "Updated justification - 4 monitors",
            LocalDate.now().plusDays(7),
            List.of(new CreateRequisitionItemRequest(category.getId(), null, "Dell UltraSharp 27", 4, BigDecimal.valueOf(35000)))
        );
        RequisitionDto updatedDraft = requisitionService.updateDraft(draft.id(), updateDraftReq, requesterPrincipal, "127.0.0.1", "trace-br02");
        assertThat(updatedDraft.totalAmount()).isEqualByComparingTo(BigDecimal.valueOf(140000));

        // Submit to PENDING_APPROVAL
        RequisitionDto submitted = requisitionService.submitRequisition(draft.id(), requesterPrincipal, "127.0.0.1", "trace-br02");
        assertThat(submitted.status()).isEqualTo(RequisitionStatus.PENDING_APPROVAL);

        // Attempting to edit submitted requisition must fail per BR-02
        assertThatThrownBy(() -> requisitionService.updateDraft(submitted.id(), updateDraftReq, requesterPrincipal, "127.0.0.1", "trace-br02"))
            .isInstanceOf(BusinessRuleException.class)
            .satisfies(ex -> {
                BusinessRuleException bre = (BusinessRuleException) ex;
                assertThat(bre.getRuleId()).isEqualTo("BR-02");
                assertThat(bre.getMessage()).contains("DRAFT only");
            });
    }

    @Test
    @DisplayName("Requisition cloning creates a new DRAFT copy with fresh requisition number")
    void requisitionCloning() {
        CreateRequisitionRequest createReq = new CreateRequisitionRequest(
            department.getId(),
            "Original equipment request",
            LocalDate.now().plusDays(14),
            List.of(new CreateRequisitionItemRequest(category.getId(), null, "MacBook Pro M3", 1, BigDecimal.valueOf(200000)))
        );

        RequisitionDto original = requisitionService.createDraft(createReq, requesterPrincipal, "127.0.0.1", "trace-clone");
        RequisitionDto cloned = requisitionService.cloneRequisition(original.id(), requesterPrincipal, "127.0.0.1", "trace-clone");

        assertThat(cloned.id()).isNotEqualTo(original.id());
        assertThat(cloned.requisitionNumber()).isNotEqualTo(original.requisitionNumber());
        assertThat(cloned.status()).isEqualTo(RequisitionStatus.DRAFT);
        assertThat(cloned.totalAmount()).isEqualByComparingTo(original.totalAmount());
        assertThat(cloned.items()).hasSize(1);
        assertThat(cloned.items().get(0).name()).isEqualTo("MacBook Pro M3");
    }
}
