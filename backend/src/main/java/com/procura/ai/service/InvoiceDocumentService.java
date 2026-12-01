package com.procura.ai.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.procura.ai.domain.DocumentProcessingJob;
import com.procura.ai.domain.DocumentStatus;
import com.procura.ai.domain.InvoiceDocument;
import com.procura.ai.domain.InvoiceExtractionReview;
import com.procura.ai.dto.DocumentExtractionResultDto;
import com.procura.ai.dto.InvoiceDocumentDto;
import com.procura.ai.dto.ReviewExtractionRequest;
import com.procura.ai.dto.StructuredInvoiceData;
import com.procura.ai.dto.SubmitValidatedInvoiceRequest;
import com.procura.ai.repo.DocumentExtractionResultRepository;
import com.procura.ai.repo.DocumentProcessingJobRepository;
import com.procura.ai.repo.InvoiceDocumentRepository;
import com.procura.ai.repo.InvoiceExtractionReviewRepository;
import com.procura.ai.storage.DocumentStorageService;
import com.procura.purchaseorder.domain.PurchaseOrder;
import com.procura.purchaseorder.repo.PurchaseOrderRepository;
import com.procura.security.CurrentUser;
import com.procura.shared.exception.BusinessRuleException;
import com.procura.shared.exception.ResourceNotFoundException;
import com.procura.shared.exception.UnauthorizedException;
import com.procura.supplier.domain.Supplier;
import com.procura.supplier.repo.SupplierRepository;
import com.procura.supplier.repo.SupplierUserRepository;
import com.procura.user.domain.User;
import com.procura.user.repo.UserRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import jakarta.persistence.PersistenceContext;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class InvoiceDocumentService {

    private final InvoiceDocumentRepository documentRepository;
    private final DocumentProcessingJobRepository jobRepository;
    private final DocumentExtractionResultRepository extractionResultRepository;
    private final InvoiceExtractionReviewRepository reviewRepository;
    private final SupplierRepository supplierRepository;
    private final SupplierUserRepository supplierUserRepository;
    private final PurchaseOrderRepository purchaseOrderRepository;
    private final UserRepository userRepository;
    private final DocumentStorageService storageService;

    @PersistenceContext
    private EntityManager entityManager;

    private final ObjectMapper objectMapper = new ObjectMapper().registerModule(new JavaTimeModule());

    private static final List<String> ALLOWED_CONTENT_TYPES = List.of(
        "application/pdf",
        "image/jpeg",
        "image/jpg",
        "image/png"
    );

    private static final long MAX_FILE_SIZE_BYTES = 10 * 1024 * 1024; // 10MB

    /**
     * Upload an invoice document, validate MIME/signature, calculate SHA-256 hash,
     * store securely, and queue for processing.
     */
    @Transactional
    public InvoiceDocumentDto uploadDocument(
        MultipartFile file,
        Long supplierId,
        Long purchaseOrderId,
        CurrentUser currentUser
    ) {
        if (currentUser == null) {
            throw new UnauthorizedException("Authentication required.");
        }

        if (file == null || file.isEmpty()) {
            throw new BusinessRuleException("INVALID_FILE", "Upload file cannot be empty.");
        }

        if (file.getSize() > MAX_FILE_SIZE_BYTES) {
            throw new BusinessRuleException("FILE_TOO_LARGE", "File size exceeds the 10MB limit.");
        }

        String contentType = file.getContentType();
        if (contentType == null || !ALLOWED_CONTENT_TYPES.contains(contentType.toLowerCase())) {
            throw new BusinessRuleException("UNSUPPORTED_FORMAT", "Unsupported document format: " + contentType + ". Allowed: PDF, JPEG, PNG");
        }

        byte[] content;
        try {
            content = file.getBytes();
        } catch (IOException e) {
            throw new IllegalStateException("Failed to read upload file bytes", e);
        }

        // Validate File Signature (Magic Bytes)
        validateFileSignature(content, contentType);

        // SHA-256 Hash check for duplicate document uploads
        String sha256 = calculateSha256(content);
        documentRepository.findBySha256Hash(sha256).ifPresent(dup -> {
            log.warn("Duplicate document hash detected. Previously uploaded as UUID: {}", dup.getDocumentUuid());
        });

        User uploader = userRepository.findById(currentUser.getId())
            .orElseThrow(() -> new ResourceNotFoundException("User", currentUser.getId()));

        Long effectiveSupplierId = resolveEffectiveSupplierId(currentUser, supplierId);

        Supplier supplier = null;
        if (effectiveSupplierId != null) {
            supplier = supplierRepository.findById(effectiveSupplierId)
                .orElseThrow(() -> new ResourceNotFoundException("Supplier", effectiveSupplierId));
        }

        PurchaseOrder po = null;
        if (purchaseOrderId != null) {
            po = purchaseOrderRepository.findById(purchaseOrderId)
                .orElseThrow(() -> new ResourceNotFoundException("PurchaseOrder", purchaseOrderId));
            if (supplier != null && !po.getSupplier().getId().equals(supplier.getId())) {
                throw new BusinessRuleException("SUPPLIER_MISMATCH", "PO does not belong to the specified supplier.");
            }
        }

        String docUuid = "DOC-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        String storagePath = storageService.storeDocument(docUuid, file.getOriginalFilename(), content);

        InvoiceDocument doc = InvoiceDocument.builder()
            .documentUuid(docUuid)
            .originalFilename(file.getOriginalFilename() != null ? file.getOriginalFilename() : "invoice.pdf")
            .storagePath(storagePath)
            .contentType(contentType)
            .fileSizeBytes(file.getSize())
            .sha256Hash(sha256)
            .pageCount(1)
            .status(DocumentStatus.QUEUED)
            .supplier(supplier)
            .purchaseOrder(po)
            .uploadedBy(uploader)
            .build();

        InvoiceDocument saved = documentRepository.save(doc);

        // Queue processing job
        DocumentProcessingJob job = DocumentProcessingJob.builder()
            .jobUuid("JOB-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase())
            .document(saved)
            .stage(com.procura.ai.domain.JobStage.QUEUED)
            .build();
        jobRepository.save(job);

        return InvoiceDocumentDto.from(saved);
    }

    @Transactional(readOnly = true)
    public Page<InvoiceDocumentDto> listDocuments(Long supplierId, DocumentStatus status, Pageable pageable, CurrentUser currentUser) {
        Long effectiveSupplierId = resolveEffectiveSupplierId(currentUser, supplierId);
        return documentRepository.searchDocuments(effectiveSupplierId, status, pageable)
            .map(InvoiceDocumentDto::from);
    }

    @Transactional(readOnly = true)
    public InvoiceDocumentDto getDocument(Long id, CurrentUser currentUser) {
        InvoiceDocument doc = getAuthorizedDocument(id, currentUser);
        return InvoiceDocumentDto.from(doc);
    }

    @Transactional(readOnly = true)
    public byte[] getDocumentContent(Long id, CurrentUser currentUser) {
        InvoiceDocument doc = getAuthorizedDocument(id, currentUser);
        return storageService.retrieveDocument(doc.getStoragePath());
    }

    @Transactional(readOnly = true)
    public DocumentExtractionResultDto getExtractionResult(Long documentId, CurrentUser currentUser) {
        InvoiceDocument doc = getAuthorizedDocument(documentId, currentUser);

        return extractionResultRepository.findByDocumentId(doc.getId()).map(res -> {
            StructuredInvoiceData structured = null;
            try {
                if (res.getExtractedJson() != null && !res.getExtractedJson().isBlank()) {
                    structured = objectMapper.readValue(res.getExtractedJson(), StructuredInvoiceData.class);
                }
            } catch (Exception ex) {
                log.warn("Failed to deserialize structured invoice data for doc {}", doc.getDocumentUuid(), ex);
            }

            return new DocumentExtractionResultDto(
                res.getId(),
                doc.getId(),
                res.getRawOcrText(),
                res.getExtractedJson(),
                structured,
                res.getOverallConfidence(),
                res.getValidationStatus(),
                res.getValidationNotes(),
                res.getCreatedAt(),
                res.getUpdatedAt()
            );
        }).orElseThrow(() -> new ResourceNotFoundException("DocumentExtractionResult for doc", documentId));
    }

    /**
     * Submit human-in-the-loop review (Draft, Confirm, Reprocess, Reject).
     */
    @Transactional
    public DocumentExtractionResultDto reviewExtraction(
        Long documentId,
        ReviewExtractionRequest req,
        CurrentUser currentUser
    ) {
        InvoiceDocument doc = lockRefreshAndAuthorizeDocument(documentId, currentUser);

        var extractionResult = extractionResultRepository.findByDocumentId(doc.getId())
            .orElseThrow(() -> new ResourceNotFoundException("DocumentExtractionResult", documentId));

        User reviewer = userRepository.findById(currentUser.getId())
            .orElseThrow(() -> new ResourceNotFoundException("User", currentUser.getId()));

        InvoiceExtractionReview review = InvoiceExtractionReview.builder()
            .document(doc)
            .reviewedBy(reviewer)
            .originalExtractedJson(extractionResult.getExtractedJson())
            .correctedJson(req.correctedJson() != null ? req.correctedJson() : extractionResult.getExtractedJson())
            .reviewAction(req.reviewAction() != null ? req.reviewAction() : "CONFIRMED")
            .reviewerNotes(req.reviewerNotes())
            .reviewedAt(Instant.now())
            .build();
        reviewRepository.save(review);

        if ("REJECTED".equalsIgnoreCase(req.reviewAction())) {
            doc.setStatus(DocumentStatus.FAILED);
            doc.setUpdatedAt(Instant.now());
            documentRepository.save(doc);
        } else if ("REPROCESS_REQUESTED".equalsIgnoreCase(req.reviewAction())) {
            reprocessLockedDocument(doc);
        } else if ("CONFIRMED".equalsIgnoreCase(req.reviewAction())) {
            extractionResult.setExtractedJson(review.getCorrectedJson());
            extractionResult.setValidationStatus("VALID");
            extractionResult.setUpdatedAt(Instant.now());
            extractionResultRepository.save(extractionResult);
        }

        return getExtractionResult(documentId, currentUser);
    }

    @Transactional
    public InvoiceDocumentDto reprocessDocument(Long documentId, CurrentUser currentUser) {
        InvoiceDocument doc = lockRefreshAndAuthorizeDocument(documentId, currentUser);
        return reprocessLockedDocument(doc);
    }

    private InvoiceDocumentDto reprocessLockedDocument(InvoiceDocument doc) {
        if (doc.getStatus() == DocumentStatus.SUBMITTED) {
            throw new BusinessRuleException(
                "DOCUMENT_ALREADY_SUBMITTED",
                "Cannot reprocess document " + doc.getDocumentUuid() + " because it has already been submitted as an invoice."
            );
        }

        if (jobRepository.existsActiveJobForDocument(doc.getId())) {
            throw new BusinessRuleException(
                "ACTIVE_JOB_EXISTS",
                "An active processing job already exists for document " + doc.getDocumentUuid() + "."
            );
        }

        doc.setStatus(DocumentStatus.QUEUED);
        doc.setUpdatedAt(Instant.now());
        InvoiceDocument saved = documentRepository.save(doc);

        DocumentProcessingJob job = DocumentProcessingJob.builder()
            .jobUuid("JOB-RETRY-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase())
            .document(saved)
            .stage(com.procura.ai.domain.JobStage.QUEUED)
            .build();
        jobRepository.save(job);

        return InvoiceDocumentDto.from(saved);
    }

    @Transactional(readOnly = true)
    public InvoiceDocumentDto validateDocumentForSubmission(Long documentId, SubmitValidatedInvoiceRequest req, CurrentUser currentUser) {
        InvoiceDocument doc = getAuthorizedDocument(documentId, currentUser);

        if (isSupplierUser(currentUser)) {
            Long userSupplierId = getSupplierIdForUser(currentUser.getId());
            if (doc.getSupplier() != null && !doc.getSupplier().getId().equals(userSupplierId)) {
                throw new UnauthorizedException("Access denied: You can only submit invoices for your own supplier documents.");
            }
            if (req.supplierId() != null && !req.supplierId().equals(userSupplierId)) {
                throw new UnauthorizedException("Access denied: Target supplier ID mismatch with authenticated identity.");
            }
        }

        return InvoiceDocumentDto.from(doc);
    }

    @Transactional
    public void linkSubmittedInvoice(Long documentId, Long invoiceId) {
        documentRepository.findByIdForUpdate(documentId).ifPresent(doc -> {
            if (entityManager != null && entityManager.contains(doc)) {
                entityManager.refresh(doc, LockModeType.PESSIMISTIC_WRITE);
            }
            doc.setInvoiceId(invoiceId);
            doc.setStatus(DocumentStatus.SUBMITTED);
            doc.setUpdatedAt(Instant.now());
            documentRepository.save(doc);
        });
    }

    private InvoiceDocument lockRefreshAndAuthorizeDocument(Long documentId, CurrentUser currentUser) {
        if (currentUser == null) {
            throw new UnauthorizedException("Authentication required.");
        }

        InvoiceDocument doc = documentRepository.findByIdForUpdate(documentId)
            .orElseThrow(() -> new ResourceNotFoundException("InvoiceDocument", documentId));

        if (entityManager != null && entityManager.contains(doc)) {
            entityManager.refresh(doc, LockModeType.PESSIMISTIC_WRITE);
        }

        authorizeDocumentAccess(doc, documentId, currentUser);
        return doc;
    }

    private InvoiceDocument getAuthorizedDocument(Long documentId, CurrentUser currentUser) {
        if (currentUser == null) {
            throw new UnauthorizedException("Authentication required.");
        }

        InvoiceDocument doc = documentRepository.findById(documentId)
            .orElseThrow(() -> new ResourceNotFoundException("InvoiceDocument", documentId));

        authorizeDocumentAccess(doc, documentId, currentUser);
        return doc;
    }

    private void authorizeDocumentAccess(InvoiceDocument doc, Long documentId, CurrentUser currentUser) {
        if (isSupplierUser(currentUser)) {
            Long userSupplierId = getSupplierIdForUser(currentUser.getId());
            if (userSupplierId == null) {
                log.warn("BR-11 violation: Authenticated supplier user {} not mapped to any supplier", currentUser.getId());
                throw new UnauthorizedException("Access denied: Authenticated user is not linked to any supplier profile.");
            }
            if (doc.getSupplier() == null || !userSupplierId.equals(doc.getSupplier().getId())) {
                log.warn("BR-11 violation: Supplier user {} attempted unauthorized access to document {} belonging to supplier {}",
                    currentUser.getId(), documentId, doc.getSupplier() != null ? doc.getSupplier().getId() : "null");
                throw new UnauthorizedException("Access denied: You can only access your own supplier documents (BR-11).");
            }
        }
    }

    private Long resolveEffectiveSupplierId(CurrentUser currentUser, Long requestedSupplierId) {
        if (isSupplierUser(currentUser)) {
            Long userSupplierId = getSupplierIdForUser(currentUser.getId());
            if (userSupplierId == null) {
                throw new UnauthorizedException("Access denied: Authenticated user is not linked to any supplier profile.");
            }
            if (requestedSupplierId != null && !requestedSupplierId.equals(userSupplierId)) {
                log.warn("BR-11 violation attempt: Supplier user {} requested supplierId {} but belongs to {}",
                    currentUser.getId(), requestedSupplierId, userSupplierId);
                throw new UnauthorizedException("Access denied: Cannot access or specify another supplier's data (BR-11).");
            }
            return userSupplierId;
        }
        return requestedSupplierId;
    }

    private boolean isSupplierUser(CurrentUser currentUser) {
        if (currentUser == null || currentUser.getRole() == null) {
            return false;
        }
        String role = currentUser.getRole();
        return "SUPPLIER".equalsIgnoreCase(role) || "SUPPLIER_ADMIN".equalsIgnoreCase(role);
    }

    private Long getSupplierIdForUser(Long userId) {
        return supplierUserRepository.findByUserId(userId)
            .map(su -> su.getSupplier().getId())
            .orElse(null);
    }

    private void validateFileSignature(byte[] content, String contentType) {
        if (content.length < 4) {
            throw new BusinessRuleException("INVALID_FILE", "File is corrupted or too small.");
        }
        if ("application/pdf".equalsIgnoreCase(contentType)) {
            // %PDF
            if (content[0] != 0x25 || content[1] != 0x50 || content[2] != 0x44 || content[3] != 0x46) {
                throw new BusinessRuleException("INVALID_SIGNATURE", "INVALID_SIGNATURE: File claims to be PDF but lacks PDF magic bytes.");
            }
        } else if ("image/png".equalsIgnoreCase(contentType)) {
            // \x89PNG
            if ((content[0] & 0xFF) != 0x89 || content[1] != 0x50 || content[2] != 0x4E || content[3] != 0x47) {
                throw new BusinessRuleException("INVALID_SIGNATURE", "INVALID_SIGNATURE: File claims to be PNG but lacks PNG magic bytes.");
            }
        } else if ("image/jpeg".equalsIgnoreCase(contentType) || "image/jpg".equalsIgnoreCase(contentType)) {
            // \xFF\xD8\xFF
            if ((content[0] & 0xFF) != 0xFF || (content[1] & 0xFF) != 0xD8 || (content[2] & 0xFF) != 0xFF) {
                throw new BusinessRuleException("INVALID_SIGNATURE", "INVALID_SIGNATURE: File claims to be JPEG but lacks JPEG magic bytes.");
            }
        }
    }

    private String calculateSha256(byte[] data) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(data);
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 not available", e);
        }
    }
}
