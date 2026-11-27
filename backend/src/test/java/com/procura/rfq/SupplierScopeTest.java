package com.procura.rfq;

import com.procura.department.domain.Department;
import com.procura.department.repo.DepartmentRepository;
import com.procura.requisition.domain.Requisition;
import com.procura.requisition.domain.RequisitionStatus;
import com.procura.requisition.repo.RequisitionRepository;
import com.procura.rfq.domain.Rfq;
import com.procura.rfq.domain.RfqStatus;
import com.procura.rfq.domain.RfqSupplier;
import com.procura.rfq.repo.RfqRepository;
import com.procura.rfq.repo.RfqSupplierRepository;
import com.procura.rfq.service.RfqService;
import com.procura.security.CurrentUser;
import com.procura.shared.exception.UnauthorizedException;
import com.procura.supplier.domain.Supplier;
import com.procura.supplier.domain.SupplierStatus;
import com.procura.supplier.domain.SupplierUser;
import com.procura.supplier.repo.SupplierRepository;
import com.procura.supplier.repo.SupplierUserRepository;
import com.procura.supplier.service.SupplierService;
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

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
public class SupplierScopeTest {

    @Autowired
    private SupplierService supplierService;

    @Autowired
    private RfqService rfqService;

    @Autowired
    private RfqRepository rfqRepository;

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

    private Supplier supplierA;
    private Supplier supplierB;
    private CurrentUser userSupplierA;
    private CurrentUser userSupplierB;
    private Rfq rfqForA;

    @BeforeEach
    void setUp() {
        Role suppRole = roleRepository.findByName("SUPPLIER")
                .orElseGet(() -> roleRepository.save(new Role(null, "SUPPLIER")));

        supplierA = supplierRepository.save(Supplier.builder()
                .companyName("Supplier Alpha")
                .email("alpha@supplier.com")
                .taxId("29AABCA1111A1Z1")
                .verificationStatus(SupplierStatus.VERIFIED)
                .build());

        supplierB = supplierRepository.save(Supplier.builder()
                .companyName("Supplier Beta")
                .email("beta@supplier.com")
                .taxId("29AABCB2222B1Z2")
                .verificationStatus(SupplierStatus.VERIFIED)
                .build());

        User uA = userRepository.save(User.builder()
                .email("user.alpha@supplier.com")
                .fullName("Alpha Agent")
                .passwordHash("hashed")
                .role(suppRole)
                .build());

        User uB = userRepository.save(User.builder()
                .email("user.beta@supplier.com")
                .fullName("Beta Agent")
                .passwordHash("hashed")
                .role(suppRole)
                .build());

        supplierUserRepository.save(SupplierUser.builder().supplier(supplierA).user(uA).build());
        supplierUserRepository.save(SupplierUser.builder().supplier(supplierB).user(uB).build());

        userSupplierA = CurrentUser.builder().id(uA.getId()).email(uA.getEmail()).role("SUPPLIER").build();
        userSupplierB = CurrentUser.builder().id(uB.getId()).email(uB.getEmail()).role("SUPPLIER").build();

        Department dept = departmentRepository.save(Department.builder()
                .name("Supply Chain Dept")
                .budgetTotal(new BigDecimal("1000000.00"))
                .currency("INR")
                .fiscalYear("2026-2027")
                .build());

        Requisition req = requisitionRepository.save(Requisition.builder()
                .requisitionNumber("REQ-ISO-01")
                .requester(uA)
                .department(dept)
                .status(RequisitionStatus.APPROVED)
                .totalAmount(new BigDecimal("100000.00"))
                .currency("INR")
                .justification("Scope test")
                .neededBy(LocalDate.now().plusDays(15))
                .items(new ArrayList<>())
                .build());

        rfqForA = rfqRepository.save(Rfq.builder()
                .rfqNumber("RFQ-ISO-A")
                .requisition(req)
                .status(RfqStatus.PUBLISHED)
                .deadline(Instant.now().plus(7, ChronoUnit.DAYS))
                .build());

        // Invite ONLY Supplier A
        rfqSupplierRepository.save(RfqSupplier.builder()
                .id(new RfqSupplier.RfqSupplierId(rfqForA.getId(), supplierA.getId()))
                .rfq(rfqForA)
                .supplier(supplierA)
                .build());
    }

    @Test
    @DisplayName("BR-11: Supplier Isolation - Supplier can view own profile, blocked from other profiles")
    void br11_supplierIsolation() {
        // Supplier A accesses Supplier A profile
        assertThat(supplierService.getSupplierById(supplierA.getId(), userSupplierA)).isNotNull();

        // Supplier B attempts to access Supplier A profile -> Unauthorized
        assertThatThrownBy(() -> supplierService.getSupplierById(supplierA.getId(), userSupplierB))
                .isInstanceOf(UnauthorizedException.class)
                .hasMessageContaining("BR-11");
    }

    @Test
    @DisplayName("BR-11: Supplier cannot access RFQ they were not invited to")
    void testSupplierCannotAccessUninvitedRfq() {
        // Supplier A can view RFQ
        assertThat(rfqService.getRfqById(rfqForA.getId(), userSupplierA)).isNotNull();

        // Supplier B cannot view RFQ -> Unauthorized
        assertThatThrownBy(() -> rfqService.getRfqById(rfqForA.getId(), userSupplierB))
                .isInstanceOf(UnauthorizedException.class)
                .hasMessageContaining("BR-11");
    }
}
