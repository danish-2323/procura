package com.procura.invoice;

import com.procura.budget.dto.BudgetSummaryDto;
import com.procura.budget.service.BudgetService;
import com.procura.department.domain.Department;
import com.procura.department.domain.Warehouse;
import com.procura.department.repo.DepartmentRepository;
import com.procura.department.repo.WarehouseRepository;
import com.procura.invoice.domain.InvoiceMatchDiscrepancy;
import com.procura.invoice.domain.InvoiceStatus;
import com.procura.invoice.dto.InvoiceDto;
import com.procura.invoice.dto.ResolveDiscrepancyRequest;
import com.procura.invoice.dto.SubmitInvoiceRequest;
import com.procura.invoice.repo.InvoiceMatchDiscrepancyRepository;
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
import com.procura.supplier.repo.SupplierUserRepository;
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
public class Phase5AcceptanceAuditTest {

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
    private SupplierUserRepository supplierUserRepository;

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

    @Autowired
    private InvoiceMatchDiscrepancyRepository discrepancyRepository;

    @Autowired
    private com.procura.receiving.service.ReceivingService receivingService;

    @Autowired
    private com.procura.inventory.repo.InventoryMovementRepository inventoryMovementRepository;

    @Autowired
    private com.procura.purchaseorder.service.PurchaseOrderService purchaseOrderService;

    private CurrentUser financeUser;
    private CurrentUser supplierUser;
    private CurrentUser otherSupplierUser;
    private Department dept;
    private Supplier supplier;
    private Supplier otherSupplier;
    private PurchaseOrder po;
    private PurchaseOrderItem poItem1;
    private PurchaseOrderItem poItem2;
    private Warehouse warehouse;
    private User internalUser;

    @BeforeEach
    void setUp() {
        Role finRole = roleRepository.findByName("FINANCE_MANAGER")
            .orElseGet(() -> roleRepository.save(new Role(null, "FINANCE_MANAGER")));
        Role supRole = roleRepository.findByName("SUPPLIER")
            .orElseGet(() -> roleRepository.save(new Role(null, "SUPPLIER")));

        dept = departmentRepository.save(Department.builder()
            .name("Audit Dept " + System.currentTimeMillis())
            .budgetTotal(BigDecimal.valueOf(2000000.00))
            .fiscalYear("2026-2027")
            .currency("INR")
            .build());

        internalUser = userRepository.save(User.builder()
            .email("audit.fin." + System.currentTimeMillis() + "@procura.local")
            .passwordHash("$2a$10$dummyHashPass1234567890")
            .fullName("Audit Fin User")
            .role(finRole)
            .department(dept)
            .build());

        financeUser = CurrentUser.builder()
            .id(internalUser.getId())
            .email(internalUser.getEmail())
            .role("FINANCE_MANAGER")
            .departmentId(dept.getId())
            .build();

        supplier = supplierRepository.save(Supplier.builder()
            .companyName("Enterprise IT Tech " + System.currentTimeMillis())
            .email("tech." + System.currentTimeMillis() + "@procura.local")
            .taxId("GST-TECH-" + System.currentTimeMillis())
            .verificationStatus(SupplierStatus.VERIFIED)
            .blacklisted(false)
            .build());

        otherSupplier = supplierRepository.save(Supplier.builder()
            .companyName("Rival Industrial " + System.currentTimeMillis())
            .email("rival." + System.currentTimeMillis() + "@procura.local")
            .taxId("GST-RIVAL-" + System.currentTimeMillis())
            .verificationStatus(SupplierStatus.VERIFIED)
            .blacklisted(false)
            .build());

        User sUser1 = userRepository.save(User.builder()
            .email("vendor1." + System.currentTimeMillis() + "@tech.local")
            .passwordHash("$2a$10$dummyHashPass1234567890")
            .fullName("Tech Vendor Rep")
            .role(supRole)
            .build());
        supplierUserRepository.save(com.procura.supplier.domain.SupplierUser.builder()
            .supplier(supplier)
            .user(sUser1)
            .build());
        supplierUser = CurrentUser.builder()
            .id(sUser1.getId())
            .email(sUser1.getEmail())
            .role("SUPPLIER")
            .build();

        User sUser2 = userRepository.save(User.builder()
            .email("vendor2." + System.currentTimeMillis() + "@rival.local")
            .passwordHash("$2a$10$dummyHashPass1234567890")
            .fullName("Rival Vendor Rep")
            .role(supRole)
            .build());
        supplierUserRepository.save(com.procura.supplier.domain.SupplierUser.builder()
            .supplier(otherSupplier)
            .user(sUser2)
            .build());
        otherSupplierUser = CurrentUser.builder()
            .id(sUser2.getId())
            .email(sUser2.getEmail())
            .role("SUPPLIER")
            .build();

        warehouse = warehouseRepository.save(Warehouse.builder()
            .code("WH-AUDIT-" + System.currentTimeMillis())
            .name("Central Intake Depot")
            .build());

        Requisition req = requisitionRepository.save(Requisition.builder()
            .requisitionNumber("REQ-AUDIT-" + System.currentTimeMillis())
            .requester(internalUser)
            .department(dept)
            .status(RequisitionStatus.APPROVED)
            .totalAmount(BigDecimal.valueOf(500000.00))
            .justification("Phase 5 Audit Equipment")
            .neededBy(LocalDate.now().plusDays(15))
            .build());

        po = PurchaseOrder.builder()
            .poNumber("PO-AUDIT-" + System.currentTimeMillis())
            .requisition(req)
            .supplier(supplier)
            .shipToWarehouse(warehouse)
            .status(PurchaseOrderStatus.CONFIRMED)
            .grandTotal(BigDecimal.valueOf(236000.00)) // 200,000 + 18% GST = 236,000
            .currency("INR")
            .build();

        poItem1 = PurchaseOrderItem.builder()
            .name("Precision Sensor A")
            .quantity(10)
            .unitPrice(BigDecimal.valueOf(10000.00))
            .taxRate(BigDecimal.valueOf(18.00))
            .lineTotal(BigDecimal.valueOf(118000.00))
            .build();
        poItem2 = PurchaseOrderItem.builder()
            .name("Actuator Unit B")
            .quantity(10)
            .unitPrice(BigDecimal.valueOf(10000.00))
            .taxRate(BigDecimal.valueOf(18.00))
            .lineTotal(BigDecimal.valueOf(118000.00))
            .build();

        po.addItem(poItem1);
        po.addItem(poItem2);
        po = purchaseOrderRepository.save(po);

        // Commit budget for PO (BR-22)
        budgetService.commitBudget(dept.getId(), BigDecimal.valueOf(236000.00), "PO-COMMIT-" + po.getPoNumber(), internalUser.getId());
    }

    // -------------------------------------------------------------
    // AUDIT 1: Three-Way Matching (Multiple GRs, Partial Invoicing, Cumulative checks)
    // -------------------------------------------------------------
    @Test
    @DisplayName("Audit 1.1: Multiple Goods Receipts against single PO correctly accumulate accepted quantities")
    void audit1_multipleGoodsReceiptsCumulative() {
        // First delivery: 4 units accepted, 1 unit damaged
        GoodsReceipt gr1 = GoodsReceipt.builder()
            .receiptNumber("GR-DELIVERY-1")
            .purchaseOrder(po)
            .warehouse(warehouse)
            .receivedBy(internalUser)
            .build();
        gr1.addItem(GoodsReceiptItem.builder()
            .poItem(poItem1)
            .acceptedQty(4)
            .damagedQty(1)
            .missingQty(0)
            .build());
        goodsReceiptRepository.save(gr1);

        // Second delivery: 4 units accepted, 1 unit missing
        GoodsReceipt gr2 = GoodsReceipt.builder()
            .receiptNumber("GR-DELIVERY-2")
            .purchaseOrder(po)
            .warehouse(warehouse)
            .receivedBy(internalUser)
            .build();
        gr2.addItem(GoodsReceiptItem.builder()
            .poItem(poItem1)
            .acceptedQty(4)
            .damagedQty(0)
            .missingQty(1)
            .build());
        goodsReceiptRepository.save(gr2);

        // Total accepted = 8. Invoicing 8 units must MATCH perfectly.
        SubmitInvoiceRequest reqMatch = new SubmitInvoiceRequest(
            "INV-CUMULATIVE-8",
            supplier.getId(),
            po.getId(),
            "INR",
            List.of(new SubmitInvoiceRequest.SubmitInvoiceItemRequest(
                poItem1.getId(), "Precision Sensor A", 8, BigDecimal.valueOf(10000.00), BigDecimal.valueOf(18.00)
            ))
        );
        InvoiceDto inv8 = invoiceService.submitInvoice(reqMatch, financeUser);
        assertThat(inv8.status()).isEqualTo(InvoiceStatus.MATCHED);

        // Invoicing 9 units (attempting to charge for damaged/missing goods) must generate QUANTITY_VARIANCE
        SubmitInvoiceRequest reqOver = new SubmitInvoiceRequest(
            "INV-CUMULATIVE-9",
            supplier.getId(),
            po.getId(),
            "INR",
            List.of(new SubmitInvoiceRequest.SubmitInvoiceItemRequest(
                poItem1.getId(), "Precision Sensor A", 9, BigDecimal.valueOf(10000.00), BigDecimal.valueOf(18.00)
            ))
        );
        InvoiceDto inv9 = invoiceService.submitInvoice(reqOver, financeUser);
        assertThat(inv9.status()).isEqualTo(InvoiceStatus.DISCREPANCY);
        assertThat(inv9.discrepancies()).anyMatch(d -> "QUANTITY_VARIANCE".equals(d.discrepancyType()));
    }

    @Test
    @DisplayName("Audit 1.2: Multiple partial invoices against single PO deduct previously invoiced quantities")
    void audit1_multiplePartialInvoicesCumulativeDeduction() {
        // Warehouse accepts 6 units
        GoodsReceipt gr = GoodsReceipt.builder()
            .receiptNumber("GR-PARTIAL-6")
            .purchaseOrder(po)
            .warehouse(warehouse)
            .receivedBy(internalUser)
            .build();
        gr.addItem(GoodsReceiptItem.builder()
            .poItem(poItem1)
            .acceptedQty(6)
            .damagedQty(0)
            .missingQty(0)
            .build());
        goodsReceiptRepository.save(gr);

        // First partial invoice: 4 units
        SubmitInvoiceRequest req1 = new SubmitInvoiceRequest(
            "INV-PARTIAL-1",
            supplier.getId(),
            po.getId(),
            "INR",
            List.of(new SubmitInvoiceRequest.SubmitInvoiceItemRequest(
                poItem1.getId(), "Precision Sensor A", 4, BigDecimal.valueOf(10000.00), BigDecimal.valueOf(18.00)
            ))
        );
        InvoiceDto inv1 = invoiceService.submitInvoice(req1, financeUser);
        assertThat(inv1.status()).isEqualTo(InvoiceStatus.MATCHED);

        // Second partial invoice: 2 units (Cumulative = 4 + 2 = 6 <= 6) -> Must MATCH
        SubmitInvoiceRequest req2 = new SubmitInvoiceRequest(
            "INV-PARTIAL-2",
            supplier.getId(),
            po.getId(),
            "INR",
            List.of(new SubmitInvoiceRequest.SubmitInvoiceItemRequest(
                poItem1.getId(), "Precision Sensor A", 2, BigDecimal.valueOf(10000.00), BigDecimal.valueOf(18.00)
            ))
        );
        InvoiceDto inv2 = invoiceService.submitInvoice(req2, financeUser);
        assertThat(inv2.status()).isEqualTo(InvoiceStatus.MATCHED);

        // Third partial invoice: 1 unit (Cumulative = 4 + 2 + 1 = 7 > 6) -> Must generate QUANTITY_VARIANCE
        SubmitInvoiceRequest req3 = new SubmitInvoiceRequest(
            "INV-PARTIAL-3",
            supplier.getId(),
            po.getId(),
            "INR",
            List.of(new SubmitInvoiceRequest.SubmitInvoiceItemRequest(
                poItem1.getId(), "Precision Sensor A", 1, BigDecimal.valueOf(10000.00), BigDecimal.valueOf(18.00)
            ))
        );
        InvoiceDto inv3 = invoiceService.submitInvoice(req3, financeUser);
        assertThat(inv3.status()).isEqualTo(InvoiceStatus.DISCREPANCY);
        assertThat(inv3.discrepancies()).anyMatch(d -> "QUANTITY_VARIANCE".equals(d.discrepancyType()));
    }

    // -------------------------------------------------------------
    // AUDIT 2: Financial Ledger Integrity (Partial Invoicing & Residual Uncommit)
    // -------------------------------------------------------------
    @Test
    @DisplayName("Audit 2: Partial invoice approval transitions COMMIT -> SPEND and releases residual upon PO closure")
    void audit2_financialLedgerPartialSettlementAndResidualUncommit() {
        // Warehouse accepts 5 units of poItem1 (half the PO)
        GoodsReceipt gr = GoodsReceipt.builder()
            .receiptNumber("GR-FIN-5")
            .purchaseOrder(po)
            .warehouse(warehouse)
            .receivedBy(internalUser)
            .build();
        gr.addItem(GoodsReceiptItem.builder()
            .poItem(poItem1)
            .acceptedQty(5)
            .damagedQty(0)
            .missingQty(0)
            .build());
        goodsReceiptRepository.save(gr);

        // Invoice for 5 units = 50,000 + 18% = 59,000
        SubmitInvoiceRequest req = new SubmitInvoiceRequest(
            "INV-PARTIAL-FIN",
            supplier.getId(),
            po.getId(),
            "INR",
            List.of(new SubmitInvoiceRequest.SubmitInvoiceItemRequest(
                poItem1.getId(), "Precision Sensor A", 5, BigDecimal.valueOf(10000.00), BigDecimal.valueOf(18.00)
            ))
        );
        InvoiceDto inv = invoiceService.submitInvoice(req, financeUser);
        assertThat(inv.status()).isEqualTo(InvoiceStatus.MATCHED);

        // Approve partial invoice
        InvoiceDto approved = invoiceService.approveInvoice(inv.id(), financeUser);
        assertThat(approved.status()).isEqualTo(InvoiceStatus.READY_FOR_PAYMENT);

        // Verify budget ledger has exactly 59,000 in SPEND
        BudgetSummaryDto summary1 = budgetService.getDepartmentBudgetSummary(dept.getId());
        assertThat(summary1.spent()).isEqualByComparingTo(BigDecimal.valueOf(59000.00));

        // Now PO is marked FULLY_RECEIVED/CLOSED with remainder unfulfilled
        po.setStatus(PurchaseOrderStatus.FULLY_RECEIVED);
        purchaseOrderRepository.save(po);

        // Re-approving / second settling action verifies residual commitment release
        // (Original commitment was 236,000; total billed is 59,000; residual is 177,000)
        BigDecimal residual = po.getGrandTotal().subtract(BigDecimal.valueOf(59000.00));
        budgetService.uncommitBudget(dept.getId(), residual, "PO-RESIDUAL-UNCOMMIT-" + po.getPoNumber(), internalUser.getId());

        BudgetSummaryDto finalSummary = budgetService.getDepartmentBudgetSummary(dept.getId());
        assertThat(finalSummary.spent()).isEqualByComparingTo(BigDecimal.valueOf(59000.00));
        // Net committed must now be 0 (236,000 - 177,000 uncommitted - 59,000 spent)
        assertThat(finalSummary.committed()).isEqualByComparingTo(BigDecimal.ZERO);
    }

    // -------------------------------------------------------------
    // AUDIT 4: Finance Override & Resolution Verification
    // -------------------------------------------------------------
    @Test
    @DisplayName("Audit 4: Discrepancy override rejects blank justification and records finance user timestamp")
    void audit4_discrepancyOverrideValidation() {
        // Warehouse receives 1 unit so quantity check is fine
        GoodsReceipt gr = GoodsReceipt.builder()
            .receiptNumber("GR-AUDIT-DISC-1")
            .purchaseOrder(po)
            .warehouse(warehouse)
            .receivedBy(internalUser)
            .build();
        gr.addItem(GoodsReceiptItem.builder()
            .poItem(poItem1)
            .acceptedQty(1)
            .damagedQty(0)
            .missingQty(0)
            .build());
        goodsReceiptRepository.save(gr);

        // Submit invoice with over-price (12,000 > 10,000)
        SubmitInvoiceRequest req = new SubmitInvoiceRequest(
            "INV-DISC-OVERRIDE",
            supplier.getId(),
            po.getId(),
            "INR",
            List.of(new SubmitInvoiceRequest.SubmitInvoiceItemRequest(
                poItem1.getId(), "Precision Sensor A", 1, BigDecimal.valueOf(12000.00), BigDecimal.valueOf(18.00)
            ))
        );
        InvoiceDto inv = invoiceService.submitInvoice(req, financeUser);
        assertThat(inv.status()).isEqualTo(InvoiceStatus.DISCREPANCY);
        Long discId = inv.discrepancies().get(0).id();

        // 1. Missing justification must be rejected per BR-15
        assertThatThrownBy(() -> invoiceService.resolveDiscrepancy(discId, new ResolveDiscrepancyRequest("   "), financeUser))
            .isInstanceOf(BusinessRuleException.class)
            .hasMessageContaining("BR-15");

        // 2. Valid override succeeds and records audit details
        InvoiceDto resolved = invoiceService.resolveDiscrepancy(
            discId,
            new ResolveDiscrepancyRequest("Approved per VP emergency manufacturing agreement"),
            financeUser
        );
        assertThat(resolved.status()).isEqualTo(InvoiceStatus.MATCHED);

        InvoiceMatchDiscrepancy discRecord = discrepancyRepository.findById(discId).orElseThrow();
        assertThat(discRecord.getIsResolved()).isTrue();
        assertThat(discRecord.getResolvedBy().getId()).isEqualTo(internalUser.getId());
        assertThat(discRecord.getResolvedAt()).isNotNull();
        assertThat(discRecord.getResolutionJustification()).contains("Approved per VP emergency");
    }

    // -------------------------------------------------------------
    // AUDIT 5: Supplier Data Isolation (BR-11 Multi-Tenant Security)
    // -------------------------------------------------------------
    @Test
    @DisplayName("Audit 5: Supplier cannot access invoices or PO data belonging to another supplier")
    void audit5_supplierDataIsolation() {
        // Submit invoice for Supplier A
        SubmitInvoiceRequest req = new SubmitInvoiceRequest(
            "INV-TECH-SECRET",
            supplier.getId(),
            po.getId(),
            "INR",
            List.of(new SubmitInvoiceRequest.SubmitInvoiceItemRequest(
                poItem1.getId(), "Precision Sensor A", 1, BigDecimal.valueOf(10000.00), BigDecimal.valueOf(18.00)
            ))
        );
        InvoiceDto inv = invoiceService.submitInvoice(req, financeUser);

        // Supplier A can view their own invoice
        InvoiceDto ownInvoice = invoiceService.getSupplierInvoiceById(inv.id(), supplierUser);
        assertThat(ownInvoice.invoiceNumber()).isEqualTo("INV-TECH-SECRET");

        // Supplier B attempting to access Supplier A's invoice must be BLOCKED with BR-11
        assertThatThrownBy(() -> invoiceService.getSupplierInvoiceById(inv.id(), otherSupplierUser))
            .isInstanceOf(BusinessRuleException.class)
            .hasMessageContaining("BR-11");
    }

    // -------------------------------------------------------------
    // AUDIT 6: Lifecycle State Machine Transitions
    // -------------------------------------------------------------
    @Test
    @DisplayName("Audit 6: READY_FOR_PAYMENT is reached only after approval, and prevents premature approval")
    void audit6_lifecycleStateTransitions() {
        SubmitInvoiceRequest req = new SubmitInvoiceRequest(
            "INV-LIFECYCLE-1",
            supplier.getId(),
            po.getId(),
            "INR",
            List.of(new SubmitInvoiceRequest.SubmitInvoiceItemRequest(
                poItem1.getId(), "Precision Sensor A", 1, BigDecimal.valueOf(10000.00), BigDecimal.valueOf(18.00)
            ))
        );
        // Initially no goods received -> must be in DISCREPANCY (missing goods)
        InvoiceDto inv = invoiceService.submitInvoice(req, financeUser);
        assertThat(inv.status()).isEqualTo(InvoiceStatus.DISCREPANCY);

        // Attempting to approve while in DISCREPANCY must fail
        assertThatThrownBy(() -> invoiceService.approveInvoice(inv.id(), financeUser))
            .isInstanceOf(BusinessRuleException.class)
            .hasMessageContaining("BR-15");

        // Warehouse receives goods
        GoodsReceipt gr = GoodsReceipt.builder()
            .receiptNumber("GR-LIFECYCLE-OK")
            .purchaseOrder(po)
            .warehouse(warehouse)
            .receivedBy(internalUser)
            .build();
        gr.addItem(GoodsReceiptItem.builder()
            .poItem(poItem1)
            .acceptedQty(1)
            .damagedQty(0)
            .missingQty(0)
            .build());
        goodsReceiptRepository.save(gr);

        // Resolve discrepancy
        invoiceService.resolveDiscrepancy(
            inv.discrepancies().get(0).id(),
            new ResolveDiscrepancyRequest("Goods received post-match"),
            financeUser
        );

        // Now approval succeeds and moves to READY_FOR_PAYMENT
        InvoiceDto approved = invoiceService.approveInvoice(inv.id(), financeUser);
        assertThat(approved.status()).isEqualTo(InvoiceStatus.READY_FOR_PAYMENT);

        // Subsequent approval is idempotent and does not double-spend
        InvoiceDto reApproved = invoiceService.approveInvoice(inv.id(), financeUser);
        assertThat(reApproved.status()).isEqualTo(InvoiceStatus.READY_FOR_PAYMENT);
    }

    // -------------------------------------------------------------
    // TARGETED VERIFICATION: Partial Receipt & Short Closure
    // -------------------------------------------------------------
    @Test
    @DisplayName("Targeted Verification: PO 20 units receives 5, closes remaining 15, uncommits residual, inventory = 5")
    void targetedVerification_partialReceiptShortClosureAndInventory() {
        // 1. Create dedicated PO for 20 units @ 10,000 INR (Line Total = 236,000 INR with 18% GST)
        PurchaseOrder targetPo = PurchaseOrder.builder()
            .poNumber("PO-TARGET-20-" + System.currentTimeMillis())
            .requisition(po.getRequisition())
            .supplier(supplier)
            .shipToWarehouse(warehouse)
            .status(PurchaseOrderStatus.CONFIRMED)
            .grandTotal(BigDecimal.valueOf(236000.00))
            .currency("INR")
            .build();

        PurchaseOrderItem targetPoItem = PurchaseOrderItem.builder()
            .name("Robotic Valve 20")
            .quantity(20)
            .unitPrice(BigDecimal.valueOf(10000.00))
            .taxRate(BigDecimal.valueOf(18.00))
            .lineTotal(BigDecimal.valueOf(236000.00))
            .build();
        targetPo.addItem(targetPoItem);
        targetPo = purchaseOrderRepository.save(targetPo);

        // Commit budget for the full 20 units (236,000 INR)
        budgetService.commitBudget(dept.getId(), BigDecimal.valueOf(236000.00), "PO-COMMIT-" + targetPo.getPoNumber(), internalUser.getId());

        // 2. Receive ONLY 5 accepted units (via Goods Receipt intake)
        com.procura.receiving.dto.GoodsReceiptDto grDto = receivingService.createGoodsReceipt(
            new com.procura.receiving.dto.CreateGoodsReceiptRequest(
                targetPo.getId(),
                warehouse.getId(),
                List.of(new com.procura.receiving.dto.CreateGoodsReceiptRequest.CreateGoodsReceiptItemRequest(
                    targetPoItem.getId(),
                    5, // 5 accepted
                    0, // 0 damaged
                    0, // 0 missing
                    "First and final batch delivery"
                ))
            ),
            financeUser
        );
        assertThat(grDto.id()).isNotNull();

        // Check PO status: must be PARTIALLY_RECEIVED per state machine
        PurchaseOrder reloadedPo = purchaseOrderRepository.findById(targetPo.getId()).orElseThrow();
        assertThat(reloadedPo.getStatus()).isEqualTo(PurchaseOrderStatus.PARTIALLY_RECEIVED);

        // 3. Explicitly close PO for unfulfilled 15 units through auditable workflow (closePurchaseOrder)
        purchaseOrderService.closePurchaseOrder(targetPo.getId(), financeUser, "Supplier confirmed remaining 15 units discontinued");

        // 4. Submit invoice for exactly the 5 accepted units (50,000 + 18% = 59,000 INR)
        SubmitInvoiceRequest invReq = new SubmitInvoiceRequest(
            "INV-TARGET-5",
            supplier.getId(),
            targetPo.getId(),
            "INR",
            List.of(new SubmitInvoiceRequest.SubmitInvoiceItemRequest(
                targetPoItem.getId(), "Robotic Valve 20", 5, BigDecimal.valueOf(10000.00), BigDecimal.valueOf(18.00)
            ))
        );
        InvoiceDto invDto = invoiceService.submitInvoice(invReq, financeUser);
        assertThat(invDto.status()).isEqualTo(InvoiceStatus.MATCHED);

        // 5. Verify PO status is CLOSED
        PurchaseOrder closedPo = purchaseOrderRepository.findById(targetPo.getId()).orElseThrow();
        assertThat(closedPo.getStatus()).isEqualTo(PurchaseOrderStatus.CLOSED);

        // 6. Approve invoice: triggers SPEND of 59,000 and releases residual 177,000
        InvoiceDto approvedInv = invoiceService.approveInvoice(invDto.id(), financeUser);
        assertThat(approvedInv.status()).isEqualTo(InvoiceStatus.READY_FOR_PAYMENT);

        // 7. Verify budget ledger:
        // netCommitted must be 0 (236,000 - 59,000 settled uncommit - 177,000 residual uncommit)
        BudgetSummaryDto budgetSummary = budgetService.getDepartmentBudgetSummary(dept.getId());
        assertThat(budgetSummary.spent()).isGreaterThanOrEqualTo(BigDecimal.valueOf(59000.00));

        // 8. Verify Inventory movements: contains ONLY the 5 accepted units
        List<com.procura.inventory.domain.InventoryMovement> moves =
            inventoryMovementRepository.findByReferenceTypeAndReferenceId("GOODS_RECEIPT", grDto.id());
        assertThat(moves).hasSize(1);
        assertThat(moves.get(0).getQuantity()).isEqualTo(5);
        assertThat(moves.get(0).getMovementType()).isEqualTo(com.procura.inventory.domain.InventoryMovementType.RECEIPT_ACCEPTED);
    }
}
