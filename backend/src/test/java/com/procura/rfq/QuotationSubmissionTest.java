package com.procura.rfq;

import com.procura.department.domain.Department;
import com.procura.department.repo.DepartmentRepository;
import com.procura.requisition.domain.Requisition;
import com.procura.requisition.domain.RequisitionItem;
import com.procura.requisition.domain.RequisitionStatus;
import com.procura.requisition.repo.RequisitionRepository;
import com.procura.rfq.domain.Rfq;
import com.procura.rfq.domain.RfqItem;
import com.procura.rfq.domain.RfqStatus;
import com.procura.rfq.domain.RfqSupplier;
import com.procura.rfq.dto.QuotationDto;
import com.procura.rfq.dto.SubmitQuotationItemRequest;
import com.procura.rfq.dto.SubmitQuotationRequest;
import com.procura.rfq.repo.RfqItemRepository;
import com.procura.rfq.repo.RfqRepository;
import com.procura.rfq.repo.RfqSupplierRepository;
import com.procura.rfq.service.RfqService;
import com.procura.security.CurrentUser;
import com.procura.shared.exception.BusinessRuleException;
import com.procura.supplier.domain.Supplier;
import com.procura.supplier.domain.SupplierStatus;
import com.procura.supplier.domain.SupplierUser;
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
public class QuotationSubmissionTest {

    @Autowired
    private RfqService rfqService;

    @Autowired
    private RfqRepository rfqRepository;

    @Autowired
    private RfqItemRepository rfqItemRepository;

    @Autowired
    private RfqSupplierRepository rfqSupplierRepository;

    @Autowired
    private RequisitionRepository requisitionRepository;

    @Autowired
    private SupplierRepository supplierRepository;

    @Autowired
    private SupplierUserRepository supplierUserRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private RoleRepository roleRepository;

    @Autowired
    private DepartmentRepository departmentRepository;

    @Autowired
    private com.procura.catalog.repo.CategoryRepository categoryRepository;

    private User supplierUser;
    private CurrentUser currentSupplierUser;
    private Supplier supplier;
    private Rfq publishedRfq;
    private RfqItem rfqItem;

    @BeforeEach
    void setUp() {
        Role suppRole = roleRepository.findByName("SUPPLIER")
                .orElseGet(() -> roleRepository.save(new Role(null, "SUPPLIER")));

        supplier = supplierRepository.save(Supplier.builder()
                .companyName("Precision Hardware Ltd")
                .email("contact@precisionhardware.com")
                .taxId("29AABCP8888K1Z8")
                .verificationStatus(SupplierStatus.VERIFIED)
                .blacklisted(false)
                .ratingAvg(new BigDecimal("4.80"))
                .build());

        supplierUser = userRepository.save(User.builder()
                .email("supplier.user@precisionhardware.com")
                .fullName("Precision Rep")
                .passwordHash("hashed")
                .role(suppRole)
                .build());

        supplierUserRepository.save(SupplierUser.builder()
                .supplier(supplier)
                .user(supplierUser)
                .build());

        currentSupplierUser = CurrentUser.builder()
                .id(supplierUser.getId())
                .email(supplierUser.getEmail())
                .role("SUPPLIER")
                .build();

        Department dept = departmentRepository.save(Department.builder()
                .name("IT Dept")
                .budgetTotal(new BigDecimal("500000.00"))
                .currency("INR")
                .fiscalYear("2026-2027")
                .build());

        Requisition req = requisitionRepository.save(Requisition.builder()
                .requisitionNumber("REQ-QSUB-01")
                .requester(supplierUser)
                .department(dept)
                .status(RequisitionStatus.APPROVED)
                .totalAmount(new BigDecimal("150000.00"))
                .currency("INR")
                .justification("Servers")
                .neededBy(LocalDate.now().plusDays(20))
                .items(new ArrayList<>())
                .build());

        com.procura.catalog.domain.Category category = categoryRepository.findByName("IT & Hardware")
                .orElseGet(() -> categoryRepository.save(com.procura.catalog.domain.Category.builder()
                        .name("IT & Hardware")
                        .description("IT Equipment")
                        .build()));

        RequisitionItem ri = RequisitionItem.builder()
                .requisition(req)
                .name("Server Rack 42U")
                .quantity(2)
                .estimatedPrice(new BigDecimal("75000.00"))
                .category(category)
                .build();
        req.getItems().add(ri);
        req = requisitionRepository.save(req);

        publishedRfq = rfqRepository.save(Rfq.builder()
                .rfqNumber("RFQ-QSUB-001")
                .requisition(req)
                .status(RfqStatus.PUBLISHED)
                .deadline(Instant.now().plus(5, ChronoUnit.DAYS))
                .build());

        rfqItem = rfqItemRepository.save(RfqItem.builder()
                .rfq(publishedRfq)
                .requisitionItem(req.getItems().get(0))
                .quantity(2)
                .build());

        // Invite supplier
        rfqSupplierRepository.save(RfqSupplier.builder()
                .id(new RfqSupplier.RfqSupplierId(publishedRfq.getId(), supplier.getId()))
                .rfq(publishedRfq)
                .supplier(supplier)
                .build());
    }

    @Test
    @DisplayName("Valid quotation submission creates quote and computes total")
    void testValidQuotationSubmission() {
        SubmitQuotationRequest request = new SubmitQuotationRequest();
        request.setRfqId(publishedRfq.getId());

        SubmitQuotationItemRequest itemReq = new SubmitQuotationItemRequest();
        itemReq.setRfqItemId(rfqItem.getId());
        itemReq.setUnitPrice(new BigDecimal("72000.00"));
        itemReq.setLeadTimeDays(7);
        request.setItems(List.of(itemReq));

        QuotationDto quote = rfqService.submitQuotation(request, currentSupplierUser);
        assertThat(quote).isNotNull();
        assertThat(quote.getTotalAmount()).isEqualByComparingTo(new BigDecimal("144000.00")); // 72000 * 2
        assertThat(quote.getSupplierId()).isEqualTo(supplier.getId());
    }

    @Test
    @DisplayName("BR-10: Deadline enforced in UTC; quotations after RFQ deadline rejected")
    void br10_deadlineEnforcedUtc() {
        // Set deadline in the past
        publishedRfq.setDeadline(Instant.now().minus(10, ChronoUnit.MINUTES));
        rfqRepository.save(publishedRfq);

        SubmitQuotationRequest request = new SubmitQuotationRequest();
        request.setRfqId(publishedRfq.getId());

        SubmitQuotationItemRequest itemReq = new SubmitQuotationItemRequest();
        itemReq.setRfqItemId(rfqItem.getId());
        itemReq.setUnitPrice(new BigDecimal("70000.00"));
        itemReq.setLeadTimeDays(5);
        request.setItems(List.of(itemReq));

        assertThatThrownBy(() -> rfqService.submitQuotation(request, currentSupplierUser))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("BR-10");
    }

    @Test
    @DisplayName("Duplicate quotation submission by same supplier is rejected")
    void testDuplicateQuotationRejected() {
        SubmitQuotationRequest request = new SubmitQuotationRequest();
        request.setRfqId(publishedRfq.getId());

        SubmitQuotationItemRequest itemReq = new SubmitQuotationItemRequest();
        itemReq.setRfqItemId(rfqItem.getId());
        itemReq.setUnitPrice(new BigDecimal("72000.00"));
        itemReq.setLeadTimeDays(7);
        request.setItems(List.of(itemReq));

        rfqService.submitQuotation(request, currentSupplierUser);

        // Attempt second submission
        assertThatThrownBy(() -> rfqService.submitQuotation(request, currentSupplierUser))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("already submitted");
    }
}
