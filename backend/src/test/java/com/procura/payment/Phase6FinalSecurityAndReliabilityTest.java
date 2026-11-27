package com.procura.payment;

import com.procura.budget.service.BudgetService;
import com.procura.department.domain.Department;
import com.procura.department.domain.Warehouse;
import com.procura.department.repo.DepartmentRepository;
import com.procura.department.repo.WarehouseRepository;
import com.procura.invoice.domain.Invoice;
import com.procura.invoice.domain.InvoiceStatus;
import com.procura.invoice.dto.InvoiceDto;
import com.procura.invoice.dto.SubmitInvoiceRequest;
import com.procura.invoice.repo.InvoiceRepository;
import com.procura.invoice.service.InvoiceService;
import com.procura.payment.crypto.BankAccountEncryptionService;
import com.procura.payment.crypto.DefaultKeyManagementService;
import com.procura.payment.crypto.EncryptedData;
import com.procura.payment.domain.*;
import com.procura.payment.dto.CreatePaymentRequest;
import com.procura.payment.dto.CreateSupplierPaymentProfileRequest;
import com.procura.payment.dto.PaymentDto;
import com.procura.payment.dto.SupplierPaymentProfileDto;
import com.procura.payment.provider.ProviderPaymentRequest;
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

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@ActiveProfiles("test")
class Phase6FinalSecurityAndReliabilityTest {

    @Autowired
    private BankAccountEncryptionService encryptionService;

    @Autowired
    private PaymentService paymentService;

    @Autowired
    private PaymentOutboxProcessor outboxProcessor;

    @Autowired
    private PaymentOutboxRepository outboxRepository;

    @Autowired
    private PaymentRepository paymentRepository;

    @Autowired
    private PaymentAttemptRepository attemptRepository;

    @Autowired
    private PaymentAllocationRepository allocationRepository;

    @Autowired
    private PaymentApprovalPolicyRepository policyRepository;

    @Autowired
    private SupplierPaymentProfileRepository profileRepository;

    @Autowired
    private SupplierPaymentProfileService profileService;

    @Autowired
    private InvoiceRepository invoiceRepository;

    @Autowired
    private InvoiceService invoiceService;

    @Autowired
    private BudgetService budgetService;

    @Autowired
    private RequisitionRepository requisitionRepository;

    @Autowired
    private PurchaseOrderRepository purchaseOrderRepository;

    @Autowired
    private GoodsReceiptRepository goodsReceiptRepository;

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
    private SandboxPaymentProvider paymentProvider;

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
            .name("SecReliability Dept " + System.currentTimeMillis())
            .budgetTotal(BigDecimal.valueOf(10000000.00))
            .fiscalYear("2026-2027")
            .currency("INR")
            .build());

        creatorUser = userRepository.save(User.builder()
            .email("sec.creator." + System.currentTimeMillis() + "@procura.local")
            .passwordHash("$2a$10$dummyHashPass1234567890")
            .fullName("AP Security Creator")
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
            .email("sec.mgr." + System.currentTimeMillis() + "@procura.local")
            .passwordHash("$2a$10$dummyHashPass1234567890")
            .fullName("AP Finance Manager")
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
            .email("sec.dir." + System.currentTimeMillis() + "@procura.local")
            .passwordHash("$2a$10$dummyHashPass1234567890")
            .fullName("Finance Director")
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
            .email("sec.cfo." + System.currentTimeMillis() + "@procura.local")
            .passwordHash("$2a$10$dummyHashPass1234567890")
            .fullName("Chief Financial Officer")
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
            .companyName("Security Test Global Supplier " + UUID.randomUUID())
            .email("sec." + System.currentTimeMillis() + "@supplier.local")
            .taxId("SEC-" + UUID.randomUUID().toString().substring(0, 8))
            .verificationStatus(SupplierStatus.VERIFIED)
            .blacklisted(false)
            .build());

        warehouse = warehouseRepository.save(Warehouse.builder()
            .code("WH-SEC-" + System.currentTimeMillis())
            .name("Sec Central WH " + UUID.randomUUID())
            .build());
    }

    private void configureVerifiedSupplierProfile(String accountNumber) {
        profileRepository.findBySupplierId(supplier.getId()).ifPresent(profileRepository::delete);
        SupplierPaymentProfileDto profile = profileService.createOrUpdateProfile(
            new CreateSupplierPaymentProfileRequest(
                supplier.getId(),
                "Security Test Beneficiary",
                "HDFC Bank",
                accountNumber,
                "HDFC0001234",
                "CURRENT"
            ),
            creatorCurrentUser
        );
        profileService.verifyProfile(profile.id(), managerCurrentUser);
    }

    private InvoiceDto createAndApproveInvoice(BigDecimal amount) {
        Requisition req = requisitionRepository.save(Requisition.builder()
            .requisitionNumber("REQ-SEC-" + System.currentTimeMillis() + "-" + UUID.randomUUID().toString().substring(0, 4))
            .requester(creatorUser)
            .department(dept)
            .status(RequisitionStatus.APPROVED)
            .totalAmount(amount)
            .justification("Security Verification Requisition")
            .neededBy(LocalDate.now().plusDays(10))
            .build());

        PurchaseOrder po = PurchaseOrder.builder()
            .poNumber("PO-SEC-" + System.currentTimeMillis() + "-" + UUID.randomUUID().toString().substring(0, 4))
            .requisition(req)
            .supplier(supplier)
            .shipToWarehouse(warehouse)
            .status(PurchaseOrderStatus.CONFIRMED)
            .grandTotal(amount)
            .currency("INR")
            .build();

        PurchaseOrderItem poItem = PurchaseOrderItem.builder()
            .name("Security Server Unit")
            .quantity(1)
            .unitPrice(amount)
            .taxRate(BigDecimal.ZERO)
            .lineTotal(amount)
            .build();
        po.addItem(poItem);
        po = purchaseOrderRepository.save(po);

        budgetService.commitBudget(dept.getId(), amount, "PO-COMMIT-" + po.getPoNumber(), creatorUser.getId());

        GoodsReceipt gr = GoodsReceipt.builder()
            .receiptNumber("GR-SEC-" + System.currentTimeMillis() + "-" + UUID.randomUUID().toString().substring(0, 4))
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
            "INV-SEC-" + System.currentTimeMillis() + "-" + UUID.randomUUID().toString().substring(0, 4),
            supplier.getId(),
            po.getId(),
            "INR",
            List.of(new SubmitInvoiceRequest.SubmitInvoiceItemRequest(
                poItem.getId(), "Security Server Unit", 1, amount, BigDecimal.ZERO
            ))
        );
        InvoiceDto inv = invoiceService.submitInvoice(invReq, creatorCurrentUser);
        return invoiceService.approveInvoice(inv.id(), managerCurrentUser);
    }

    // -----------------------------------------------------------------
    // 1. ENCRYPTION, PERSISTENCE ACROSS RESTARTS, AND TAMPER REJECTION
    // -----------------------------------------------------------------
    @Test
    @DisplayName("Verification 1: Bank accounts remain decryptable across restart simulations, reject wrong keys and tampered ciphertexts")
    void testEncryptionKeyStabilityAndTamperRejection() {
        String masterSecret = "SuperSecureExternalKmsMasterSecret2026";
        String activeKeyId = "kms-vault-key-v1";
        
        // 1. Initialize KMS instance 1
        DefaultKeyManagementService kms1 = new DefaultKeyManagementService(activeKeyId, masterSecret);
        BankAccountEncryptionService encService1 = new BankAccountEncryptionService(kms1);

        String originalAccount = "98765432109876";
        EncryptedData encrypted = encService1.encrypt(originalAccount);

        assertThat(encrypted.ciphertextBase64()).isNotEqualTo(originalAccount);
        assertThat(encrypted.ivBase64()).isNotNull();
        assertThat(encrypted.keyId()).isEqualTo(activeKeyId);

        // 2. Simulate complete application restart with same KMS configuration
        DefaultKeyManagementService kms2 = new DefaultKeyManagementService(activeKeyId, masterSecret);
        BankAccountEncryptionService encService2 = new BankAccountEncryptionService(kms2);

        String decryptedAfterRestart = encService2.decrypt(encrypted);
        assertThat(decryptedAfterRestart).isEqualTo(originalAccount);

        // 3. Verify wrong key / wrong master secret fails securely
        DefaultKeyManagementService kmsWrong = new DefaultKeyManagementService(activeKeyId, "DifferentMasterSecretKey");
        BankAccountEncryptionService encServiceWrong = new BankAccountEncryptionService(kmsWrong);

        assertThatThrownBy(() -> encServiceWrong.decrypt(encrypted))
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("Bank account decryption failed");

        // 4. Verify ciphertext tampering fails AEAD authentication
        byte[] tamperedCiphertextBytes = Base64.getDecoder().decode(encrypted.ciphertextBase64());
        tamperedCiphertextBytes[0] ^= 0x55; // Flip bit in authenticated ciphertext
        EncryptedData tamperedData = new EncryptedData(
            Base64.getEncoder().encodeToString(tamperedCiphertextBytes),
            encrypted.ivBase64(),
            encrypted.keyId()
        );

        assertThatThrownBy(() -> encService2.decrypt(tamperedData))
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("Bank account decryption failed");

        // 5. Verify IV tampering fails
        byte[] tamperedIvBytes = Base64.getDecoder().decode(encrypted.ivBase64());
        tamperedIvBytes[0] ^= 0xAA;
        EncryptedData tamperedIvData = new EncryptedData(
            encrypted.ciphertextBase64(),
            Base64.getEncoder().encodeToString(tamperedIvBytes),
            encrypted.keyId()
        );

        assertThatThrownBy(() -> encService2.decrypt(tamperedIvData))
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("Bank account decryption failed");
    }

    // -----------------------------------------------------------------
    // 2. TRANSACTIONAL OUTBOX CRASH RECOVERY SIMULATION
    // -----------------------------------------------------------------
    @Test
    @DisplayName("Verification 2: Outbox crash recovery re-processes uncommitted provider transactions without duplicate execution")
    void testOutboxCrashRecoverySimulation() {
        configureVerifiedSupplierProfile("112233445566");
        BigDecimal amount = BigDecimal.valueOf(50000.00);
        InvoiceDto inv = createAndApproveInvoice(amount);

        CreatePaymentRequest payReq = new CreatePaymentRequest(
            supplier.getId(), dept.getId(), "NEFT", LocalDate.now(),
            List.of(new CreatePaymentRequest.CreatePaymentAllocationRequest(inv.id(), amount))
        );
        PaymentDto payment = paymentService.createPayment(payReq, creatorCurrentUser);
        payment = paymentService.submitPaymentForApproval(payment.id(), creatorCurrentUser);
        payment = paymentService.approvePayment(payment.id(), "Approved L1", managerCurrentUser);

        // 1. Persist Outbox event in CLAIMED state simulating in-flight processing before a crash
        String idempotencyKey = "IDEMP-CRASH-" + payment.paymentReference();
        PaymentOutbox outbox = outboxRepository.save(PaymentOutbox.builder()
            .eventReference("OUTBOX-CRASH-" + System.currentTimeMillis())
            .payment(paymentRepository.findById(payment.id()).orElseThrow())
            .idempotencyKey(idempotencyKey)
            .status(OutboxStatus.CLAIMED)
            .claimedBy("WORKER_CRASHED_PID_9999")
            .claimedAt(Instant.now().minus(5, ChronoUnit.MINUTES)) // 5 mins ago -> stale claim
            .retryCount(0)
            .build());

        // 2. Simulate provider having executed the logical payment externally before the local crash
        ProviderPaymentRequest mockReq = new ProviderPaymentRequest(
            payment.paymentReference(), amount, "INR", supplier.getCompanyName(),
            "HDFC Bank", "••••••••5566", "HDFC0001234", idempotencyKey
        );
        ProviderPaymentResponse initialExternalResponse = paymentProvider.initiatePayment(mockReq);
        assertThat(initialExternalResponse.success()).isTrue();
        String initialTxRef = initialExternalResponse.providerTransactionRef();

        // 3. New processor instance runs after system restart and detects stale claimed event
        int recoveredCount = outboxProcessor.processPendingOutbox(10);
        assertThat(recoveredCount).isGreaterThanOrEqualTo(1);

        // 4. Verify outbox completed and transaction reference recovered from provider without duplicate transfer
        PaymentOutbox recoveredOutbox = outboxRepository.findById(outbox.getId()).orElseThrow();
        assertThat(recoveredOutbox.getStatus()).isEqualTo(OutboxStatus.COMPLETED);

        Payment settledPayment = paymentRepository.findById(payment.id()).orElseThrow();
        assertThat(settledPayment.getStatus()).isEqualTo(PaymentStatus.PAID);
        assertThat(settledPayment.getProviderTransactionRef()).isEqualTo(initialTxRef);

        // 5. Verify invoice transitioned to PAID
        Invoice updatedInvoice = invoiceRepository.findById(inv.id()).orElseThrow();
        assertThat(updatedInvoice.getStatus()).isEqualTo(InvoiceStatus.PAID);

        // 6. Verify allocations were not duplicated
        BigDecimal totalSettled = allocationRepository.sumSettledAmountByInvoiceIdExcludingPayment(inv.id(), 0L);
        assertThat(totalSettled).isEqualByComparingTo(amount);
    }

    // -----------------------------------------------------------------
    // 3. MULTI-LEVEL APPROVAL INTEGRITY & ROLE ENFORCEMENT
    // -----------------------------------------------------------------
    @Test
    @DisplayName("Verification 3: Sequential multi-tier approval strictly enforced with segregation of duties and rejection terminal state")
    void testApprovalIntegrityRules() {
        configureVerifiedSupplierProfile("334455667788");
        BigDecimal highAmount = BigDecimal.valueOf(750000.00); // Tier 3 (> 500k requires L1, L2, L3)
        InvoiceDto inv = createAndApproveInvoice(highAmount);

        CreatePaymentRequest payReq = new CreatePaymentRequest(
            supplier.getId(), dept.getId(), "RTGS", LocalDate.now(),
            List.of(new CreatePaymentRequest.CreatePaymentAllocationRequest(inv.id(), highAmount))
        );
        PaymentDto payment = paymentService.createPayment(payReq, creatorCurrentUser);
        payment = paymentService.submitPaymentForApproval(payment.id(), creatorCurrentUser);

        // Rule 1: Creator cannot approve (BR-35)
        Long pId = payment.id();
        assertThatThrownBy(() -> paymentService.approvePayment(pId, "Self Approve", creatorCurrentUser))
            .isInstanceOf(BusinessRuleException.class)
            .hasMessageContaining("BR-35");

        // Rule 2: Cannot skip Level 1 (Director with FINANCE_DIRECTOR cannot approve Level 1)
        assertThatThrownBy(() -> paymentService.approvePayment(pId, "Skip to L2", directorCurrentUser))
            .isInstanceOf(BusinessRuleException.class)
            .hasMessageContaining("INSUFFICIENT_APPROVAL_ROLE");

        // Execute Level 1 approval
        payment = paymentService.approvePayment(pId, "L1 Approved", managerCurrentUser);
        assertThat(payment.status()).isEqualTo(PaymentStatus.PENDING_APPROVAL);

        // Rule 3: Cannot skip Level 2 (CFO cannot approve before Director)
        assertThatThrownBy(() -> paymentService.approvePayment(pId, "Skip to L3", cfoCurrentUser))
            .isInstanceOf(BusinessRuleException.class)
            .hasMessageContaining("INSUFFICIENT_APPROVAL_ROLE");

        // Execute Level 2 approval
        payment = paymentService.approvePayment(pId, "L2 Approved", directorCurrentUser);
        assertThat(payment.status()).isEqualTo(PaymentStatus.PENDING_APPROVAL);

        // Execute Level 3 approval
        payment = paymentService.approvePayment(pId, "L3 Approved", cfoCurrentUser);
        assertThat(payment.status()).isEqualTo(PaymentStatus.APPROVED);

        // Rule 4: Already approved payment cannot be approved again
        assertThatThrownBy(() -> paymentService.approvePayment(pId, "Duplicate", cfoCurrentUser))
            .isInstanceOf(BusinessRuleException.class)
            .hasMessageContaining("Payment must be in PENDING_APPROVAL status to be approved.");
    }

    // -----------------------------------------------------------------
    // 4. CONCURRENT ALLOCATION WITH EXACT-BALANCE RACE
    // -----------------------------------------------------------------
    @Test
    @DisplayName("Verification 4: Concurrent exact-balance allocation race allows exactly one winner and rejects the second")
    void testConcurrentExactBalanceRace() throws Exception {
        configureVerifiedSupplierProfile("556677889900");
        BigDecimal invoiceAmount = BigDecimal.valueOf(20000.00);
        InvoiceDto inv = createAndApproveInvoice(invoiceAmount);

        int threads = 2;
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
                        List.of(new CreatePaymentRequest.CreatePaymentAllocationRequest(inv.id(), invoiceAmount))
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

        // Exactly one payment must claim the ₹20,000, and the second must be rejected with BR-33
        assertThat(successCount.get()).isEqualTo(1);
        assertThat(rejectionCount.get()).isEqualTo(1);

        BigDecimal totalAllocated = allocationRepository.sumAllocatedAmountByInvoiceId(inv.id());
        assertThat(totalAllocated).isEqualByComparingTo(invoiceAmount);
    }
}
