package com.procura.payment.service;

import com.procura.payment.domain.SupplierPaymentProfile;
import com.procura.payment.dto.CreateSupplierPaymentProfileRequest;
import com.procura.payment.dto.SupplierPaymentProfileDto;
import com.procura.payment.repo.SupplierPaymentProfileRepository;
import com.procura.security.CurrentUser;
import com.procura.shared.audit.AuditService;
import com.procura.shared.audit.AuditableAction;
import com.procura.shared.exception.BusinessRuleException;
import com.procura.shared.exception.ResourceNotFoundException;
import com.procura.supplier.domain.Supplier;
import com.procura.supplier.repo.SupplierRepository;
import com.procura.supplier.repo.SupplierUserRepository;
import com.procura.user.domain.User;
import com.procura.user.repo.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
public class SupplierPaymentProfileService {

    private final SupplierPaymentProfileRepository profileRepository;
    private final SupplierRepository supplierRepository;
    private final SupplierUserRepository supplierUserRepository;
    private final UserRepository userRepository;
    private final AuditService auditService;
    private final com.procura.payment.crypto.BankAccountEncryptionService encryptionService;

    @Transactional
    public SupplierPaymentProfileDto createOrUpdateProfile(CreateSupplierPaymentProfileRequest req, CurrentUser user) {
        Supplier supplier = supplierRepository.findById(req.supplierId())
            .orElseThrow(() -> new ResourceNotFoundException("Supplier", req.supplierId()));

        // Mask account number: show only last 4 digits (e.g. **********1234)
        String rawAccount = req.accountNumber().trim();
        String masked = rawAccount.length() > 4
            ? "*".repeat(rawAccount.length() - 4) + rawAccount.substring(rawAccount.length() - 4)
            : "****";

        // Encrypt bank account number using AES-256-GCM
        com.procura.payment.crypto.EncryptedData encrypted = encryptionService.encrypt(rawAccount);

        SupplierPaymentProfile profile = profileRepository.findBySupplierId(supplier.getId())
            .orElse(SupplierPaymentProfile.builder().supplier(supplier).build());

        profile.setBeneficiaryName(req.beneficiaryName().trim());
        profile.setBankName(req.bankName().trim());
        profile.setAccountNumberMasked(masked);
        profile.setEncryptedAccountNumber(encrypted.ciphertextBase64());
        profile.setEncryptionIv(encrypted.ivBase64());
        profile.setEncryptionKeyId(encrypted.keyId());
        profile.setRoutingIdentifier(req.routingIdentifier().trim().toUpperCase());
        if (req.accountType() != null) {
            profile.setAccountType(req.accountType().trim().toUpperCase());
        }

        // BR-34: Any modification resets verification status to false
        profile.setIsVerified(false);
        profile.setVerifiedBy(null);
        profile.setVerifiedAt(null);
        profile.setUpdatedAt(Instant.now());

        SupplierPaymentProfile saved = profileRepository.save(profile);

        auditService.recordStandalone(
            user.getId(), null, AuditableAction.CONFIG_CHANGED, "SUPPLIER_PAYMENT_PROFILE", saved.getId(),
            null, "UPDATED_AND_UNVERIFIED", null, null
        );

        return SupplierPaymentProfileDto.from(saved);
    }

    @Transactional
    public SupplierPaymentProfileDto verifyProfile(Long profileId, CurrentUser user) {
        SupplierPaymentProfile profile = profileRepository.findById(profileId)
            .orElseThrow(() -> new ResourceNotFoundException("SupplierPaymentProfile", profileId));

        User verifier = userRepository.findById(user.getId())
            .orElseThrow(() -> new ResourceNotFoundException("User", user.getId()));

        profile.setIsVerified(true);
        profile.setVerifiedBy(verifier);
        profile.setVerifiedAt(Instant.now());
        profile.setUpdatedAt(Instant.now());

        SupplierPaymentProfile saved = profileRepository.save(profile);

        auditService.recordStandalone(
            user.getId(), null, AuditableAction.REQUISITION_APPROVED, "SUPPLIER_PAYMENT_PROFILE", saved.getId(),
            "UNVERIFIED", "VERIFIED", null, null
        );

        return SupplierPaymentProfileDto.from(saved);
    }

    @Transactional(readOnly = true)
    public List<SupplierPaymentProfileDto> getAllProfiles() {
        return profileRepository.findAll().stream()
            .map(SupplierPaymentProfileDto::from)
            .toList();
    }

    @Transactional(readOnly = true)
    public SupplierPaymentProfileDto getProfileBySupplierId(Long supplierId) {
        return profileRepository.findBySupplierId(supplierId)
            .map(SupplierPaymentProfileDto::from)
            .orElseThrow(() -> new ResourceNotFoundException("SupplierPaymentProfile for supplier", supplierId));
    }

    @Transactional(readOnly = true)
    public SupplierPaymentProfileDto getMySupplierProfile(CurrentUser user) {
        Long supplierId = supplierUserRepository.findByUserId(user.getId())
            .map(su -> su.getSupplier().getId())
            .orElseThrow(() -> new BusinessRuleException("BR-11", "No linked supplier account found for user: " + user.getUsername()));

        return getProfileBySupplierId(supplierId);
    }
}
