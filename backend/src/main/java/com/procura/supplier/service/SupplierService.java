package com.procura.supplier.service;

import com.procura.security.CurrentUser;
import com.procura.shared.audit.AuditService;
import com.procura.shared.audit.AuditableAction;
import com.procura.shared.exception.BusinessRuleException;
import com.procura.shared.exception.ResourceNotFoundException;
import com.procura.shared.exception.StateTransitionException;
import com.procura.shared.exception.UnauthorizedException;
import com.procura.supplier.domain.*;
import com.procura.supplier.dto.*;
import com.procura.supplier.repo.SupplierDocumentRepository;
import com.procura.supplier.repo.SupplierRepository;
import com.procura.supplier.repo.SupplierUserRepository;
import com.procura.user.domain.User;
import com.procura.user.repo.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class SupplierService {

    private final SupplierRepository supplierRepository;
    private final SupplierDocumentRepository supplierDocumentRepository;
    private final SupplierUserRepository supplierUserRepository;
    private final UserRepository userRepository;
    private final AuditService auditService;

    @Transactional(readOnly = true)
    public Page<SupplierDto> searchSuppliers(SupplierStatus status, String search, Pageable pageable) {
        return supplierRepository.searchSuppliers(status, search, pageable)
                .map(this::toDto);
    }

    @Transactional(readOnly = true)
    public List<SupplierDto> getEligibleSuppliersForRfq() {
        // BR-09: Only VERIFIED suppliers can be invited to RFQs. Blacklisted suppliers must always be blocked.
        return supplierRepository.findByVerificationStatusAndBlacklistedFalse(SupplierStatus.VERIFIED)
                .stream()
                .map(this::toDto)
                .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public SupplierDto getSupplierById(Long id, CurrentUser currentUser) {
        enforceSupplierAccess(id, currentUser);
        Supplier supplier = supplierRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Supplier not found with id: " + id));
        return toDto(supplier);
    }

    @Transactional(readOnly = true)
    public Supplier getSupplierEntity(Long id) {
        return supplierRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Supplier not found with id: " + id));
    }

    @Transactional(readOnly = true)
    public Long getSupplierIdForUser(Long userId) {
        return supplierUserRepository.findByUserId(userId)
                .map(su -> su.getSupplier().getId())
                .orElse(null);
    }

    @Transactional
    public SupplierDto createSupplier(CreateSupplierRequest request, CurrentUser currentUser) {
        if (supplierRepository.findByEmail(request.getEmail()).isPresent()) {
            throw new BusinessRuleException("BR-09", "Supplier email already registered: " + request.getEmail());
        }
        if (supplierRepository.findByTaxId(request.getTaxId()).isPresent()) {
            throw new BusinessRuleException("BR-09", "Supplier Tax ID already registered: " + request.getTaxId());
        }

        Supplier supplier = Supplier.builder()
                .companyName(request.getCompanyName())
                .email(request.getEmail())
                .taxId(request.getTaxId())
                .verificationStatus(SupplierStatus.PENDING)
                .blacklisted(false)
                .build();

        Supplier saved = supplierRepository.save(supplier);
        log.info("Created supplier: id={}, name={}", saved.getId(), saved.getCompanyName());
        return toDto(saved);
    }

    @Transactional
    public SupplierDto verifySupplier(Long id, CurrentUser currentUser) {
        Supplier supplier = getSupplierEntity(id);

        if (supplier.getBlacklisted()) {
            throw new BusinessRuleException("BR-09", "Cannot verify a blacklisted supplier.");
        }

        // Allowed transitions: PENDING -> VERIFIED or RESTRICTED -> VERIFIED
        if (supplier.getVerificationStatus() != SupplierStatus.PENDING &&
            supplier.getVerificationStatus() != SupplierStatus.RESTRICTED) {
            throw new StateTransitionException("Cannot verify supplier in status: " + supplier.getVerificationStatus());
        }

        // Check for any expired documents before re-verifying
        List<SupplierDocument> docs = supplierDocumentRepository.findBySupplierId(supplier.getId());
        boolean hasExpiredDocs = docs.stream()
                .anyMatch(d -> d.getExpiresOn().isBefore(LocalDate.now()));
        if (hasExpiredDocs) {
            throw new BusinessRuleException("BR-31", "Cannot verify supplier with expired mandatory documents (BR-31).");
        }

        supplier.setVerificationStatus(SupplierStatus.VERIFIED);
        Supplier updated = supplierRepository.save(supplier);

        auditService.recordStandalone(
                currentUser != null ? currentUser.getId() : null,
                null,
                AuditableAction.SUPPLIER_VERIFIED,
                "SUPPLIER",
                supplier.getId(),
                "PENDING",
                "VERIFIED",
                null,
                null
        );
        return toDto(updated);
    }

    @Transactional
    public SupplierDto rejectSupplier(Long id, CurrentUser currentUser) {
        Supplier supplier = getSupplierEntity(id);

        if (supplier.getVerificationStatus() != SupplierStatus.PENDING &&
            supplier.getVerificationStatus() != SupplierStatus.VERIFIED) {
            throw new StateTransitionException("Cannot reject supplier in status: " + supplier.getVerificationStatus());
        }

        supplier.setVerificationStatus(SupplierStatus.REJECTED);
        Supplier updated = supplierRepository.save(supplier);
        return toDto(updated);
    }

    @Transactional
    public SupplierDto restrictSupplier(Long id, String reason, CurrentUser currentUser) {
        Supplier supplier = getSupplierEntity(id);

        if (supplier.getVerificationStatus() != SupplierStatus.VERIFIED) {
            throw new StateTransitionException("Only VERIFIED suppliers can be RESTRICTED.");
        }

        supplier.setVerificationStatus(SupplierStatus.RESTRICTED);
        Supplier updated = supplierRepository.save(supplier);
        log.warn("Supplier restricted: id={}, reason={}", id, reason);
        return toDto(updated);
    }

    @Transactional
    public SupplierDto setBlacklistStatus(Long id, boolean blacklisted, CurrentUser currentUser) {
        Supplier supplier = getSupplierEntity(id);
        supplier.setBlacklisted(blacklisted);
        if (blacklisted) {
            supplier.setVerificationStatus(SupplierStatus.RESTRICTED);
            auditService.recordStandalone(
                    currentUser != null ? currentUser.getId() : null,
                    null,
                    AuditableAction.SUPPLIER_BLACKLISTED,
                    "SUPPLIER",
                    supplier.getId(),
                    "false",
                    "true",
                    null,
                    null
            );
        }
        Supplier updated = supplierRepository.save(supplier);
        return toDto(updated);
    }

    @Transactional
    public SupplierDocumentDto uploadDocument(Long supplierId, UploadDocumentRequest request, CurrentUser currentUser) {
        enforceSupplierAccess(supplierId, currentUser);
        Supplier supplier = getSupplierEntity(supplierId);

        DocumentVerificationStatus docStatus = request.getExpiresOn().isBefore(LocalDate.now())
                ? DocumentVerificationStatus.EXPIRED
                : DocumentVerificationStatus.PENDING;

        SupplierDocument document = SupplierDocument.builder()
                .supplier(supplier)
                .type(request.getType())
                .storageKey(request.getStorageKey())
                .expiresOn(request.getExpiresOn())
                .verificationStatus(docStatus)
                .build();

        SupplierDocument saved = supplierDocumentRepository.save(document);
        return toDocDto(saved);
    }

    @Transactional
    public SupplierDocumentDto verifyDocument(Long documentId, CurrentUser currentUser) {
        SupplierDocument doc = supplierDocumentRepository.findById(documentId)
                .orElseThrow(() -> new ResourceNotFoundException("Document not found with id: " + documentId));

        if (doc.getExpiresOn().isBefore(LocalDate.now())) {
            doc.setVerificationStatus(DocumentVerificationStatus.EXPIRED);
            supplierDocumentRepository.save(doc);
            throw new BusinessRuleException("BR-31", "Cannot verify an expired document (BR-31).");
        }

        User verifier = (currentUser != null) ? userRepository.findById(currentUser.getId()).orElse(null) : null;

        doc.setVerificationStatus(DocumentVerificationStatus.VERIFIED);
        doc.setVerifiedBy(verifier);
        doc.setVerifiedAt(Instant.now());

        SupplierDocument updated = supplierDocumentRepository.save(doc);
        return toDocDto(updated);
    }

    @Transactional
    public void linkSupplierUser(Long supplierId, Long userId) {
        Supplier supplier = getSupplierEntity(supplierId);
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found: " + userId));

        if (supplierUserRepository.findByUserId(userId).isPresent()) {
            throw new BusinessRuleException("BR-11", "User is already linked to a supplier.");
        }

        SupplierUser su = SupplierUser.builder()
                .supplier(supplier)
                .user(user)
                .build();
        supplierUserRepository.save(su);
    }

    /**
     * BR-31: Expired mandatory supplier documents automatically restrict the supplier status to RESTRICTED.
     */
    @Scheduled(cron = "0 0 1 * * *")
    @Transactional
    public void checkDocumentExpiryAndEnforceRestrictions() {
        LocalDate today = LocalDate.now();
        List<SupplierDocument> expiredDocs = supplierDocumentRepository.findExpiredDocuments(
                today,
                DocumentVerificationStatus.EXPIRED
        );

        for (SupplierDocument doc : expiredDocs) {
            doc.setVerificationStatus(DocumentVerificationStatus.EXPIRED);
            supplierDocumentRepository.save(doc);

            Supplier supplier = doc.getSupplier();
            if (supplier.getVerificationStatus() == SupplierStatus.VERIFIED) {
                log.warn("BR-31 Enforced: Restricting supplier id={} due to expired document id={}",
                        supplier.getId(), doc.getId());
                supplier.setVerificationStatus(SupplierStatus.RESTRICTED);
                supplierRepository.save(supplier);

                auditService.recordStandalone(
                        null,
                        null,
                        AuditableAction.SUPPLIER_BLACKLISTED,
                        "SUPPLIER",
                        supplier.getId(),
                        "VERIFIED",
                        "RESTRICTED (BR-31 Expired doc " + doc.getType() + ")",
                        null,
                        null
                );
            }
        }
    }

    /**
     * BR-11: Strict supplier data isolation.
     */
    public void enforceSupplierAccess(Long targetSupplierId, CurrentUser currentUser) {
        if (currentUser == null) {
            throw new UnauthorizedException("Authentication required.");
        }
        if ("SUPPLIER".equals(currentUser.getRole())) {
            Long userSupplierId = getSupplierIdForUser(currentUser.getId());
            if (userSupplierId == null || !userSupplierId.equals(targetSupplierId)) {
                log.warn("BR-11 violation attempt: User {} attempted to access Supplier {}",
                        currentUser.getId(), targetSupplierId);
                throw new UnauthorizedException("Access denied: You can only access your own supplier profile (BR-11).");
            }
        }
    }

    private SupplierDto toDto(Supplier s) {
        List<SupplierDocumentDto> docs = (s.getDocuments() != null)
                ? s.getDocuments().stream().map(this::toDocDto).collect(Collectors.toList())
                : List.of();

        return SupplierDto.builder()
                .id(s.getId())
                .companyName(s.getCompanyName())
                .email(s.getEmail())
                .taxId(s.getTaxId())
                .verificationStatus(s.getVerificationStatus())
                .blacklisted(s.getBlacklisted())
                .ratingAvg(s.getRatingAvg())
                .createdAt(s.getCreatedAt())
                .updatedAt(s.getUpdatedAt())
                .documents(docs)
                .build();
    }

    private SupplierDocumentDto toDocDto(SupplierDocument d) {
        return SupplierDocumentDto.builder()
                .id(d.getId())
                .supplierId(d.getSupplier().getId())
                .type(d.getType())
                .storageKey(d.getStorageKey())
                .expiresOn(d.getExpiresOn())
                .verificationStatus(d.getVerificationStatus())
                .verifiedBy(d.getVerifiedBy() != null ? d.getVerifiedBy().getId() : null)
                .verifiedAt(d.getVerifiedAt())
                .createdAt(d.getCreatedAt())
                .build();
    }
}
