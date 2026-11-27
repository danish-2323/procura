package com.procura.rfq;

import com.procura.department.domain.Department;
import com.procura.department.repo.DepartmentRepository;
import com.procura.requisition.domain.Requisition;
import com.procura.requisition.domain.RequisitionItem;
import com.procura.requisition.domain.RequisitionStatus;
import com.procura.requisition.repo.RequisitionRepository;
import com.procura.rfq.domain.Rfq;
import com.procura.rfq.domain.RfqStatus;
import com.procura.rfq.dto.CreateRfqRequest;
import com.procura.rfq.dto.RfqDto;
import com.procura.rfq.service.RfqService;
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
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
public class RfqServiceTest {

    @Autowired
    private RfqService rfqService;

    @Autowired
    private RequisitionRepository requisitionRepository;

    @Autowired
    private SupplierRepository supplierRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private RoleRepository roleRepository;

    @Autowired
    private DepartmentRepository departmentRepository;

    @Autowired
    private com.procura.catalog.repo.CategoryRepository categoryRepository;

    private User procurementUser;
    private CurrentUser currentProcurementUser;
    private Requisition approvedRequisition;
    private Requisition draftRequisition;
    private Supplier verifiedSupplier;
    private Supplier blacklistedSupplier;
    private Supplier pendingSupplier;

    @BeforeEach
    void setUp() {
        Role procRole = roleRepository.findByName("PROCUREMENT_OFFICER")
                .orElseGet(() -> roleRepository.save(new Role(null, "PROCUREMENT_OFFICER")));

        Department dept = departmentRepository.save(Department.builder()
                .name("Procurement Dept")
                .budgetTotal(new BigDecimal("1000000.00"))
                .currency("INR")
                .fiscalYear("2026-2027")
                .build());

        procurementUser = userRepository.save(User.builder()
                .email("po.test@procura.local")
                .fullName("Procurement Officer")
                .passwordHash("hashed")
                .role(procRole)
                .department(dept)
                .build());

        currentProcurementUser = CurrentUser.builder()
                .id(procurementUser.getId())
                .email(procurementUser.getEmail())
                .role("PROCUREMENT_OFFICER")
                .build();

        com.procura.catalog.domain.Category category = categoryRepository.findByName("IT & Hardware")
                .orElseGet(() -> categoryRepository.save(com.procura.catalog.domain.Category.builder()
                        .name("IT & Hardware")
                        .description("IT Equipment")
                        .build()));

        // Setup Approved Requisition
        approvedRequisition = Requisition.builder()
                .requisitionNumber("REQ-APP-001")
                .requester(procurementUser)
                .department(dept)
                .status(RequisitionStatus.APPROVED)
                .totalAmount(new BigDecimal("50000.00"))
                .currency("INR")
                .justification("Laptops for engineering team")
                .neededBy(LocalDate.now().plusDays(30))
                .items(new ArrayList<>())
                .build();
        approvedRequisition.getItems().add(RequisitionItem.builder()
                .requisition(approvedRequisition)
                .name("Developer Laptop")
                .quantity(5)
                .estimatedPrice(new BigDecimal("10000.00"))
                .category(category)
                .build());
        approvedRequisition = requisitionRepository.save(approvedRequisition);

        // Setup Draft Requisition
        draftRequisition = requisitionRepository.save(Requisition.builder()
                .requisitionNumber("REQ-DFT-002")
                .requester(procurementUser)
                .department(dept)
                .status(RequisitionStatus.DRAFT)
                .totalAmount(new BigDecimal("20000.00"))
                .currency("INR")
                .justification("Draft req")
                .neededBy(LocalDate.now().plusDays(10))
                .items(new ArrayList<>())
                .build());

        // Setup Suppliers
        verifiedSupplier = supplierRepository.save(Supplier.builder()
                .companyName("Certified Tech Corp")
                .email("sales@certifiedtech.com")
                .taxId("29AABCT1234F1Z1")
                .verificationStatus(SupplierStatus.VERIFIED)
                .blacklisted(false)
                .ratingAvg(new BigDecimal("4.50"))
                .build());

        blacklistedSupplier = supplierRepository.save(Supplier.builder()
                .companyName("Blacklisted Tech Corp")
                .email("banned@badtech.com")
                .taxId("29AABCT9999F1Z9")
                .verificationStatus(SupplierStatus.VERIFIED)
                .blacklisted(true)
                .ratingAvg(new BigDecimal("1.00"))
                .build());

        pendingSupplier = supplierRepository.save(Supplier.builder()
                .companyName("Pending Tech Corp")
                .email("info@pendingtech.com")
                .taxId("29AABCT5555F1Z5")
                .verificationStatus(SupplierStatus.PENDING)
                .blacklisted(false)
                .build());
    }

    @Test
    @DisplayName("BR-03: Create RFQ from APPROVED requisition succeeds")
    void testCreateRfqFromApprovedRequisition() {
        CreateRfqRequest request = new CreateRfqRequest();
        request.setRequisitionId(approvedRequisition.getId());
        request.setDeadline(Instant.now().plus(7, ChronoUnit.DAYS));

        RfqDto rfq = rfqService.createRfq(request, currentProcurementUser);
        assertThat(rfq).isNotNull();
        assertThat(rfq.getStatus()).isEqualTo(RfqStatus.DRAFT);
        assertThat(rfq.getItems()).hasSize(1);
        assertThat(rfq.getItems().get(0).getItemName()).isEqualTo("Developer Laptop");
    }

    @Test
    @DisplayName("BR-03: Cannot create RFQ from non-APPROVED requisition")
    void br03_cannotCreateFromNonApproved() {
        CreateRfqRequest request = new CreateRfqRequest();
        request.setRequisitionId(draftRequisition.getId());
        request.setDeadline(Instant.now().plus(7, ChronoUnit.DAYS));

        assertThatThrownBy(() -> rfqService.createRfq(request, currentProcurementUser))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("BR-03");
    }

    @Test
    @DisplayName("BR-09: Only VERIFIED suppliers allowed; blacklisted and pending blocked")
    void br09_onlyVerifiedSuppliersAllowed() {
        CreateRfqRequest request = new CreateRfqRequest();
        request.setRequisitionId(approvedRequisition.getId());
        request.setDeadline(Instant.now().plus(7, ChronoUnit.DAYS));
        RfqDto rfq = rfqService.createRfq(request, currentProcurementUser);

        // Invite verified supplier succeeds
        rfqService.inviteSupplierToRfq(rfq.getId(), verifiedSupplier.getId(), currentProcurementUser);

        // Blacklisted supplier fails
        assertThatThrownBy(() -> rfqService.inviteSupplierToRfq(rfq.getId(), blacklistedSupplier.getId(), currentProcurementUser))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("BR-09");

        // Pending supplier fails
        assertThatThrownBy(() -> rfqService.inviteSupplierToRfq(rfq.getId(), pendingSupplier.getId(), currentProcurementUser))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("BR-09");
    }

    @Test
    @DisplayName("RFQ publishing requires at least one invited supplier and future deadline")
    void testPublishRfqLifecycle() {
        CreateRfqRequest request = new CreateRfqRequest();
        request.setRequisitionId(approvedRequisition.getId());
        request.setDeadline(Instant.now().plus(7, ChronoUnit.DAYS));
        RfqDto rfq = rfqService.createRfq(request, currentProcurementUser);

        // Publish without invites fails
        assertThatThrownBy(() -> rfqService.publishRfq(rfq.getId(), currentProcurementUser))
                .isInstanceOf(BusinessRuleException.class);

        // Invite verified supplier then publish succeeds
        rfqService.inviteSupplierToRfq(rfq.getId(), verifiedSupplier.getId(), currentProcurementUser);
        RfqDto published = rfqService.publishRfq(rfq.getId(), currentProcurementUser);
        assertThat(published.getStatus()).isEqualTo(RfqStatus.PUBLISHED);
    }
}
