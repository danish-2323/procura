package com.procura.supplier;

import com.procura.security.CurrentUser;
import com.procura.shared.exception.BusinessRuleException;
import com.procura.supplier.domain.DocumentVerificationStatus;
import com.procura.supplier.domain.Supplier;
import com.procura.supplier.domain.SupplierDocument;
import com.procura.supplier.domain.SupplierStatus;
import com.procura.supplier.dto.CreateSupplierRequest;
import com.procura.supplier.dto.SupplierDto;
import com.procura.supplier.dto.UploadDocumentRequest;
import com.procura.supplier.repo.SupplierDocumentRepository;
import com.procura.supplier.repo.SupplierRepository;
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
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
public class SupplierDocumentExpiryTest {

    @Autowired
    private SupplierService supplierService;

    @Autowired
    private SupplierRepository supplierRepository;

    @Autowired
    private SupplierDocumentRepository supplierDocumentRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private RoleRepository roleRepository;

    private CurrentUser adminUser;
    private Supplier supplier;

    @BeforeEach
    void setUp() {
        Role adminRole = roleRepository.findByName("SUPER_ADMIN")
                .orElseGet(() -> roleRepository.save(new Role(null, "SUPER_ADMIN")));

        User admin = userRepository.save(User.builder()
                .email("admin.doc@procura.local")
                .fullName("System Admin")
                .passwordHash("hashed")
                .role(adminRole)
                .build());

        adminUser = CurrentUser.builder()
                .id(admin.getId())
                .email(admin.getEmail())
                .role("SUPER_ADMIN")
                .build();

        supplier = supplierRepository.save(Supplier.builder()
                .companyName("Industrial Spares Inc")
                .email("contact@industrialspares.com")
                .taxId("29AABCI7777K1Z7")
                .verificationStatus(SupplierStatus.VERIFIED)
                .blacklisted(false)
                .ratingAvg(new BigDecimal("4.00"))
                .build());
    }

    @Test
    @DisplayName("BR-31: Expired mandatory document automatically restricts supplier status")
    void br31_expiredDocRestrictsSupplier() {
        // Upload a document that has expired yesterday
        SupplierDocument doc = supplierDocumentRepository.save(SupplierDocument.builder()
                .supplier(supplier)
                .type("ISO_CERTIFICATE")
                .storageKey("docs/iso_cert.pdf")
                .expiresOn(LocalDate.now().minusDays(1))
                .verificationStatus(DocumentVerificationStatus.VERIFIED)
                .build());

        // Run scheduled document expiry verification
        supplierService.checkDocumentExpiryAndEnforceRestrictions();

        // Supplier must now be RESTRICTED (BR-31)
        Supplier reloadedSupplier = supplierRepository.findById(supplier.getId()).orElseThrow();
        assertThat(reloadedSupplier.getVerificationStatus()).isEqualTo(SupplierStatus.RESTRICTED);

        // Document status is updated to EXPIRED
        SupplierDocument reloadedDoc = supplierDocumentRepository.findById(doc.getId()).orElseThrow();
        assertThat(reloadedDoc.getVerificationStatus()).isEqualTo(DocumentVerificationStatus.EXPIRED);
    }

    @Test
    @DisplayName("Cannot verify supplier if any mandatory documents are expired")
    void testCannotVerifySupplierWithExpiredDocs() {
        supplier.setVerificationStatus(SupplierStatus.RESTRICTED);
        supplierRepository.save(supplier);

        supplierDocumentRepository.save(SupplierDocument.builder()
                .supplier(supplier)
                .type("TAX_CLEARANCE")
                .storageKey("docs/tax_clear.pdf")
                .expiresOn(LocalDate.now().minusDays(5))
                .verificationStatus(DocumentVerificationStatus.EXPIRED)
                .build());

        assertThatThrownBy(() -> supplierService.verifySupplier(supplier.getId(), adminUser))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("BR-31");
    }

    @Test
    @DisplayName("Supplier can be re-verified after renewing expired documents")
    void testReverifyAfterDocumentRenewal() {
        supplier.setVerificationStatus(SupplierStatus.RESTRICTED);
        supplierRepository.save(supplier);

        // Upload new document with valid future date
        UploadDocumentRequest request = new UploadDocumentRequest();
        request.setType("TAX_CLEARANCE_RENEWED");
        request.setStorageKey("docs/tax_clear_2027.pdf");
        request.setExpiresOn(LocalDate.now().plusYears(1));

        supplierService.uploadDocument(supplier.getId(), request, adminUser);

        SupplierDto verified = supplierService.verifySupplier(supplier.getId(), adminUser);
        assertThat(verified.getVerificationStatus()).isEqualTo(SupplierStatus.VERIFIED);
    }
}
