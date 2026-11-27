package com.procura.purchaseorder;

import com.procura.catalog.domain.Category;
import com.procura.catalog.repo.CategoryRepository;
import com.procura.department.domain.Department;
import com.procura.department.domain.Warehouse;
import com.procura.department.repo.DepartmentRepository;
import com.procura.department.repo.WarehouseRepository;
import com.procura.purchaseorder.dto.CreatePurchaseOrderRequest;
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

import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
public class PurchaseOrderValidationTest {

    @Autowired
    private PurchaseOrderService purchaseOrderService;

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

    private CurrentUser currentProcurementUser;
    private Requisition approvedRequisition;
    private Supplier verifiedSupplier;
    private Warehouse warehouse;

    @BeforeEach
    void setUp() {
        Role role = roleRepository.findByName("PROCUREMENT_OFFICER")
            .orElseGet(() -> roleRepository.save(new Role(null, "PROCUREMENT_OFFICER")));

        Department dept = departmentRepository.save(Department.builder()
            .name("Validation Dept " + System.currentTimeMillis())
            .budgetTotal(BigDecimal.valueOf(1000000))
            .fiscalYear("2026-2027")
            .currency("INR")
            .build());

        User user = userRepository.save(User.builder()
            .email("val.officer." + System.currentTimeMillis() + "@procura.local")
            .passwordHash("$2a$10$dummyHashPass1234567890")
            .fullName("Val Officer")
            .role(role)
            .department(dept)
            .build());

        currentProcurementUser = CurrentUser.builder()
            .id(user.getId())
            .email(user.getEmail())
            .role("PROCUREMENT_OFFICER")
            .departmentId(dept.getId())
            .build();

        Category category = categoryRepository.findByName("IT & Hardware")
            .orElseGet(() -> categoryRepository.save(Category.builder()
                .name("IT & Hardware")
                .description("Tech items")
                .build()));

        verifiedSupplier = supplierRepository.save(Supplier.builder()
            .companyName("Supplier Val " + System.currentTimeMillis())
            .email("val." + System.currentTimeMillis() + "@procura.local")
            .taxId("GST" + System.currentTimeMillis())
            .verificationStatus(SupplierStatus.VERIFIED)
            .blacklisted(false)
            .build());

        warehouse = warehouseRepository.save(Warehouse.builder()
            .code("WH-VAL-" + System.currentTimeMillis())
            .name("Val Depot")
            .build());

        approvedRequisition = Requisition.builder()
            .requisitionNumber("REQ-VAL-" + System.currentTimeMillis())
            .requester(user)
            .department(dept)
            .status(RequisitionStatus.APPROVED)
            .totalAmount(BigDecimal.valueOf(100000.00)) // 100,000 INR
            .justification("Workstation approval")
            .neededBy(LocalDate.now().plusDays(10))
            .build();

        RequisitionItem item = RequisitionItem.builder()
            .name("Workstation")
            .quantity(1)
            .estimatedPrice(BigDecimal.valueOf(100000.00))
            .category(category)
            .build();
        approvedRequisition.addItem(item);
        approvedRequisition = requisitionRepository.save(approvedRequisition);
    }

    @Test
    @DisplayName("BR-12: PO amount exceeding approved requisition + 2% tolerance is rejected")
    void br12_poAmountWithinTolerance() {
        // Requisition amount = 100,000. Tolerance = 2% (max: 102,000).
        // Attempting PO with unit price 100,000 + 18% tax = 118,000 -> exceeds 102,000
        CreatePurchaseOrderRequest req = new CreatePurchaseOrderRequest(
            approvedRequisition.getId(),
            null,
            null,
            verifiedSupplier.getId(),
            warehouse.getId(),
            List.of(new CreatePurchaseOrderRequest.CreatePurchaseOrderItemRequest(
                approvedRequisition.getItems().get(0).getId(),
                "Workstation",
                1,
                BigDecimal.valueOf(100000.00),
                BigDecimal.valueOf(18.00)
            ))
        );

        assertThatThrownBy(() -> purchaseOrderService.createPurchaseOrder(req, currentProcurementUser))
            .isInstanceOf(BusinessRuleException.class)
            .hasMessageContaining("BR-12");
    }
}
