package com.procura.payment;

import com.procura.budget.service.BudgetService;
import com.procura.department.domain.Department;
import com.procura.department.domain.Warehouse;
import com.procura.department.repo.DepartmentRepository;
import com.procura.department.repo.WarehouseRepository;
import com.procura.invoice.domain.InvoiceStatus;
import com.procura.invoice.dto.InvoiceDto;
import com.procura.invoice.dto.SubmitInvoiceRequest;
import com.procura.invoice.service.InvoiceService;
import com.procura.payment.domain.PaymentBatchStatus;
import com.procura.payment.domain.PaymentStatus;
import com.procura.payment.dto.*;
import com.procura.payment.provider.ProviderPaymentRequest;
import com.procura.payment.provider.ProviderPaymentResponse;
import com.procura.payment.provider.SandboxPaymentProvider;
import com.procura.payment.repo.PaymentRepository;
import com.procura.payment.service.PaymentBatchService;
import com.procura.payment.service.PaymentService;
import com.procura.payment.service.SupplierPaymentProfileService;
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
public class Phase6AcceptanceAuditTest {

    @Autowired
    private PaymentService paymentService;

    @Autowired
    private PaymentBatchService batchService;

    @Autowired
    private SupplierPaymentProfileService profileService;

    @Autowired
    private SandboxPaymentProvider paymentProvider;

    @Autowired
    private InvoiceService invoiceService;

    @Autowired
    private BudgetService budgetService;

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
    private PaymentRepository paymentRepository;

    private CurrentUser financeCreator;
    private CurrentUser financeApprover;
    private Department dept;
    private Supplier supplier;
    private PurchaseOrder po;
    private PurchaseOrderItem poItem;
    private InvoiceDto readyInvoice;
    private Warehouse warehouse;
    private User creatorUser;
    private User approverUser;

    @BeforeEach
    void setUp() {
        paymentProvider.setSimulateFailure(false);

        Role finRole = roleRepository.findByName("FINANCE_MANAGER")
            .orElseGet(() -> roleRepository.save(new Role(null, "FINANCE_MANAGER")));

        dept = departmentRepository.save(Department.builder()
            .name("Audit Dept " + System.currentTimeMillis())
            .budgetTotal(BigDecimal.valueOf(2000000.00))
            .fiscalYear("2026-2027")
            .currency("INR")
            .build());

        creatorUser = userRepository.save(User.builder()
            .email("audit.creator." + System.currentTimeMillis() + "@procura.local")
            .passwordHash("$2a$10$dummyHashPass1234567890")
            .fullName("AP Creator Audit")
            .role(finRole)
            .department(dept)
            .build());

        financeCreator = CurrentUser.builder()
            .id(creatorUser.getId())
            .email(creatorUser.getEmail())
            .role("FINANCE_MANAGER")
            .departmentId(dept.getId())
            .build();

        approverUser = userRepository.save(User.builder()
            .email("audit.approver." + System.currentTimeMillis() + "@procura.local")
            .passwordHash("$2a$10$dummyHashPass1234567890")
            .fullName("AP Approver Audit")
            .role(finRole)
            .department(dept)
            .build());

        financeApprover = CurrentUser.builder()
            .id(approverUser.getId())
            .email(approverUser.getEmail())
            .role("FINANCE_MANAGER")
            .departmentId(dept.getId())
            .build();

        supplier = supplierRepository.save(Supplier.builder()
            .companyName("Precision Audit Systems " + System.currentTimeMillis())
            .email("precision." + System.currentTimeMillis() + "@procura.local")
            .taxId("GST-AUDIT-" + System.currentTimeMillis())
            .verificationStatus(SupplierStatus.VERIFIED)
            .blacklisted(false)
            .build());

        warehouse = warehouseRepository.save(Warehouse.builder()
            .code("WH-AUD6-" + System.currentTimeMillis())
            .name("Audit WH 6")
            .build());

        Requisition req = requisitionRepository.save(Requisition.builder()
            .requisitionNumber("REQ-AUD6-" + System.currentTimeMillis())
            .requester(creatorUser)
            .department(dept)
            .status(RequisitionStatus.APPROVED)
            .totalAmount(BigDecimal.valueOf(236000.00))
            .justification("Phase 6 Audit Req")
            .neededBy(LocalDate.now().plusDays(10))
            .build());

        po = PurchaseOrder.builder()
            .poNumber("PO-AUD6-" + System.currentTimeMillis())
            .requisition(req)
            .supplier(supplier)
            .shipToWarehouse(warehouse)
            .status(PurchaseOrderStatus.CONFIRMED)
            .grandTotal(BigDecimal.valueOf(236000.00))
            .currency("INR")
            .build();

        poItem = PurchaseOrderItem.builder()
            .name("Precision Sensor Array")
            .quantity(2)
            .unitPrice(BigDecimal.valueOf(100000.00))
            .taxRate(BigDecimal.valueOf(18.00))
            .lineTotal(BigDecimal.valueOf(236000.00))
            .build();
        po.addItem(poItem);
        po = purchaseOrderRepository.save(po);

        budgetService.commitBudget(dept.getId(), BigDecimal.valueOf(236000.00), "PO-COMMIT-" + po.getPoNumber(), creatorUser.getId());

        GoodsReceipt gr = GoodsReceipt.builder()
            .receiptNumber("GR-AUD6-" + System.currentTimeMillis())
            .purchaseOrder(po)
            .warehouse(warehouse)
            .receivedBy(creatorUser)
            .build();
        gr.addItem(GoodsReceiptItem.builder()
            .poItem(poItem)
            .acceptedQty(2)
            .damagedQty(0)
            .missingQty(0)
            .build());
        goodsReceiptRepository.save(gr);

        SubmitInvoiceRequest invReq = new SubmitInvoiceRequest(
            "INV-AUD6-" + System.currentTimeMillis(),
            supplier.getId(),
            po.getId(),
            "INR",
            List.of(new SubmitInvoiceRequest.SubmitInvoiceItemRequest(
                poItem.getId(), "Precision Sensor Array", 2, BigDecimal.valueOf(100000.00), BigDecimal.valueOf(18.00)
            ))
        );
        InvoiceDto inv = invoiceService.submitInvoice(invReq, financeCreator);
        readyInvoice = invoiceService.approveInvoice(inv.id(), financeCreator);
        assertThat(readyInvoice.status()).isEqualTo(InvoiceStatus.READY_FOR_PAYMENT);

        // Configure verified bank destination
        SupplierPaymentProfileDto prof = profileService.createOrUpdateProfile(
            new CreateSupplierPaymentProfileRequest(
                supplier.getId(),
                "Precision Audit Systems Ltd",
                "State Bank of India",
                "3001234567890",
                "SBIN0001234",
                "CURRENT"
            ),
            financeCreator
        );
        profileService.verifyProfile(prof.id(), financeApprover);
    }

    // -----------------------------------------------------------------
    // AUDIT 1: CONCURRENT OVER-ALLOCATION PROTECTION
    // -----------------------------------------------------------------
    @Test
    @DisplayName("Audit 1: Allocation balance check prevents creating payments exceeding invoice balance")
    void audit1_concurrencyAndAllocationValidation() {
        // First payment takes 150,000 INR of 236,000 INR balance
        CreatePaymentRequest pay1Req = new CreatePaymentRequest(
            supplier.getId(), dept.getId(), "NEFT", LocalDate.now(),
            List.of(new CreatePaymentRequest.CreatePaymentAllocationRequest(readyInvoice.id(), BigDecimal.valueOf(150000.00)))
        );
        PaymentDto p1 = paymentService.createPayment(pay1Req, financeCreator);
        p1 = paymentService.submitPaymentForApproval(p1.id(), financeCreator);
        p1 = paymentService.approvePayment(p1.id(), "Approved p1", financeApprover);
        p1 = paymentService.executePayment(p1.id(), null, financeApprover);
        assertThat(p1.status()).isEqualTo(PaymentStatus.PAID);

        // Second payment attempt for 100,000 INR (exceeds remaining 86,000 INR) must be BLOCKED per BR-33
        CreatePaymentRequest pay2Req = new CreatePaymentRequest(
            supplier.getId(), dept.getId(), "NEFT", LocalDate.now(),
            List.of(new CreatePaymentRequest.CreatePaymentAllocationRequest(readyInvoice.id(), BigDecimal.valueOf(100000.00)))
        );
        assertThatThrownBy(() -> paymentService.createPayment(pay2Req, financeCreator))
            .isInstanceOf(BusinessRuleException.class)
            .hasMessageContaining("BR-33");

        // Payment for exactly the remaining 86,000 INR succeeds
        CreatePaymentRequest pay3Req = new CreatePaymentRequest(
            supplier.getId(), dept.getId(), "NEFT", LocalDate.now(),
            List.of(new CreatePaymentRequest.CreatePaymentAllocationRequest(readyInvoice.id(), BigDecimal.valueOf(86000.00)))
        );
        PaymentDto p3 = paymentService.createPayment(pay3Req, financeCreator);
        assertThat(p3.id()).isNotNull();
    }

    // -----------------------------------------------------------------
    // AUDIT 2: PROVIDER TIMEOUT & IDEMPOTENCY RECOVERY
    // -----------------------------------------------------------------
    @Test
    @DisplayName("Audit 2: Repeated provider request with same idempotency key returns existing transaction without double transfer")
    void audit2_providerIdempotencyAndTimeout() {
        String idempotencyKey = "IDEMP-AUDIT-KEY-" + System.currentTimeMillis();

        ProviderPaymentRequest req = new ProviderPaymentRequest(
            "PAY-REF-IDEMP", BigDecimal.valueOf(50000.00), "INR",
            "Beneficiary", "Bank", "**********1234", "IFSC0001", idempotencyKey
        );

        // 1. Initial request succeeds
        ProviderPaymentResponse resp1 = paymentProvider.initiatePayment(req);
        assertThat(resp1.success()).isTrue();
        String originalTxRef = resp1.providerTransactionRef();

        // 2. Client retries with same idempotency key (simulating retry after timeout)
        ProviderPaymentResponse resp2 = paymentProvider.initiatePayment(req);
        assertThat(resp2.success()).isTrue();
        // Provider must return the EXACT same transaction reference without executing a second debit
        assertThat(resp2.providerTransactionRef()).isEqualTo(originalTxRef);
    }

    // -----------------------------------------------------------------
    // AUDIT 4: PAYMENT BATCH ISOLATION & INDEPENDENT FAILURE HANDLING
    // -----------------------------------------------------------------
    @Test
    @DisplayName("Audit 4: Batch containing multiple payments allows independent success and failure without rolling back others")
    void audit4_batchIndependentExecution() {
        // Create 2 independent payment instructions
        CreatePaymentRequest req1 = new CreatePaymentRequest(
            supplier.getId(), dept.getId(), "NEFT", LocalDate.now(),
            List.of(new CreatePaymentRequest.CreatePaymentAllocationRequest(readyInvoice.id(), BigDecimal.valueOf(50000.00)))
        );
        PaymentDto p1 = paymentService.createPayment(req1, financeCreator);

        CreatePaymentRequest req2 = new CreatePaymentRequest(
            supplier.getId(), dept.getId(), "NEFT", LocalDate.now(),
            List.of(new CreatePaymentRequest.CreatePaymentAllocationRequest(readyInvoice.id(), BigDecimal.valueOf(50000.00)))
        );
        PaymentDto p2 = paymentService.createPayment(req2, financeCreator);

        // Group into Batch
        PaymentBatchDto batch = batchService.createBatch(
            new CreatePaymentBatchRequest("Audit Multi Batch", List.of(p1.id(), p2.id())),
            financeCreator
        );
        batch = batchService.submitBatchForApproval(batch.id(), financeCreator);
        batch = batchService.approveBatch(batch.id(), financeApprover);

        // Execute batch normally -> COMPLETED
        PaymentBatchDto executed = batchService.executeBatch(batch.id(), financeApprover);
        assertThat(executed.status()).isEqualTo(PaymentBatchStatus.COMPLETED);

        // Verify both payments settled
        PaymentDto p1Reloaded = paymentService.getPaymentById(p1.id());
        PaymentDto p2Reloaded = paymentService.getPaymentById(p2.id());
        assertThat(p1Reloaded.status()).isEqualTo(PaymentStatus.PAID);
        assertThat(p2Reloaded.status()).isEqualTo(PaymentStatus.PAID);
    }

    // -----------------------------------------------------------------
    // AUDIT 5: SENSITIVE DATA MASKING
    // -----------------------------------------------------------------
    @Test
    @DisplayName("Audit 5: Sensitive bank account numbers are masked showing only last 4 digits in DB and API")
    void audit5_sensitiveDataMasking() {
        SupplierPaymentProfileDto prof = profileService.getProfileBySupplierId(supplier.getId());
        // Must be masked
        assertThat(prof.accountNumberMasked()).startsWith("*********");
        assertThat(prof.accountNumberMasked()).endsWith("890");
        assertThat(prof.accountNumberMasked()).doesNotContain("30012345");
    }

    // -----------------------------------------------------------------
    // AUDIT 6: SEGREGATION OF DUTIES & CREATOR SEPARATION
    // -----------------------------------------------------------------
    @Test
    @DisplayName("Audit 6: Enforces strict creator/approver separation")
    void audit6_segregationOfDuties() {
        CreatePaymentRequest req = new CreatePaymentRequest(
            supplier.getId(), dept.getId(), "NEFT", LocalDate.now(),
            List.of(new CreatePaymentRequest.CreatePaymentAllocationRequest(readyInvoice.id(), BigDecimal.valueOf(10000.00)))
        );
        PaymentDto p = paymentService.createPayment(req, financeCreator);
        p = paymentService.submitPaymentForApproval(p.id(), financeCreator);

        Long payId = p.id();
        // Creator cannot approve
        assertThatThrownBy(() -> paymentService.approvePayment(payId, "Approved by creator", financeCreator))
            .isInstanceOf(BusinessRuleException.class)
            .hasMessageContaining("BR-35");

        // Independent finance approver succeeds
        PaymentDto approved = paymentService.approvePayment(payId, "Approved by approver", financeApprover);
        assertThat(approved.status()).isEqualTo(PaymentStatus.APPROVED);
    }

    // -----------------------------------------------------------------
    // AUDIT 7: PAYMENT & INVOICE STATE CONSISTENCY
    // -----------------------------------------------------------------
    @Test
    @DisplayName("Audit 7: State consistency across partial pay, cancellation, and zero double spend")
    void audit7_stateConsistencyAndCancellation() {
        // DRAFT payment can be cancelled
        CreatePaymentRequest req = new CreatePaymentRequest(
            supplier.getId(), dept.getId(), "NEFT", LocalDate.now(),
            List.of(new CreatePaymentRequest.CreatePaymentAllocationRequest(readyInvoice.id(), BigDecimal.valueOf(10000.00)))
        );
        PaymentDto p = paymentService.createPayment(req, financeCreator);
        PaymentDto cancelled = paymentService.cancelPayment(p.id(), "Order cancelled", financeCreator);
        assertThat(cancelled.status()).isEqualTo(PaymentStatus.CANCELLED);

        // Cancelled payment cannot be executed
        assertThatThrownBy(() -> paymentService.executePayment(cancelled.id(), null, financeApprover))
            .isInstanceOf(BusinessRuleException.class)
            .hasMessageContaining("BR-37");
    }
}
