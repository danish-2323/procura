package com.procura.purchaseorder;

import com.procura.catalog.domain.Category;
import com.procura.catalog.repo.CategoryRepository;
import com.procura.config.service.ConfigService;
import com.procura.department.domain.Department;
import com.procura.department.domain.Warehouse;
import com.procura.department.repo.DepartmentRepository;
import com.procura.department.repo.WarehouseRepository;
import com.procura.purchaseorder.domain.PurchaseOrder;
import com.procura.purchaseorder.domain.PurchaseOrderItem;
import com.procura.purchaseorder.domain.PurchaseOrderStatus;
import com.procura.purchaseorder.dto.CreatePurchaseOrderRequest;
import com.procura.purchaseorder.dto.PurchaseOrderDto;
import com.procura.purchaseorder.repo.PurchaseOrderRepository;
import com.procura.purchaseorder.service.PurchaseOrderService;
import com.procura.requisition.domain.Requisition;
import com.procura.requisition.domain.RequisitionItem;
import com.procura.requisition.domain.RequisitionStatus;
import com.procura.requisition.repo.RequisitionRepository;
import com.procura.security.CurrentUser;
import com.procura.shared.exception.BusinessRuleException;
import com.procura.supplier.domain.Supplier;
import com.procura.supplier.domain.SupplierStatus;
import com.procura.supplier.repo.SupplierRepository;
import com.procura.user.domain.Role;
import com.procura.user.domain.User;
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
public class PurchaseOrderServiceTest {

    @Autowired
    private PurchaseOrderService purchaseOrderService;

    @Autowired
    private PurchaseOrderRepository purchaseOrderRepository;

    @Autowired
    private RequisitionRepository requisitionRepository;

    @Autowired
    private SupplierRepository supplierRepository;

    @Autowired
    private WarehouseRepository warehouseRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private RoleRepository roleRepository;

    @Autowired
    private DepartmentRepository departmentRepository;

    @Autowired
    private CategoryRepository categoryRepository;

    @Autowired
    private com.procura.budget.service.BudgetService budgetService;

    private User procurementUser;
    private CurrentUser currentProcurementUser;
    private Requisition approvedRequisition;
    private Requisition draftRequisition;
    private Supplier verifiedSupplier;
    private Warehouse warehouse;

    @BeforeEach
    void setUp() {
        Role role = roleRepository.findByName("PROCUREMENT_OFFICER")
            .orElseGet(() -> roleRepository.save(new Role(null, "PROCUREMENT_OFFICER")));

        Department dept = departmentRepository.save(Department.builder()
            .name("Engineering " + System.currentTimeMillis())
            .budgetTotal(BigDecimal.valueOf(1000000))
            .fiscalYear("2026-2027")
            .currency("INR")
            .build());

        procurementUser = userRepository.save(User.builder()
            .email("po.officer." + System.currentTimeMillis() + "@procura.local")
            .passwordHash("$2a$10$dummyHashPass1234567890")
            .fullName("PO Officer")
            .role(role)
            .department(dept)
            .build());

        currentProcurementUser = CurrentUser.builder()
            .id(procurementUser.getId())
            .email(procurementUser.getEmail())
            .role("PROCUREMENT_OFFICER")
            .departmentId(dept.getId())
            .build();

        Category category = categoryRepository.findByName("IT & Hardware")
            .orElseGet(() -> categoryRepository.save(Category.builder()
                .name("IT & Hardware")
                .description("Tech items")
                .build()));

        verifiedSupplier = supplierRepository.save(Supplier.builder()
            .companyName("Dell Global Supplies " + System.currentTimeMillis())
            .email("dell." + System.currentTimeMillis() + "@procura.local")
            .taxId("GST" + System.currentTimeMillis())
            .verificationStatus(SupplierStatus.VERIFIED)
            .blacklisted(false)
            .ratingAvg(BigDecimal.valueOf(4.5))
            .build());

        warehouse = warehouseRepository.save(Warehouse.builder()
            .code("WH-TEST-" + System.currentTimeMillis())
            .name("Central Tech Depot")
            .build());

        // Approved requisition (total: 100,000)
        approvedRequisition = Requisition.builder()
            .requisitionNumber("REQ-PO-APP-" + System.currentTimeMillis())
            .requester(procurementUser)
            .department(dept)
            .status(RequisitionStatus.APPROVED)
            .totalAmount(BigDecimal.valueOf(100000.00))
            .justification("Workstations")
            .neededBy(LocalDate.now().plusDays(10))
            .build();

        RequisitionItem item = RequisitionItem.builder()
            .name("Dell Precision Laptop")
            .quantity(1)
            .estimatedPrice(BigDecimal.valueOf(100000.00))
            .category(category)
            .build();
        approvedRequisition.addItem(item);
        approvedRequisition = requisitionRepository.save(approvedRequisition);

        // Reserve budget for approved requisition per BR-22
        budgetService.reserveBudget(dept.getId(), BigDecimal.valueOf(100000.00), "RES-" + approvedRequisition.getRequisitionNumber(), procurementUser.getId());

        // Draft requisition
        draftRequisition = requisitionRepository.save(Requisition.builder()
            .requisitionNumber("REQ-PO-DRAFT-" + System.currentTimeMillis())
            .requester(procurementUser)
            .department(dept)
            .status(RequisitionStatus.DRAFT)
            .totalAmount(BigDecimal.valueOf(50000.00))
            .justification("Draft req")
            .neededBy(LocalDate.now().plusDays(10))
            .build());
    }

    @Test
    @DisplayName("BR-03: PO cannot be created from non-APPROVED requisition")
    void br03_cannotCreateFromNonApproved() {
        CreatePurchaseOrderRequest req = new CreatePurchaseOrderRequest(
            draftRequisition.getId(),
            null,
            null,
            verifiedSupplier.getId(),
            warehouse.getId(),
            List.of(new CreatePurchaseOrderRequest.CreatePurchaseOrderItemRequest(
                null, "Item", 1, BigDecimal.valueOf(10000.00), BigDecimal.valueOf(18.0)
            ))
        );

        assertThatThrownBy(() -> purchaseOrderService.createPurchaseOrder(req, currentProcurementUser))
            .isInstanceOf(BusinessRuleException.class)
            .hasMessageContaining("BR-03");
    }

    @Test
    @DisplayName("PO Lifecycle: Create Draft -> Confirm (triggers COMMIT) -> Cancel (triggers UNCOMMIT)")
    void poLifecycleAndCommitTransitions() {
        CreatePurchaseOrderRequest req = new CreatePurchaseOrderRequest(
            approvedRequisition.getId(),
            null,
            null,
            verifiedSupplier.getId(),
            warehouse.getId(),
            List.of(new CreatePurchaseOrderRequest.CreatePurchaseOrderItemRequest(
                approvedRequisition.getItems().get(0).getId(),
                "Dell Precision Laptop",
                1,
                BigDecimal.valueOf(80000.00),
                BigDecimal.valueOf(18.0)
            ))
        );

        PurchaseOrderDto draftPo = purchaseOrderService.createPurchaseOrder(req, currentProcurementUser);
        assertThat(draftPo.status()).isEqualTo(PurchaseOrderStatus.DRAFT);
        assertThat(draftPo.grandTotal()).isEqualByComparingTo(BigDecimal.valueOf(94400.00)); // 80,000 + 18% tax

        // Confirm PO -> Status CONFIRMED, triggers budget COMMIT (BR-22)
        PurchaseOrderDto confirmedPo = purchaseOrderService.confirmPurchaseOrder(draftPo.id(), currentProcurementUser);
        assertThat(confirmedPo.status()).isEqualTo(PurchaseOrderStatus.CONFIRMED);

        // Cancel PO -> Status CANCELLED, triggers budget UNCOMMIT (BR-24)
        PurchaseOrderDto cancelledPo = purchaseOrderService.cancelPurchaseOrder(draftPo.id(), currentProcurementUser, "Project cancelled");
        assertThat(cancelledPo.status()).isEqualTo(PurchaseOrderStatus.CANCELLED);
    }
}
