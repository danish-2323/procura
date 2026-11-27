package com.procura.invoice;

import com.procura.budget.dto.BudgetSummaryDto;
import com.procura.budget.service.BudgetService;
import com.procura.department.domain.Department;
import com.procura.department.domain.Warehouse;
import com.procura.department.repo.DepartmentRepository;
import com.procura.department.repo.WarehouseRepository;
import com.procura.invoice.domain.InvoiceStatus;
import com.procura.invoice.dto.InvoiceDto;
import com.procura.invoice.dto.ResolveDiscrepancyRequest;
import com.procura.invoice.dto.SubmitInvoiceRequest;
import com.procura.invoice.service.InvoiceService;
import com.procura.purchaseorder.domain.PurchaseOrder;
import com.procura.purchaseorder.domain.PurchaseOrderItem;
import com.procura.purchaseorder.domain.PurchaseOrderStatus;
import com.procura.purchaseorder.repo.PurchaseOrderRepository;
import com.procura.receiving.domain.GoodsReceipt;
import com.procura.receiving.domain.GoodsReceiptItem;
import com.procura.receiving.repo.GoodsReceiptRepository;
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
public class InvoiceApprovalTest {

    @Autowired
    private InvoiceService invoiceService;

    @Autowired
    private PurchaseOrderRepository purchaseOrderRepository;

    @Autowired
    private GoodsReceiptRepository goodsReceiptRepository;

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
    private BudgetService budgetService;

    private CurrentUser financeUser;
    private Department dept;
    private Supplier supplier;
    private PurchaseOrder po;
    private PurchaseOrderItem poItem;
    private Warehouse warehouse;

    @BeforeEach
    void setUp() {
        Role role = roleRepository.findByName("FINANCE_MANAGER")
            .orElseGet(() -> roleRepository.save(new Role(null, "FINANCE_MANAGER")));

        dept = departmentRepository.save(Department.builder()
            .name("Appr Finance " + System.currentTimeMillis())
            .budgetTotal(BigDecimal.valueOf(1000000))
            .fiscalYear("2026-2027")
            .currency("INR")
            .build());

        User user = userRepository.save(User.builder()
            .email("appr.fin." + System.currentTimeMillis() + "@procura.local")
            .passwordHash("$2a$10$dummyHashPass1234567890")
            .fullName("Appr Fin")
            .role(role)
            .department(dept)
            .build());

        financeUser = CurrentUser.builder()
            .id(user.getId())
            .email(user.getEmail())
            .role("FINANCE_MANAGER")
            .departmentId(dept.getId())
            .build();

        supplier = supplierRepository.save(Supplier.builder()
            .companyName("Dell Direct " + System.currentTimeMillis())
            .email("dell.direct." + System.currentTimeMillis() + "@procura.local")
            .taxId("GST" + System.currentTimeMillis())
            .verificationStatus(SupplierStatus.VERIFIED)
            .blacklisted(false)
            .build());

        warehouse = warehouseRepository.save(Warehouse.builder()
            .code("WH-APPR-" + System.currentTimeMillis())
            .name("Appr Warehouse")
            .build());

        Requisition req = requisitionRepository.save(Requisition.builder()
            .requisitionNumber("REQ-APPR-" + System.currentTimeMillis())
            .requester(user)
            .department(dept)
            .status(RequisitionStatus.APPROVED)
            .totalAmount(BigDecimal.valueOf(118000.00))
            .justification("Workstations")
            .neededBy(LocalDate.now().plusDays(10))
            .build());

        po = PurchaseOrder.builder()
            .poNumber("PO-APPR-" + System.currentTimeMillis())
            .requisition(req)
            .supplier(supplier)
            .shipToWarehouse(warehouse)
            .status(PurchaseOrderStatus.CONFIRMED)
            .grandTotal(BigDecimal.valueOf(118000.00))
            .currency("INR")
            .build();

        poItem = PurchaseOrderItem.builder()
            .name("Server")
            .quantity(1)
            .unitPrice(BigDecimal.valueOf(100000.00))
            .taxRate(BigDecimal.valueOf(18.00))
            .lineTotal(BigDecimal.valueOf(118000.00))
            .build();
        po.addItem(poItem);
        po = purchaseOrderRepository.save(po);

        // Commit budget for PO (BR-22)
        budgetService.commitBudget(dept.getId(), BigDecimal.valueOf(118000.00), "PO-COMMIT-" + po.getPoNumber(), user.getId());

        // Goods receipt: 1 accepted
        GoodsReceipt gr = GoodsReceipt.builder()
            .receiptNumber("GR-APPR-" + System.currentTimeMillis())
            .purchaseOrder(po)
            .warehouse(warehouse)
            .receivedBy(user)
            .build();
        gr.addItem(GoodsReceiptItem.builder()
            .poItem(poItem)
            .acceptedQty(1)
            .damagedQty(0)
            .missingQty(0)
            .build());
        goodsReceiptRepository.save(gr);
    }

    @Test
    @DisplayName("BR-15: Invoice with DISCREPANCY cannot be approved without authorized finance override")
    void br15_discrepancyRequiresOverride() {
        // Submit invoice with price discrepancy (110,000 > 100,000 + 2%)
        SubmitInvoiceRequest req = new SubmitInvoiceRequest(
            "INV-DISC-TEST",
            supplier.getId(),
            po.getId(),
            "INR",
            List.of(new SubmitInvoiceRequest.SubmitInvoiceItemRequest(
                poItem.getId(), "Server", 1, BigDecimal.valueOf(110000.00), BigDecimal.valueOf(18.00)
            ))
        );

        InvoiceDto inv = invoiceService.submitInvoice(req, financeUser);
        assertThat(inv.status()).isEqualTo(InvoiceStatus.DISCREPANCY);

        // Approval attempt without override must throw BR-15 exception
        assertThatThrownBy(() -> invoiceService.approveInvoice(inv.id(), financeUser))
            .isInstanceOf(BusinessRuleException.class)
            .hasMessageContaining("BR-15");

        // Override with justification
        Long discrepancyId = inv.discrepancies().get(0).id();
        InvoiceDto overriddenInv = invoiceService.resolveDiscrepancy(
            discrepancyId,
            new ResolveDiscrepancyRequest("Approved by CFO under expedited project budget clause"),
            financeUser
        );
        assertThat(overriddenInv.status()).isEqualTo(InvoiceStatus.MATCHED);

        // Now approval succeeds
        InvoiceDto approvedInv = invoiceService.approveInvoice(overriddenInv.id(), financeUser);
        assertThat(approvedInv.status()).isEqualTo(InvoiceStatus.READY_FOR_PAYMENT);
    }

    @Test
    @DisplayName("BR-25: Invoice approval triggers atomic COMMIT -> SPEND transition in budget ledger")
    void br25_invoiceApprovalSpend() {
        SubmitInvoiceRequest req = new SubmitInvoiceRequest(
            "INV-MATCH-PERFECT",
            supplier.getId(),
            po.getId(),
            "INR",
            List.of(new SubmitInvoiceRequest.SubmitInvoiceItemRequest(
                poItem.getId(), "Server", 1, BigDecimal.valueOf(100000.00), BigDecimal.valueOf(18.00)
            ))
        );

        InvoiceDto inv = invoiceService.submitInvoice(req, financeUser);
        assertThat(inv.status()).isEqualTo(InvoiceStatus.MATCHED);

        // Approve invoice -> transitions to READY_FOR_PAYMENT and creates SPEND entry
        InvoiceDto approvedInv = invoiceService.approveInvoice(inv.id(), financeUser);
        assertThat(approvedInv.status()).isEqualTo(InvoiceStatus.READY_FOR_PAYMENT);

        BudgetSummaryDto summary = budgetService.getDepartmentBudgetSummary(dept.getId());
        assertThat(summary.spent()).isEqualByComparingTo(BigDecimal.valueOf(118000.00));
    }
}
