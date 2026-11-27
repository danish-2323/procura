package com.procura.invoice;

import com.procura.catalog.domain.Category;
import com.procura.catalog.repo.CategoryRepository;
import com.procura.department.domain.Department;
import com.procura.department.domain.Warehouse;
import com.procura.department.repo.DepartmentRepository;
import com.procura.department.repo.WarehouseRepository;
import com.procura.invoice.dto.SubmitInvoiceRequest;
import com.procura.invoice.service.InvoiceService;
import com.procura.purchaseorder.domain.PurchaseOrder;
import com.procura.purchaseorder.domain.PurchaseOrderItem;
import com.procura.purchaseorder.domain.PurchaseOrderStatus;
import com.procura.purchaseorder.repo.PurchaseOrderRepository;
import com.procura.requisition.domain.Requisition;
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
public class InvoiceDuplicateTest {

    @Autowired
    private InvoiceService invoiceService;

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

    private CurrentUser financeUser;
    private Supplier supplierA;
    private Supplier supplierB;
    private PurchaseOrder poA;
    private PurchaseOrder poB;
    private PurchaseOrderItem poItemA;
    private PurchaseOrderItem poItemB;

    @BeforeEach
    void setUp() {
        Role finRole = roleRepository.findByName("FINANCE_MANAGER")
            .orElseGet(() -> roleRepository.save(new Role(null, "FINANCE_MANAGER")));

        Department dept = departmentRepository.save(Department.builder()
            .name("Finance Dept " + System.currentTimeMillis())
            .budgetTotal(BigDecimal.valueOf(1000000))
            .fiscalYear("2026-2027")
            .currency("INR")
            .build());

        User user = userRepository.save(User.builder()
            .email("fin.manager." + System.currentTimeMillis() + "@procura.local")
            .passwordHash("$2a$10$dummyHashPass1234567890")
            .fullName("Fin Manager")
            .role(finRole)
            .department(dept)
            .build());

        financeUser = CurrentUser.builder()
            .id(user.getId())
            .email(user.getEmail())
            .role("FINANCE_MANAGER")
            .departmentId(dept.getId())
            .build();

        supplierA = supplierRepository.save(Supplier.builder()
            .companyName("Supplier Alpha " + System.currentTimeMillis())
            .email("alpha." + System.currentTimeMillis() + "@procura.local")
            .taxId("GST-ALPHA-" + System.currentTimeMillis())
            .verificationStatus(SupplierStatus.VERIFIED)
            .blacklisted(false)
            .build());

        supplierB = supplierRepository.save(Supplier.builder()
            .companyName("Supplier Beta " + System.currentTimeMillis())
            .email("beta." + System.currentTimeMillis() + "@procura.local")
            .taxId("GST-BETA-" + System.currentTimeMillis())
            .verificationStatus(SupplierStatus.VERIFIED)
            .blacklisted(false)
            .build());

        Warehouse warehouse = warehouseRepository.save(Warehouse.builder()
            .code("WH-DUP-" + System.currentTimeMillis())
            .name("Dup Depot")
            .build());

        Requisition req = requisitionRepository.save(Requisition.builder()
            .requisitionNumber("REQ-DUP-" + System.currentTimeMillis())
            .requester(user)
            .department(dept)
            .status(RequisitionStatus.APPROVED)
            .totalAmount(BigDecimal.valueOf(100000.00))
            .justification("Laptops")
            .neededBy(LocalDate.now().plusDays(10))
            .build());

        poA = PurchaseOrder.builder()
            .poNumber("PO-DUP-A-" + System.currentTimeMillis())
            .requisition(req)
            .supplier(supplierA)
            .shipToWarehouse(warehouse)
            .status(PurchaseOrderStatus.CONFIRMED)
            .currency("INR")
            .build();
        poItemA = PurchaseOrderItem.builder()
            .name("Laptop")
            .quantity(5)
            .unitPrice(BigDecimal.valueOf(10000.00))
            .taxRate(BigDecimal.valueOf(18.00))
            .lineTotal(BigDecimal.valueOf(59000.00))
            .build();
        poA.addItem(poItemA);
        poA = purchaseOrderRepository.save(poA);

        poB = PurchaseOrder.builder()
            .poNumber("PO-DUP-B-" + System.currentTimeMillis())
            .requisition(req)
            .supplier(supplierB)
            .shipToWarehouse(warehouse)
            .status(PurchaseOrderStatus.CONFIRMED)
            .currency("INR")
            .build();
        poItemB = PurchaseOrderItem.builder()
            .name("Laptop")
            .quantity(5)
            .unitPrice(BigDecimal.valueOf(10000.00))
            .taxRate(BigDecimal.valueOf(18.00))
            .lineTotal(BigDecimal.valueOf(59000.00))
            .build();
        poB.addItem(poItemB);
        poB = purchaseOrderRepository.save(poB);
    }

    @Test
    @DisplayName("BR-14: Duplicate invoice submission for same supplier is rejected and queued")
    void br14_duplicateDetectionAndQueue() {
        SubmitInvoiceRequest req1 = new SubmitInvoiceRequest(
            "INV-2026-001",
            supplierA.getId(),
            poA.getId(),
            "INR",
            List.of(new SubmitInvoiceRequest.SubmitInvoiceItemRequest(
                poItemA.getId(), "Laptop", 2, BigDecimal.valueOf(10000.00), BigDecimal.valueOf(18.00)
            ))
        );

        invoiceService.submitInvoice(req1, financeUser);

        // Same invoice number for same supplier (whitespace/case normalized) -> must be rejected per BR-14
        SubmitInvoiceRequest req2 = new SubmitInvoiceRequest(
            " inv-2026-001 ",
            supplierA.getId(),
            poA.getId(),
            "INR",
            List.of(new SubmitInvoiceRequest.SubmitInvoiceItemRequest(
                poItemA.getId(), "Laptop", 2, BigDecimal.valueOf(10000.00), BigDecimal.valueOf(18.00)
            ))
        );

        assertThatThrownBy(() -> invoiceService.submitInvoice(req2, financeUser))
            .isInstanceOf(BusinessRuleException.class)
            .hasMessageContaining("BR-14");
    }

    @Test
    @DisplayName("BR-14: Different suppliers CAN use identical invoice numbers")
    void br14_differentSuppliersAllowedSameInvoiceNumber() {
        SubmitInvoiceRequest reqA = new SubmitInvoiceRequest(
            "INV-GLOBAL-999",
            supplierA.getId(),
            poA.getId(),
            "INR",
            List.of(new SubmitInvoiceRequest.SubmitInvoiceItemRequest(
                poItemA.getId(), "Laptop", 1, BigDecimal.valueOf(10000.00), BigDecimal.valueOf(18.00)
            ))
        );
        var invA = invoiceService.submitInvoice(reqA, financeUser);
        assertThat(invA.id()).isNotNull();

        // Same invoice number, but different supplier (Supplier B) -> permitted
        SubmitInvoiceRequest reqB = new SubmitInvoiceRequest(
            "INV-GLOBAL-999",
            supplierB.getId(),
            poB.getId(),
            "INR",
            List.of(new SubmitInvoiceRequest.SubmitInvoiceItemRequest(
                poItemB.getId(), "Laptop", 1, BigDecimal.valueOf(10000.00), BigDecimal.valueOf(18.00)
            ))
        );
        var invB = invoiceService.submitInvoice(reqB, financeUser);
        assertThat(invB.id()).isNotNull();
    }
}
