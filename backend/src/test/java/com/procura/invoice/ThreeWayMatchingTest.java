package com.procura.invoice;

import com.procura.catalog.domain.Category;
import com.procura.catalog.repo.CategoryRepository;
import com.procura.department.domain.Department;
import com.procura.department.domain.Warehouse;
import com.procura.department.repo.DepartmentRepository;
import com.procura.department.repo.WarehouseRepository;
import com.procura.invoice.domain.InvoiceStatus;
import com.procura.invoice.dto.InvoiceDto;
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

@SpringBootTest
@ActiveProfiles("test")
@Transactional
public class ThreeWayMatchingTest {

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

    private CurrentUser financeUser;
    private Supplier supplier;
    private PurchaseOrder po;
    private PurchaseOrderItem poItem;
    private Warehouse warehouse;

    @BeforeEach
    void setUp() {
        Role role = roleRepository.findByName("FINANCE_MANAGER")
            .orElseGet(() -> roleRepository.save(new Role(null, "FINANCE_MANAGER")));

        Department dept = departmentRepository.save(Department.builder()
            .name("3Way Dept " + System.currentTimeMillis())
            .budgetTotal(BigDecimal.valueOf(1000000))
            .fiscalYear("2026-2027")
            .currency("INR")
            .build());

        User user = userRepository.save(User.builder()
            .email("fin.3way." + System.currentTimeMillis() + "@procura.local")
            .passwordHash("$2a$10$dummyHashPass1234567890")
            .fullName("3Way Fin")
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
            .companyName("Direct Hardware " + System.currentTimeMillis())
            .email("hardware." + System.currentTimeMillis() + "@procura.local")
            .taxId("GST" + System.currentTimeMillis())
            .verificationStatus(SupplierStatus.VERIFIED)
            .blacklisted(false)
            .build());

        warehouse = warehouseRepository.save(Warehouse.builder()
            .code("WH-3W-" + System.currentTimeMillis())
            .name("3Way Warehouse")
            .build());

        Requisition req = requisitionRepository.save(Requisition.builder()
            .requisitionNumber("REQ-3W-" + System.currentTimeMillis())
            .requester(user)
            .department(dept)
            .status(RequisitionStatus.APPROVED)
            .totalAmount(BigDecimal.valueOf(100000.00))
            .justification("Items")
            .neededBy(LocalDate.now().plusDays(10))
            .build());

        po = PurchaseOrder.builder()
            .poNumber("PO-3W-" + System.currentTimeMillis())
            .requisition(req)
            .supplier(supplier)
            .shipToWarehouse(warehouse)
            .status(PurchaseOrderStatus.CONFIRMED)
            .currency("INR")
            .build();

        poItem = PurchaseOrderItem.builder()
            .name("Monitor 4K")
            .quantity(10) // 10 units ordered
            .unitPrice(BigDecimal.valueOf(10000.00)) // unit price 10,000 INR
            .taxRate(BigDecimal.valueOf(18.00))
            .lineTotal(BigDecimal.valueOf(118000.00))
            .build();
        po.addItem(poItem);
        po = purchaseOrderRepository.save(po);

        // Record Goods Receipt: 8 accepted, 2 damaged
        GoodsReceipt gr = GoodsReceipt.builder()
            .receiptNumber("GR-3W-" + System.currentTimeMillis())
            .purchaseOrder(po)
            .warehouse(warehouse)
            .receivedBy(user)
            .build();

        GoodsReceiptItem grItem = GoodsReceiptItem.builder()
            .poItem(poItem)
            .acceptedQty(8) // only 8 units accepted
            .damagedQty(2)  // 2 units damaged (in quarantine)
            .missingQty(0)
            .build();
        gr.addItem(grItem);
        goodsReceiptRepository.save(gr);
    }

    @Test
    @DisplayName("BR-28: Cumulative 3-way match passes when price and accepted quantity are within tolerance")
    void br28_matchingSuccessWithinTolerance() {
        // Price 10,100 (within 2% tolerance of 10,000 max 10,200), Qty 8 (equals accepted qty)
        SubmitInvoiceRequest req = new SubmitInvoiceRequest(
            "INV-3W-SUCCESS",
            supplier.getId(),
            po.getId(),
            "INR",
            List.of(new SubmitInvoiceRequest.SubmitInvoiceItemRequest(
                poItem.getId(), "Monitor 4K", 8, BigDecimal.valueOf(10100.00), BigDecimal.valueOf(18.00)
            ))
        );

        InvoiceDto inv = invoiceService.submitInvoice(req, financeUser);
        assertThat(inv.status()).isEqualTo(InvoiceStatus.MATCHED);
        assertThat(inv.discrepancies()).isEmpty();
    }

    @Test
    @DisplayName("BR-28: Price variance exceeding 2% generates PRICE_VARIANCE discrepancy")
    void br28_priceDiscrepancy() {
        // Price 10,500 exceeds 10,000 by 5% (limit 2%)
        SubmitInvoiceRequest req = new SubmitInvoiceRequest(
            "INV-3W-PRICE-FAIL",
            supplier.getId(),
            po.getId(),
            "INR",
            List.of(new SubmitInvoiceRequest.SubmitInvoiceItemRequest(
                poItem.getId(), "Monitor 4K", 8, BigDecimal.valueOf(10500.00), BigDecimal.valueOf(18.00)
            ))
        );

        InvoiceDto inv = invoiceService.submitInvoice(req, financeUser);
        assertThat(inv.status()).isEqualTo(InvoiceStatus.DISCREPANCY);
        assertThat(inv.discrepancies()).isNotEmpty();
        assertThat(inv.discrepancies().get(0).discrepancyType()).isEqualTo("PRICE_VARIANCE");
    }

    @Test
    @DisplayName("BR-28: Invoicing for damaged/unaccepted goods generates QUANTITY_VARIANCE discrepancy")
    void br28_quantityDiscrepancyExcludingDamaged() {
        // Invoicing for 10 units, but only 8 were accepted (2 damaged in quarantine)
        SubmitInvoiceRequest req = new SubmitInvoiceRequest(
            "INV-3W-QTY-FAIL",
            supplier.getId(),
            po.getId(),
            "INR",
            List.of(new SubmitInvoiceRequest.SubmitInvoiceItemRequest(
                poItem.getId(), "Monitor 4K", 10, BigDecimal.valueOf(10000.00), BigDecimal.valueOf(18.00)
            ))
        );

        InvoiceDto inv = invoiceService.submitInvoice(req, financeUser);
        assertThat(inv.status()).isEqualTo(InvoiceStatus.DISCREPANCY);
        assertThat(inv.discrepancies()).isNotEmpty();
        assertThat(inv.discrepancies().get(0).discrepancyType()).isEqualTo("QUANTITY_VARIANCE");
    }
}
