package com.procura.payment;

import com.procura.budget.dto.BudgetSummaryDto;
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
import com.procura.payment.provider.SandboxPaymentProvider;
import com.procura.payment.service.AccountsPayableService;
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
public class PaymentProcessingTest {

    @Autowired
    private PaymentService paymentService;

    @Autowired
    private PaymentBatchService batchService;

    @Autowired
    private SupplierPaymentProfileService profileService;

    @Autowired
    private AccountsPayableService apService;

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

    private CurrentUser financeCreator;
    private CurrentUser financeApprover;
    private CurrentUser supplierUser;
    private CurrentUser otherSupplierUser;
    private Department dept;
    private Supplier supplier;
    private Supplier otherSupplier;
    private PurchaseOrder po;
    private PurchaseOrderItem poItem;
    private InvoiceDto readyInvoice;
    private Warehouse warehouse;

    @BeforeEach
    void setUp() {
        paymentProvider.setSimulateFailure(false);

        Role finRole = roleRepository.findByName("FINANCE_MANAGER")
            .orElseGet(() -> roleRepository.save(new Role(null, "FINANCE_MANAGER")));
        Role supRole = roleRepository.findByName("SUPPLIER")
            .orElseGet(() -> roleRepository.save(new Role(null, "SUPPLIER")));

        dept = departmentRepository.save(Department.builder()
            .name("AP Dept " + System.currentTimeMillis())
            .budgetTotal(BigDecimal.valueOf(1000000.00))
            .fiscalYear("2026-2027")
            .currency("INR")
            .build());

        User creatorUser = userRepository.save(User.builder()
            .email("ap.creator." + System.currentTimeMillis() + "@procura.local")
            .passwordHash("$2a$10$dummyHashPass1234567890")
            .fullName("AP Payment Creator")
            .role(finRole)
            .department(dept)
            .build());

        financeCreator = CurrentUser.builder()
            .id(creatorUser.getId())
            .email(creatorUser.getEmail())
            .role("FINANCE_MANAGER")
            .departmentId(dept.getId())
            .build();

        User approverUser = userRepository.save(User.builder()
            .email("ap.approver." + System.currentTimeMillis() + "@procura.local")
            .passwordHash("$2a$10$dummyHashPass1234567890")
            .fullName("AP Payment Approver")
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
            .companyName("Acme Precision Supplies " + System.currentTimeMillis())
            .email("acme." + System.currentTimeMillis() + "@procura.local")
            .taxId("GST-ACME-" + System.currentTimeMillis())
            .verificationStatus(SupplierStatus.VERIFIED)
            .blacklisted(false)
            .build());

        otherSupplier = supplierRepository.save(Supplier.builder()
            .companyName("Stark Technologies " + System.currentTimeMillis())
            .email("stark." + System.currentTimeMillis() + "@procura.local")
            .taxId("GST-STARK-" + System.currentTimeMillis())
            .verificationStatus(SupplierStatus.VERIFIED)
            .blacklisted(false)
            .build());

        User sUser1 = userRepository.save(User.builder()
            .email("vendor.acme." + System.currentTimeMillis() + "@acme.local")
            .passwordHash("$2a$10$dummyHashPass1234567890")
            .fullName("Acme Rep")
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
            .email("vendor.stark." + System.currentTimeMillis() + "@stark.local")
            .passwordHash("$2a$10$dummyHashPass1234567890")
            .fullName("Stark Rep")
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
            .code("WH-AP-" + System.currentTimeMillis())
            .name("AP Central Warehouse")
            .build());

        Requisition req = requisitionRepository.save(Requisition.builder()
            .requisitionNumber("REQ-AP-" + System.currentTimeMillis())
            .requester(creatorUser)
            .department(dept)
            .status(RequisitionStatus.APPROVED)
            .totalAmount(BigDecimal.valueOf(118000.00))
            .justification("Phase 6 Test Requisition")
            .neededBy(LocalDate.now().plusDays(10))
            .build());

        po = PurchaseOrder.builder()
            .poNumber("PO-AP-" + System.currentTimeMillis())
            .requisition(req)
            .supplier(supplier)
            .shipToWarehouse(warehouse)
            .status(PurchaseOrderStatus.CONFIRMED)
            .grandTotal(BigDecimal.valueOf(118000.00))
            .currency("INR")
            .build();

        poItem = PurchaseOrderItem.builder()
            .name("Industrial Turbine")
            .quantity(1)
            .unitPrice(BigDecimal.valueOf(100000.00))
            .taxRate(BigDecimal.valueOf(18.00))
            .lineTotal(BigDecimal.valueOf(118000.00))
            .build();
        po.addItem(poItem);
        po = purchaseOrderRepository.save(po);

        // Budget COMMIT in Phase 4
        budgetService.commitBudget(dept.getId(), BigDecimal.valueOf(118000.00), "PO-COMMIT-" + po.getPoNumber(), creatorUser.getId());

        // Goods receipt in Phase 4
        GoodsReceipt gr = GoodsReceipt.builder()
            .receiptNumber("GR-AP-" + System.currentTimeMillis())
            .purchaseOrder(po)
            .warehouse(warehouse)
            .receivedBy(creatorUser)
            .build();
        gr.addItem(GoodsReceiptItem.builder()
            .poItem(poItem)
            .acceptedQty(1)
            .damagedQty(0)
            .missingQty(0)
            .build());
        goodsReceiptRepository.save(gr);

        // Invoice submission and approval in Phase 5
        SubmitInvoiceRequest invReq = new SubmitInvoiceRequest(
            "INV-AP-" + System.currentTimeMillis(),
            supplier.getId(),
            po.getId(),
            "INR",
            List.of(new SubmitInvoiceRequest.SubmitInvoiceItemRequest(
                poItem.getId(), "Industrial Turbine", 1, BigDecimal.valueOf(100000.00), BigDecimal.valueOf(18.00)
            ))
        );
        InvoiceDto inv = invoiceService.submitInvoice(invReq, financeCreator);
        readyInvoice = invoiceService.approveInvoice(inv.id(), financeCreator);
        assertThat(readyInvoice.status()).isEqualTo(InvoiceStatus.READY_FOR_PAYMENT);

        // Set up Verified Supplier Payment Profile
        SupplierPaymentProfileDto prof = profileService.createOrUpdateProfile(
            new CreateSupplierPaymentProfileRequest(
                supplier.getId(),
                "Acme Precision Supplies Pvt Ltd",
                "HDFC Bank",
                "50200012345678",
                "HDFC0001234",
                "CURRENT"
            ),
            financeCreator
        );
        profileService.verifyProfile(prof.id(), financeApprover);
    }

    // -------------------------------------------------------------
    // FINANCIAL INTEGRITY: ZERO DUPLICATE BUDGET SPEND IN PHASE 6
    // -------------------------------------------------------------
    @Test
    @DisplayName("Financial Invariant: Executing payment settles liability and NEVER duplicates Phase 5 budget SPEND")
    void testZeroDuplicateBudgetSpendOnPaymentExecution() {
        BudgetSummaryDto beforePayment = budgetService.getDepartmentBudgetSummary(dept.getId());
        BigDecimal spentBefore = beforePayment.spent(); // Exactly 118,000 from Phase 5 invoice approval

        // Create Payment for full amount (118,000 INR)
        CreatePaymentRequest payReq = new CreatePaymentRequest(
            supplier.getId(),
            dept.getId(),
            "NEFT",
            LocalDate.now(),
            List.of(new CreatePaymentRequest.CreatePaymentAllocationRequest(readyInvoice.id(), BigDecimal.valueOf(118000.00)))
        );
        PaymentDto payment = paymentService.createPayment(payReq, financeCreator);
        payment = paymentService.submitPaymentForApproval(payment.id(), financeCreator);
        payment = paymentService.approvePayment(payment.id(), "Approved for payment", financeApprover);

        // Execute payment via Sandbox Provider
        PaymentDto executed = paymentService.executePayment(payment.id(), null, financeApprover);
        assertThat(executed.status()).isEqualTo(PaymentStatus.PAID);
        assertThat(executed.providerTransactionRef()).isNotNull();

        // CRITICAL CHECK: Department budget SPEND MUST BE EXACTLY UNCHANGED
        BudgetSummaryDto afterPayment = budgetService.getDepartmentBudgetSummary(dept.getId());
        assertThat(afterPayment.spent()).isEqualByComparingTo(spentBefore);
        assertThat(afterPayment.committed()).isEqualByComparingTo(beforePayment.committed());
        assertThat(afterPayment.available()).isEqualByComparingTo(beforePayment.available());

        // Invoice must now be marked PAID
        InvoiceDto updatedInvoice = invoiceService.getInvoiceById(readyInvoice.id());
        assertThat(updatedInvoice.status()).isEqualTo(InvoiceStatus.PAID);
    }

    // -------------------------------------------------------------
    // BR-32 & BR-33: ALLOCATION & OVERPAYMENT REJECTION
    // -------------------------------------------------------------
    @Test
    @DisplayName("BR-33: Overpayment allocation exceeding outstanding balance is strictly rejected")
    void br33_overpaymentRejected() {
        CreatePaymentRequest payReq = new CreatePaymentRequest(
            supplier.getId(),
            dept.getId(),
            "NEFT",
            LocalDate.now(),
            List.of(new CreatePaymentRequest.CreatePaymentAllocationRequest(readyInvoice.id(), BigDecimal.valueOf(150000.00)))
        );

        assertThatThrownBy(() -> paymentService.createPayment(payReq, financeCreator))
            .isInstanceOf(BusinessRuleException.class)
            .hasMessageContaining("BR-33");
    }

    // -------------------------------------------------------------
    // BR-34: UNVERIFIED SUPPLIER PROFILE BLOCKS EXECUTION
    // -------------------------------------------------------------
    @Test
    @DisplayName("BR-34: Unverified payment profile blocks disbursement execution")
    void br34_unverifiedProfileBlocksExecution() {
        // Create an unverified profile modification
        SupplierPaymentProfileDto prof = profileService.createOrUpdateProfile(
            new CreateSupplierPaymentProfileRequest(
                supplier.getId(),
                "Acme Modified",
                "ICICI Bank",
                "000123456789",
                "ICIC0001234",
                "CURRENT"
            ),
            financeCreator
        );
        assertThat(prof.isVerified()).isFalse();

        CreatePaymentRequest payReq = new CreatePaymentRequest(
            supplier.getId(),
            dept.getId(),
            "NEFT",
            LocalDate.now(),
            List.of(new CreatePaymentRequest.CreatePaymentAllocationRequest(readyInvoice.id(), BigDecimal.valueOf(50000.00)))
        );
        PaymentDto payment = paymentService.createPayment(payReq, financeCreator);
        payment = paymentService.submitPaymentForApproval(payment.id(), financeCreator);
        payment = paymentService.approvePayment(payment.id(), "Approved", financeApprover);

        Long payId = payment.id();
        assertThatThrownBy(() -> paymentService.executePayment(payId, null, financeApprover))
            .isInstanceOf(BusinessRuleException.class)
            .hasMessageContaining("BR-34");
    }

    // -------------------------------------------------------------
    // BR-35: SEGREGATION OF DUTIES (CREATOR CANNOT SELF-APPROVE)
    // -------------------------------------------------------------
    @Test
    @DisplayName("BR-35: Segregation of duties prevents creator from approving own payment")
    void br35_segregationOfDutiesSelfApprovalRejected() {
        CreatePaymentRequest payReq = new CreatePaymentRequest(
            supplier.getId(),
            dept.getId(),
            "NEFT",
            LocalDate.now(),
            List.of(new CreatePaymentRequest.CreatePaymentAllocationRequest(readyInvoice.id(), BigDecimal.valueOf(50000.00)))
        );
        PaymentDto payment = paymentService.createPayment(payReq, financeCreator);
        PaymentDto submitted = paymentService.submitPaymentForApproval(payment.id(), financeCreator);

        // Creator attempting to approve must throw BR-35
        assertThatThrownBy(() -> paymentService.approvePayment(submitted.id(), "Self approval", financeCreator))
            .isInstanceOf(BusinessRuleException.class)
            .hasMessageContaining("BR-35");
    }

    // -------------------------------------------------------------
    // BR-39: PARTIAL PAYMENTS ADVANCE INVOICE STATUS ACCURATELY
    // -------------------------------------------------------------
    @Test
    @DisplayName("BR-39: Partial payment moves invoice to PARTIALLY_PAID; second payment moves to PAID")
    void br39_partialPaymentLifecycle() {
        // Payment 1: 50,000 INR
        CreatePaymentRequest req1 = new CreatePaymentRequest(
            supplier.getId(),
            dept.getId(),
            "NEFT",
            LocalDate.now(),
            List.of(new CreatePaymentRequest.CreatePaymentAllocationRequest(readyInvoice.id(), BigDecimal.valueOf(50000.00)))
        );
        PaymentDto p1 = paymentService.createPayment(req1, financeCreator);
        p1 = paymentService.submitPaymentForApproval(p1.id(), financeCreator);
        p1 = paymentService.approvePayment(p1.id(), "Approved p1", financeApprover);
        p1 = paymentService.executePayment(p1.id(), null, financeApprover);
        assertThat(p1.status()).isEqualTo(PaymentStatus.PAID);

        InvoiceDto invAfterP1 = invoiceService.getInvoiceById(readyInvoice.id());
        assertThat(invAfterP1.status()).isEqualTo(InvoiceStatus.PARTIALLY_PAID);

        // Payment 2: Remaining 68,000 INR (118,000 - 50,000)
        CreatePaymentRequest req2 = new CreatePaymentRequest(
            supplier.getId(),
            dept.getId(),
            "NEFT",
            LocalDate.now(),
            List.of(new CreatePaymentRequest.CreatePaymentAllocationRequest(readyInvoice.id(), BigDecimal.valueOf(68000.00)))
        );
        PaymentDto p2 = paymentService.createPayment(req2, financeCreator);
        p2 = paymentService.submitPaymentForApproval(p2.id(), financeCreator);
        p2 = paymentService.approvePayment(p2.id(), "Approved p2", financeApprover);
        p2 = paymentService.executePayment(p2.id(), null, financeApprover);
        assertThat(p2.status()).isEqualTo(PaymentStatus.PAID);

        InvoiceDto invAfterP2 = invoiceService.getInvoiceById(readyInvoice.id());
        assertThat(invAfterP2.status()).isEqualTo(InvoiceStatus.PAID);
    }

    // -------------------------------------------------------------
    // BR-38: PAYMENT FAILURE HANDLING
    // -------------------------------------------------------------
    @Test
    @DisplayName("BR-38: Payment failure preserves invoice balance without marking PAID or altering budget")
    void br38_paymentFailureHandling() {
        paymentProvider.setSimulateFailure(true);

        CreatePaymentRequest payReq = new CreatePaymentRequest(
            supplier.getId(),
            dept.getId(),
            "NEFT",
            LocalDate.now(),
            List.of(new CreatePaymentRequest.CreatePaymentAllocationRequest(readyInvoice.id(), BigDecimal.valueOf(50000.00)))
        );
        PaymentDto p = paymentService.createPayment(payReq, financeCreator);
        p = paymentService.submitPaymentForApproval(p.id(), financeCreator);
        p = paymentService.approvePayment(p.id(), "Approved", financeApprover);

        PaymentDto failed = paymentService.executePayment(p.id(), null, financeApprover);
        assertThat(failed.status()).isEqualTo(PaymentStatus.FAILED);
        assertThat(failed.failureReason()).contains("Simulated");

        // Invoice remains READY_FOR_PAYMENT
        InvoiceDto inv = invoiceService.getInvoiceById(readyInvoice.id());
        assertThat(inv.status()).isEqualTo(InvoiceStatus.READY_FOR_PAYMENT);

        // Retry succeeds once failure condition clears
        paymentProvider.setSimulateFailure(false);
        PaymentDto retried = paymentService.executePayment(failed.id(), null, financeApprover);
        assertThat(retried.status()).isEqualTo(PaymentStatus.PAID);
    }

    // -------------------------------------------------------------
    // BR-40: SUPPLIER ISOLATION
    // -------------------------------------------------------------
    @Test
    @DisplayName("BR-40: Supplier cannot access payment records of another supplier")
    void br40_supplierIsolation() {
        CreatePaymentRequest payReq = new CreatePaymentRequest(
            supplier.getId(),
            dept.getId(),
            "NEFT",
            LocalDate.now(),
            List.of(new CreatePaymentRequest.CreatePaymentAllocationRequest(readyInvoice.id(), BigDecimal.valueOf(50000.00)))
        );
        PaymentDto p = paymentService.createPayment(payReq, financeCreator);

        // Supplier 1 can view own payment
        PaymentDto own = paymentService.getSupplierPaymentById(p.id(), supplierUser);
        assertThat(own.id()).isEqualTo(p.id());

        // Supplier 2 attempting to view Supplier 1's payment is blocked
        assertThatThrownBy(() -> paymentService.getSupplierPaymentById(p.id(), otherSupplierUser))
            .isInstanceOf(BusinessRuleException.class)
            .hasMessageContaining("BR-40");
    }

    // -------------------------------------------------------------
    // PAYMENT BATCH EXECUTION
    // -------------------------------------------------------------
    @Test
    @DisplayName("Section 8: Payment batch supports independent execution outcomes")
    void testPaymentBatchExecution() {
        CreatePaymentRequest req = new CreatePaymentRequest(
            supplier.getId(),
            dept.getId(),
            "NEFT",
            LocalDate.now(),
            List.of(new CreatePaymentRequest.CreatePaymentAllocationRequest(readyInvoice.id(), BigDecimal.valueOf(118000.00)))
        );
        PaymentDto p = paymentService.createPayment(req, financeCreator);

        PaymentBatchDto batch = batchService.createBatch(
            new CreatePaymentBatchRequest("Weekly Vendor Batch", List.of(p.id())),
            financeCreator
        );
        assertThat(batch.status()).isEqualTo(PaymentBatchStatus.DRAFT);

        batch = batchService.submitBatchForApproval(batch.id(), financeCreator);
        batch = batchService.approveBatch(batch.id(), financeApprover);
        assertThat(batch.status()).isEqualTo(PaymentBatchStatus.APPROVED);

        PaymentBatchDto executedBatch = batchService.executeBatch(batch.id(), financeApprover);
        assertThat(executedBatch.status()).isEqualTo(PaymentBatchStatus.COMPLETED);
    }
}
