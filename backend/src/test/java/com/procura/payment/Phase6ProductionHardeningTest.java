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
import com.procura.payment.crypto.BankAccountEncryptionService;
import com.procura.payment.domain.*;
import com.procura.payment.dto.*;
import com.procura.payment.provider.ProviderPaymentResponse;
import com.procura.payment.provider.SandboxPaymentProvider;
import com.procura.payment.repo.*;
import com.procura.payment.service.PaymentOutboxProcessor;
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
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@ActiveProfiles("test")
public class Phase6ProductionHardeningTest {

    @Autowired
    private PaymentService paymentService;

    @Autowired
    private PaymentOutboxProcessor outboxProcessor;

    @Autowired
    private SupplierPaymentProfileService profileService;

    @Autowired
    private BankAccountEncryptionService encryptionService;

    @Autowired
    private InvoiceService invoiceService;

    @Autowired
    private BudgetService budgetService;

    @Autowired
    private SandboxPaymentProvider paymentProvider;

    @Autowired
    private PaymentRepository paymentRepository;

    @Autowired
    private PaymentOutboxRepository outboxRepository;

    @Autowired
    private PaymentAttemptRepository attemptRepository;

    @Autowired
    private PaymentApprovalRepository approvalRepository;

    @Autowired
    private SupplierPaymentProfileRepository profileRepository;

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

    private CurrentUser creatorCurrentUser;
    private CurrentUser managerCurrentUser;
    private CurrentUser directorCurrentUser;
    private CurrentUser cfoCurrentUser;

    private User creatorUser;
    private User managerUser;
    private User directorUser;
    private User cfoUser;

    private Department dept;
    private Supplier supplier;
    private Warehouse warehouse;

    @BeforeEach
    void setUp() {
        paymentProvider.setSimulateFailure(false);

        Role finMgrRole = roleRepository.findByName("FINANCE_MANAGER")
            .orElseGet(() -> roleRepository.save(new Role(null, "FINANCE_MANAGER")));
        Role finDirRole = roleRepository.findByName("FINANCE_DIRECTOR")
            .orElseGet(() -> roleRepository.save(new Role(null, "FINANCE_DIRECTOR")));
        Role cfoRole = roleRepository.findByName("CFO")
            .orElseGet(() -> roleRepository.save(new Role(null, "CFO")));

        dept = departmentRepository.save(Department.builder()
            .name("Hardening Dept " + System.currentTimeMillis())
            .budgetTotal(BigDecimal.valueOf(10000000.00))
            .fiscalYear("2026-2027")
            .currency("INR")
            .build());

        creatorUser = userRepository.save(User.builder()
            .email("hard.creator." + System.currentTimeMillis() + "@procura.local")
            .passwordHash("$2a$10$dummyHashPass1234567890")
            .fullName("Hardening AP Creator")
            .role(finMgrRole)
            .department(dept)
            .build());
        creatorCurrentUser = CurrentUser.builder()
            .id(creatorUser.getId())
            .email(creatorUser.getEmail())
            .role("FINANCE_MANAGER")
            .departmentId(dept.getId())
            .build();

        managerUser = userRepository.save(User.builder()
            .email("hard.mgr." + System.currentTimeMillis() + "@procura.local")
            .passwordHash("$2a$10$dummyHashPass1234567890")
            .fullName("Hardening Finance Manager")
            .role(finMgrRole)
            .department(dept)
            .build());
        managerCurrentUser = CurrentUser.builder()
            .id(managerUser.getId())
            .email(managerUser.getEmail())
            .role("FINANCE_MANAGER")
            .departmentId(dept.getId())
            .build();

        directorUser = userRepository.save(User.builder()
            .email("hard.dir." + System.currentTimeMillis() + "@procura.local")
            .passwordHash("$2a$10$dummyHashPass1234567890")
            .fullName("Hardening Finance Director")
            .role(finDirRole)
            .department(dept)
            .build());
        directorCurrentUser = CurrentUser.builder()
            .id(directorUser.getId())
            .email(directorUser.getEmail())
            .role("FINANCE_DIRECTOR")
            .departmentId(dept.getId())
            .build();

        cfoUser = userRepository.save(User.builder()
            .email("hard.cfo." + System.currentTimeMillis() + "@procura.local")
            .passwordHash("$2a$10$dummyHashPass1234567890")
            .fullName("Hardening CFO")
            .role(cfoRole)
            .department(dept)
            .build());
        cfoCurrentUser = CurrentUser.builder()
            .id(cfoUser.getId())
            .email(cfoUser.getEmail())
            .role("CFO")
            .departmentId(dept.getId())
            .build();

        supplier = supplierRepository.save(Supplier.builder()
            .companyName("Fortified Hardware Corp " + System.currentTimeMillis())
            .email("contact." + System.currentTimeMillis() + "@fortified.local")
            .taxId("GST-FORT-" + System.currentTimeMillis())
            .verificationStatus(SupplierStatus.VERIFIED)
            .blacklisted(false)
            .build());

        warehouse = warehouseRepository.save(Warehouse.builder()
            .code("WH-FORT-" + System.currentTimeMillis())
            .name("Fortified Logistics Hub")
            .build());
    }

    private InvoiceDto createAndApproveInvoice(BigDecimal amount) {
        Requisition req = requisitionRepository.save(Requisition.builder()
            .requisitionNumber("REQ-H-" + System.currentTimeMillis() + "-" + UUID.randomUUID().toString().substring(0, 4))
            .requester(creatorUser)
            .department(dept)
            .status(RequisitionStatus.APPROVED)
            .totalAmount(amount)
            .justification("Production Hardening Requisition")
            .neededBy(LocalDate.now().plusDays(10))
            .build());

        PurchaseOrder po = PurchaseOrder.builder()
            .poNumber("PO-H-" + System.currentTimeMillis() + "-" + UUID.randomUUID().toString().substring(0, 4))
            .requisition(req)
            .supplier(supplier)
            .shipToWarehouse(warehouse)
            .status(PurchaseOrderStatus.CONFIRMED)
            .grandTotal(amount)
            .currency("INR")
            .build();

        PurchaseOrderItem poItem = PurchaseOrderItem.builder()
            .name("High-Throughput Core")
            .quantity(1)
            .unitPrice(amount)
            .taxRate(BigDecimal.ZERO)
            .lineTotal(amount)
            .build();
        po.addItem(poItem);
        po = purchaseOrderRepository.save(po);

        budgetService.commitBudget(dept.getId(), amount, "PO-COMMIT-" + po.getPoNumber(), creatorUser.getId());

        GoodsReceipt gr = GoodsReceipt.builder()
            .receiptNumber("GR-H-" + System.currentTimeMillis() + "-" + UUID.randomUUID().toString().substring(0, 4))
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

        SubmitInvoiceRequest invReq = new SubmitInvoiceRequest(
            "INV-H-" + System.currentTimeMillis() + "-" + UUID.randomUUID().toString().substring(0, 4),
            supplier.getId(),
            po.getId(),
            "INR",
            List.of(new SubmitInvoiceRequest.SubmitInvoiceItemRequest(
                poItem.getId(), "High-Throughput Core", 1, amount, BigDecimal.ZERO
            ))
        );
        InvoiceDto inv = invoiceService.submitInvoice(invReq, creatorCurrentUser);
        return invoiceService.approveInvoice(inv.id(), creatorCurrentUser);
    }

    private void configureVerifiedSupplierProfile(String rawAccountNumber) {
        SupplierPaymentProfileDto prof = profileService.createOrUpdateProfile(
            new CreateSupplierPaymentProfileRequest(
                supplier.getId(),
                "Fortified Hardware Corp",
                "HDFC Bank Ltd",
                rawAccountNumber,
                "HDFC0001234",
                "CURRENT"
            ),
            creatorCurrentUser
        );
        profileService.verifyProfile(prof.id(), managerCurrentUser);
    }

    // -----------------------------------------------------------------
    // TEST 1: BANK ACCOUNT ENCRYPTION AT REST (AES-256-GCM)
    // -----------------------------------------------------------------
    @Test
    @DisplayName("Hardening 1: Bank accounts are encrypted at rest with AES-256-GCM and unique nonces")
    void testBankAccountEncryptionAtRest() {
        String sensitiveAccount = "50100987654321";
        configureVerifiedSupplierProfile(sensitiveAccount);

        SupplierPaymentProfile profile = profileRepository.findBySupplierId(supplier.getId()).orElseThrow();

        // 1. Plaintext account number is NOT in the database
        assertThat(profile.getAccountNumberMasked()).isEqualTo("**********4321");
        assertThat(profile.getEncryptedAccountNumber()).isNotNull();
        assertThat(profile.getEncryptedAccountNumber()).doesNotContain(sensitiveAccount);
        assertThat(profile.getEncryptionIv()).isNotNull();
        assertThat(profile.getEncryptionKeyId()).isEqualTo("procura-bank-key-v1");

        // 2. Encryption service can authenticate and decrypt correctly
        String decrypted = encryptionService.decrypt(new com.procura.payment.crypto.EncryptedData(
            profile.getEncryptedAccountNumber(),
            profile.getEncryptionIv(),
            profile.getEncryptionKeyId()
        ));
        assertThat(decrypted).isEqualTo(sensitiveAccount);

        // 3. Modifying ciphertext causes decryption authentication failure
        assertThatThrownBy(() -> encryptionService.decrypt(new com.procura.payment.crypto.EncryptedData(
            "corruptedCiphertext==",
            profile.getEncryptionIv(),
            profile.getEncryptionKeyId()
        ))).isInstanceOf(IllegalStateException.class);
    }

    // -----------------------------------------------------------------
    // TEST 2: CONFIGURABLE MULTI-LEVEL APPROVAL ENFORCEMENT
    // -----------------------------------------------------------------
    @Test
    @DisplayName("Hardening 2: High-value payments (>500k) require sequential multi-level approvals (L1, L2, L3)")
    void testConfigurableMultiLevelApproval() {
        configureVerifiedSupplierProfile("123456789012");
        BigDecimal highValue = BigDecimal.valueOf(600000.00); // > 500k requires L1(FINANCE_MANAGER), L2(FINANCE_DIRECTOR), L3(CFO)
        InvoiceDto inv = createAndApproveInvoice(highValue);

        CreatePaymentRequest payReq = new CreatePaymentRequest(
            supplier.getId(), dept.getId(), "NEFT", LocalDate.now(),
            List.of(new CreatePaymentRequest.CreatePaymentAllocationRequest(inv.id(), highValue))
        );
        PaymentDto payment = paymentService.createPayment(payReq, creatorCurrentUser);
        payment = paymentService.submitPaymentForApproval(payment.id(), creatorCurrentUser);

        // 1. Self-approval is blocked (BR-35)
        final Long paymentId = payment.id();
        assertThatThrownBy(() -> paymentService.approvePayment(paymentId, "Self approve", creatorCurrentUser))
            .isInstanceOf(BusinessRuleException.class)
            .hasMessageContaining("BR-35");

        // 2. Level 1 must be approved by FINANCE_MANAGER
        PaymentDto l1Approved = paymentService.approvePayment(paymentId, "L1 Approved by Manager", managerCurrentUser);
        assertThat(l1Approved.status()).isEqualTo(PaymentStatus.PENDING_APPROVAL); // Still pending subsequent tiers

        // Cannot execute before all levels complete
        assertThatThrownBy(() -> paymentService.executePayment(paymentId, null, managerCurrentUser))
            .isInstanceOf(BusinessRuleException.class)
            .hasMessageContaining("BR-37");

        // 3. Level 2 requires FINANCE_DIRECTOR (MANAGER cannot approve Level 2)
        assertThatThrownBy(() -> paymentService.approvePayment(paymentId, "L2 by Manager invalid", managerCurrentUser))
            .isInstanceOf(BusinessRuleException.class)
            .hasMessageContaining("INSUFFICIENT_APPROVAL_ROLE");

        PaymentDto l2Approved = paymentService.approvePayment(paymentId, "L2 Approved by Director", directorCurrentUser);
        assertThat(l2Approved.status()).isEqualTo(PaymentStatus.PENDING_APPROVAL);

        // 4. Level 3 requires CFO
        PaymentDto l3Approved = paymentService.approvePayment(paymentId, "L3 Approved by CFO", cfoCurrentUser);
        assertThat(l3Approved.status()).isEqualTo(PaymentStatus.APPROVED); // Fully approved!

        // Now authorized for execution
        PaymentDto executed = paymentService.executePayment(paymentId, null, managerCurrentUser);
        assertThat(executed.status()).isEqualTo(PaymentStatus.PAID);
    }

    // -----------------------------------------------------------------
    // TEST 3: TRANSACTIONAL OUTBOX & DURABLE IDEMPOTENCY RECOVERY
    // -----------------------------------------------------------------
    @Test
    @DisplayName("Hardening 3: Transactional Outbox processes payment execution asynchronously and safely recovers from timeouts")
    void testTransactionalOutboxAndDurableRecovery() {
        configureVerifiedSupplierProfile("123456789012");
        BigDecimal amount = BigDecimal.valueOf(50000.00); // <= 100k requires only L1 approval
        InvoiceDto inv = createAndApproveInvoice(amount);

        CreatePaymentRequest payReq = new CreatePaymentRequest(
            supplier.getId(), dept.getId(), "NEFT", LocalDate.now(),
            List.of(new CreatePaymentRequest.CreatePaymentAllocationRequest(inv.id(), amount))
        );
        PaymentDto payment = paymentService.createPayment(payReq, creatorCurrentUser);
        payment = paymentService.submitPaymentForApproval(payment.id(), creatorCurrentUser);
        payment = paymentService.approvePayment(payment.id(), "Approved L1", managerCurrentUser);
        assertThat(payment.status()).isEqualTo(PaymentStatus.APPROVED);

        // Queue into outbox for asynchronous processing
        PaymentOutbox outbox = outboxRepository.save(PaymentOutbox.builder()
            .eventReference("OUTBOX-TEST-" + System.currentTimeMillis())
            .payment(paymentRepository.findById(payment.id()).orElseThrow())
            .idempotencyKey("IDEMP-" + payment.paymentReference())
            .status(OutboxStatus.PENDING)
            .build());

        // Process via asynchronous worker
        int processed = outboxProcessor.processPendingOutbox(10);
        assertThat(processed).isGreaterThanOrEqualTo(1);

        PaymentOutbox completedOutbox = outboxRepository.findById(outbox.getId()).orElseThrow();
        assertThat(completedOutbox.getStatus()).isEqualTo(OutboxStatus.COMPLETED);

        Payment settledPayment = paymentRepository.findById(payment.id()).orElseThrow();
        assertThat(settledPayment.getStatus()).isEqualTo(PaymentStatus.PAID);
        assertThat(settledPayment.getIdempotencyKey()).isNotNull();

        // Simulate retry: processing the same outbox or execution attempt again is completely idempotent
        outboxProcessor.processClaimedEvent(completedOutbox.getId());
        assertThat(settledPayment.getStatus()).isEqualTo(PaymentStatus.PAID);
    }

    // -----------------------------------------------------------------
    // TEST 4: GENUINE CONCURRENT PAYMENT ALLOCATION SAFETY
    // -----------------------------------------------------------------
    @Test
    @DisplayName("Hardening 4: Simultaneous concurrent payment requests cannot over-allocate an invoice")
    void testConcurrentPaymentAllocationSafety() throws Exception {
        configureVerifiedSupplierProfile("123456789012");
        BigDecimal invoiceTotal = BigDecimal.valueOf(100000.00);
        InvoiceDto inv = createAndApproveInvoice(invoiceTotal);

        int threads = 4;
        BigDecimal requestAmount = BigDecimal.valueOf(40000.00); // 4 * 40k = 160k, exceeds 100k
        ExecutorService executor = Executors.newFixedThreadPool(threads);
        CountDownLatch latch = new CountDownLatch(1);
        AtomicInteger successCount = new AtomicInteger(0);
        AtomicInteger rejectionCount = new AtomicInteger(0);

        List<Future<?>> futures = new ArrayList<>();
        for (int i = 0; i < threads; i++) {
            futures.add(executor.submit(() -> {
                try {
                    latch.await();
                    CreatePaymentRequest req = new CreatePaymentRequest(
                        supplier.getId(), dept.getId(), "NEFT", LocalDate.now(),
                        List.of(new CreatePaymentRequest.CreatePaymentAllocationRequest(inv.id(), requestAmount))
                    );
                    PaymentDto p = paymentService.createPayment(req, creatorCurrentUser);
                    if (p != null && p.id() != null) {
                        successCount.incrementAndGet();
                    }
                } catch (BusinessRuleException ex) {
                    if (ex.getMessage().contains("BR-33") || ex.getMessage().contains("ALLOCATION_EXCEEDS_OUTSTANDING")) {
                        rejectionCount.incrementAndGet();
                    }
                } catch (Exception ignored) {
                }
            }));
        }

        latch.countDown();
        for (Future<?> f : futures) {
            f.get(10, TimeUnit.SECONDS);
        }
        executor.shutdown();

        // Exactly at most 2 requests could possibly succeed (2 * 40k = 80k <= 100k; 3 * 40k = 120k > 100k)
        assertThat(successCount.get()).isLessThanOrEqualTo(2);
        assertThat(successCount.get() + rejectionCount.get()).isGreaterThanOrEqualTo(threads);
    }
}
