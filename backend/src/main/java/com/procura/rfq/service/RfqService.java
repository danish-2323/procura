package com.procura.rfq.service;

import com.procura.requisition.domain.Requisition;
import com.procura.requisition.domain.RequisitionItem;
import com.procura.requisition.domain.RequisitionStatus;
import com.procura.requisition.repo.RequisitionRepository;
import com.procura.rfq.domain.*;
import com.procura.rfq.dto.*;
import com.procura.rfq.repo.*;
import com.procura.security.CurrentUser;
import com.procura.shared.audit.AuditService;
import com.procura.shared.audit.AuditableAction;
import com.procura.shared.exception.BusinessRuleException;
import com.procura.shared.exception.ResourceNotFoundException;
import com.procura.shared.exception.StateTransitionException;
import com.procura.shared.exception.UnauthorizedException;
import com.procura.supplier.domain.Supplier;
import com.procura.supplier.domain.SupplierStatus;
import com.procura.supplier.repo.SupplierRepository;
import com.procura.supplier.service.SupplierService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.*;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class RfqService {

    private final RfqRepository rfqRepository;
    private final RfqItemRepository rfqItemRepository;
    private final RfqSupplierRepository rfqSupplierRepository;
    private final QuotationRepository quotationRepository;
    private final QuotationScoreRepository quotationScoreRepository;
    private final RfqAwardRepository rfqAwardRepository;
    private final RequisitionRepository requisitionRepository;
    private final SupplierRepository supplierRepository;
    private final SupplierService supplierService;
    private final QuotationEvaluationService evaluationService;
    private final AuditService auditService;

    @Transactional(readOnly = true)
    public Page<RfqDto> searchRfqs(RfqStatus status, String search, Pageable pageable) {
        return rfqRepository.searchRfqs(status, search, pageable).map(this::toDto);
    }

    @Transactional(readOnly = true)
    public Page<RfqDto> getInvitedRfqsForSupplier(CurrentUser currentUser, Pageable pageable) {
        Long supplierId = supplierService.getSupplierIdForUser(currentUser.getId());
        if (supplierId == null) {
            return Page.empty(pageable);
        }
        return rfqRepository.findInvitedRfqsForSupplier(supplierId, pageable).map(this::toDto);
    }

    @Transactional(readOnly = true)
    public RfqDto getRfqById(Long id, CurrentUser currentUser) {
        Rfq rfq = getRfqEntity(id);
        if ("SUPPLIER".equals(currentUser.getRole())) {
            enforceSupplierInvitation(rfq, currentUser);
        }
        return toDto(rfq);
    }

    @Transactional(readOnly = true)
    public Rfq getRfqEntity(Long id) {
        return rfqRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("RFQ not found with id: " + id));
    }

    /**
     * BR-03: No RFQ or PO can be created from a non-APPROVED requisition.
     */
    @Transactional
    public RfqDto createRfq(CreateRfqRequest request, CurrentUser currentUser) {
        Requisition requisition = requisitionRepository.findById(request.getRequisitionId())
                .orElseThrow(() -> new ResourceNotFoundException("Requisition not found with id: " + request.getRequisitionId()));

        if (requisition.getStatus() != RequisitionStatus.APPROVED) {
            log.warn("BR-03 violation attempt: Cannot create RFQ from requisition {} with status {}",
                    requisition.getId(), requisition.getStatus());
            throw new BusinessRuleException("BR-03", "BR-03 violation: RFQ can only be created from an APPROVED requisition.");
        }

        if (rfqRepository.findByRequisitionId(requisition.getId()).isPresent()) {
            throw new BusinessRuleException("BR-03", "An RFQ has already been created for this requisition.");
        }

        if (request.getDeadline().isBefore(Instant.now())) {
            throw new BusinessRuleException("BR-10", "RFQ deadline must be in the future (UTC).");
        }

        String rfqNumber = "RFQ-" + Instant.now().toEpochMilli();

        Rfq rfq = Rfq.builder()
                .rfqNumber(rfqNumber)
                .requisition(requisition)
                .status(RfqStatus.DRAFT)
                .deadline(request.getDeadline())
                .build();

        Rfq savedRfq = rfqRepository.save(rfq);

        List<RfqItem> items = new ArrayList<>();
        for (RequisitionItem reqItem : requisition.getItems()) {
            RfqItem rfqItem = RfqItem.builder()
                    .rfq(savedRfq)
                    .requisitionItem(reqItem)
                    .quantity(reqItem.getQuantity())
                    .build();
            items.add(rfqItemRepository.save(rfqItem));
        }
        savedRfq.setItems(items);

        if (request.getInitialSupplierIds() != null) {
            for (Long supId : request.getInitialSupplierIds()) {
                inviteSupplierToRfq(savedRfq.getId(), supId, currentUser);
            }
        }

        return toDto(savedRfq);
    }

    /**
     * BR-09: Only VERIFIED suppliers invited to RFQs; blacklisted blocked.
     */
    @Transactional
    public void inviteSupplierToRfq(Long rfqId, Long supplierId, CurrentUser currentUser) {
        Rfq rfq = getRfqEntity(rfqId);
        if (rfq.getStatus() != RfqStatus.DRAFT && rfq.getStatus() != RfqStatus.PUBLISHED) {
            throw new StateTransitionException("Cannot invite suppliers to RFQ in status: " + rfq.getStatus());
        }

        Supplier supplier = supplierRepository.findById(supplierId)
                .orElseThrow(() -> new ResourceNotFoundException("Supplier not found with id: " + supplierId));

        if (supplier.getBlacklisted()) {
            log.warn("BR-09 violation attempt: Attempted to invite blacklisted supplier {}", supplierId);
            throw new BusinessRuleException("BR-09", "BR-09 violation: Blacklisted suppliers cannot be invited to RFQs.");
        }

        if (supplier.getVerificationStatus() != SupplierStatus.VERIFIED) {
            log.warn("BR-09 violation attempt: Supplier {} is not VERIFIED (status: {})",
                    supplierId, supplier.getVerificationStatus());
            throw new BusinessRuleException("BR-09", "BR-09 violation: Only VERIFIED suppliers can be invited to RFQs.");
        }

        if (rfqSupplierRepository.findByRfqIdAndSupplierId(rfqId, supplierId).isPresent()) {
            throw new BusinessRuleException("BR-09", "Supplier is already invited to this RFQ.");
        }

        RfqSupplier rfqSupplier = RfqSupplier.builder()
                .id(new RfqSupplier.RfqSupplierId(rfqId, supplierId))
                .rfq(rfq)
                .supplier(supplier)
                .invitedAt(Instant.now())
                .build();

        rfqSupplierRepository.save(rfqSupplier);
    }

    @Transactional
    public RfqDto publishRfq(Long id, CurrentUser currentUser) {
        Rfq rfq = getRfqEntity(id);

        if (rfq.getStatus() != RfqStatus.DRAFT) {
            throw new StateTransitionException("Only DRAFT RFQs can be PUBLISHED.");
        }

        List<RfqSupplier> invites = rfqSupplierRepository.findByRfqId(id);
        if (invites.isEmpty()) {
            throw new BusinessRuleException("BR-09", "RFQ must have at least one invited supplier before publishing.");
        }

        if (rfq.getDeadline().isBefore(Instant.now())) {
            throw new BusinessRuleException("BR-10", "Cannot publish RFQ: Deadline is in the past.");
        }

        rfq.setStatus(RfqStatus.PUBLISHED);
        Rfq saved = rfqRepository.save(rfq);

        auditService.recordStandalone(
                currentUser != null ? currentUser.getId() : null,
                null,
                AuditableAction.RFQ_PUBLISHED,
                "RFQ",
                rfq.getId(),
                "DRAFT",
                "PUBLISHED (" + invites.size() + " suppliers)",
                null,
                null
        );

        return toDto(saved);
    }

    @Transactional
    public RfqDto closeRfq(Long id, CurrentUser currentUser) {
        Rfq rfq = getRfqEntity(id);
        if (rfq.getStatus() != RfqStatus.PUBLISHED) {
            throw new StateTransitionException("Only PUBLISHED RFQs can be CLOSED.");
        }
        rfq.setStatus(RfqStatus.CLOSED);
        return toDto(rfqRepository.save(rfq));
    }

    @Transactional
    public RfqDto cancelRfq(Long id, CurrentUser currentUser) {
        Rfq rfq = getRfqEntity(id);
        if (rfq.getStatus() == RfqStatus.AWARDED || rfq.getStatus() == RfqStatus.CANCELLED) {
            throw new StateTransitionException("Cannot cancel RFQ in status: " + rfq.getStatus());
        }
        rfq.setStatus(RfqStatus.CANCELLED);
        return toDto(rfqRepository.save(rfq));
    }

    /**
     * BR-10: Quotations after RFQ deadline rejected (server UTC check).
     * BR-11: Supplier isolation enforced.
     */
    @Transactional
    public QuotationDto submitQuotation(SubmitQuotationRequest request, CurrentUser currentUser) {
        Rfq rfq = getRfqEntity(request.getRfqId());

        if (rfq.getStatus() != RfqStatus.PUBLISHED) {
            throw new BusinessRuleException("BR-10", "Quotations can only be submitted for PUBLISHED RFQs.");
        }

        Instant nowUtc = Instant.now();
        if (nowUtc.isAfter(rfq.getDeadline())) {
            log.warn("BR-10 violation attempt: Quotation submitted after deadline for RFQ {}. Now={}, Deadline={}",
                    rfq.getId(), nowUtc, rfq.getDeadline());
            throw new BusinessRuleException("BR-10", "BR-10 violation: Quotations submitted after the RFQ deadline are rejected (server UTC check).");
        }

        Long supplierId;
        if (currentUser != null && "SUPPLIER".equals(currentUser.getRole())) {
            supplierId = supplierService.getSupplierIdForUser(currentUser.getId());
            if (supplierId == null) {
                throw new UnauthorizedException("Authenticated user is not linked to any supplier profile.");
            }
        } else {
            throw new UnauthorizedException("Only supplier users can submit quotations.");
        }

        Supplier supplier = supplierRepository.findById(supplierId)
                .orElseThrow(() -> new ResourceNotFoundException("Supplier not found"));

        if (rfqSupplierRepository.findByRfqIdAndSupplierId(rfq.getId(), supplierId).isEmpty()) {
            throw new BusinessRuleException("BR-11", "Supplier was not invited to this RFQ.");
        }

        if (quotationRepository.findByRfqIdAndSupplierId(rfq.getId(), supplierId).isPresent()) {
            throw new BusinessRuleException("BR-10", "Supplier has already submitted a quotation for this RFQ.");
        }

        BigDecimal totalAmount = BigDecimal.ZERO;
        List<QuotationItem> quotationItems = new ArrayList<>();

        Quotation quotation = Quotation.builder()
                .rfq(rfq)
                .supplier(supplier)
                .status(QuotationStatus.SUBMITTED)
                .totalAmount(BigDecimal.ZERO)
                .currency("INR")
                .submittedAt(nowUtc)
                .build();

        Quotation savedQuotation = quotationRepository.save(quotation);

        Map<Long, RfqItem> rfqItemMap = rfqItemRepository.findByRfqId(rfq.getId()).stream()
                .collect(Collectors.toMap(RfqItem::getId, item -> item));

        for (SubmitQuotationItemRequest itemReq : request.getItems()) {
            RfqItem rfqItem = rfqItemMap.get(itemReq.getRfqItemId());
            if (rfqItem == null) {
                throw new BusinessRuleException("BR-10", "Invalid RFQ item ID: " + itemReq.getRfqItemId());
            }

            BigDecimal lineTotal = itemReq.getUnitPrice().multiply(BigDecimal.valueOf(rfqItem.getQuantity()));
            totalAmount = totalAmount.add(lineTotal);

            QuotationItem qi = QuotationItem.builder()
                    .quotation(savedQuotation)
                    .rfqItem(rfqItem)
                    .unitPrice(itemReq.getUnitPrice())
                    .leadTimeDays(itemReq.getLeadTimeDays())
                    .build();
            quotationItems.add(qi);
        }

        savedQuotation.setItems(quotationItems);
        savedQuotation.setTotalAmount(totalAmount);
        Quotation finalQuotation = quotationRepository.save(savedQuotation);

        return toQuotationDto(finalQuotation);
    }

    @Transactional(readOnly = true)
    public List<QuotationDto> getQuotationsForRfq(Long rfqId, CurrentUser currentUser) {
        Rfq rfq = getRfqEntity(rfqId);

        if (currentUser != null && "SUPPLIER".equals(currentUser.getRole())) {
            Long userSupplierId = supplierService.getSupplierIdForUser(currentUser.getId());
            return quotationRepository.findByRfqIdAndSupplierId(rfqId, userSupplierId)
                    .stream()
                    .map(this::toQuotationDto)
                    .collect(Collectors.toList());
        }

        return quotationRepository.findByRfqId(rfqId).stream()
                .map(this::toQuotationDto)
                .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public List<QuotationDto> getQuotationsForCurrentSupplier(CurrentUser currentUser) {
        Long userSupplierId = supplierService.getSupplierIdForUser(currentUser.getId());
        if (userSupplierId == null) {
            return List.of();
        }
        return quotationRepository.findBySupplierId(userSupplierId).stream()
                .map(this::toQuotationDto)
                .collect(Collectors.toList());
    }

    @Transactional
    public List<QuotationDto> evaluateQuotations(Long rfqId, EvaluationWeightsConfig weights, CurrentUser currentUser) {
        Rfq rfq = getRfqEntity(rfqId);
        List<Quotation> quotations = quotationRepository.findByRfqId(rfqId);

        if (quotations.isEmpty()) {
            throw new BusinessRuleException("EVALUATION", "No quotations available to evaluate for this RFQ.");
        }

        evaluationService.evaluateQuotations(quotations, weights);

        return quotationRepository.findByRfqId(rfqId).stream()
                .map(this::toQuotationDto)
                .collect(Collectors.toList());
    }

    @Transactional
    public RfqDto awardRfq(Long rfqId, AwardRfqRequest request, CurrentUser currentUser) {
        Rfq rfq = getRfqEntity(rfqId);

        if (rfq.getStatus() != RfqStatus.CLOSED && rfq.getStatus() != RfqStatus.PUBLISHED) {
            throw new StateTransitionException("RFQ can only be awarded when PUBLISHED or CLOSED.");
        }

        Quotation winningQuote = quotationRepository.findById(request.getQuotationId())
                .orElseThrow(() -> new ResourceNotFoundException("Quotation not found with id: " + request.getQuotationId()));

        if (!winningQuote.getRfq().getId().equals(rfq.getId())) {
            throw new BusinessRuleException("AWARD", "Selected quotation does not belong to this RFQ.");
        }

        if (rfqAwardRepository.existsByRfqId(rfq.getId())) {
            throw new BusinessRuleException("AWARD", "RFQ has already been awarded.");
        }

        for (RfqItem item : rfq.getItems()) {
            RfqAward award = RfqAward.builder()
                    .rfq(rfq)
                    .quotation(winningQuote)
                    .requisitionItem(item.getRequisitionItem())
                    .awardedQty(item.getQuantity())
                    .build();
            rfqAwardRepository.save(award);
        }

        winningQuote.setStatus(QuotationStatus.SELECTED);
        quotationRepository.save(winningQuote);

        List<Quotation> otherQuotes = quotationRepository.findByRfqId(rfq.getId());
        for (Quotation q : otherQuotes) {
            if (!q.getId().equals(winningQuote.getId())) {
                q.setStatus(QuotationStatus.REJECTED);
                quotationRepository.save(q);
            }
        }

        rfq.setStatus(RfqStatus.AWARDED);
        Rfq awardedRfq = rfqRepository.save(rfq);

        auditService.recordStandalone(
                currentUser != null ? currentUser.getId() : null,
                null,
                AuditableAction.RFQ_AWARDED,
                "RFQ",
                rfq.getId(),
                "PUBLISHED/CLOSED",
                "AWARDED to " + winningQuote.getSupplier().getCompanyName() + " (" + winningQuote.getTotalAmount() + ")",
                null,
                null
        );

        return toDto(awardedRfq);
    }

    @Scheduled(fixedRate = 60000)
    @Transactional
    public void autoCloseExpiredRfqs() {
        List<Rfq> expiredRfqs = rfqRepository.findByStatusAndDeadlineBefore(RfqStatus.PUBLISHED, Instant.now());
        for (Rfq r : expiredRfqs) {
            r.setStatus(RfqStatus.CLOSED);
            rfqRepository.save(r);
            log.info("Auto-closed RFQ {} after deadline passed.", r.getRfqNumber());
        }
    }

    private void enforceSupplierInvitation(Rfq rfq, CurrentUser currentUser) {
        Long userSupplierId = supplierService.getSupplierIdForUser(currentUser.getId());
        if (userSupplierId == null || rfqSupplierRepository.findByRfqIdAndSupplierId(rfq.getId(), userSupplierId).isEmpty()) {
            throw new UnauthorizedException("Access denied: You are not invited to this RFQ (BR-11).");
        }
    }

    private RfqDto toDto(Rfq r) {
        List<RfqItemDto> items = (r.getItems() != null)
                ? r.getItems().stream().map(this::toItemDto).collect(Collectors.toList())
                : List.of();

        List<Long> supplierIds = (r.getInvitedSuppliers() != null)
                ? r.getInvitedSuppliers().stream().map(s -> s.getSupplier().getId()).collect(Collectors.toList())
                : List.of();

        int quoteCount = (r.getQuotations() != null) ? r.getQuotations().size() : 0;

        return RfqDto.builder()
                .id(r.getId())
                .rfqNumber(r.getRfqNumber())
                .requisitionId(r.getRequisition().getId())
                .requisitionNumber(r.getRequisition().getRequisitionNumber())
                .status(r.getStatus())
                .deadline(r.getDeadline())
                .version(r.getVersion())
                .createdAt(r.getCreatedAt())
                .updatedAt(r.getUpdatedAt())
                .items(items)
                .invitedSupplierIds(supplierIds)
                .quotationsCount(quoteCount)
                .build();
    }

    private RfqItemDto toItemDto(RfqItem i) {
        return RfqItemDto.builder()
                .id(i.getId())
                .rfqId(i.getRfq().getId())
                .requisitionItemId(i.getRequisitionItem().getId())
                .itemName(i.getRequisitionItem().getName())
                .categoryName(i.getRequisitionItem().getCategory() != null ? i.getRequisitionItem().getCategory().getName() : "")
                .quantity(i.getQuantity())
                .build();
    }

    private QuotationDto toQuotationDto(Quotation q) {
        List<QuotationItemDto> items = (q.getItems() != null)
                ? q.getItems().stream().map(this::toQuotationItemDto).collect(Collectors.toList())
                : List.of();

        QuotationScoreDto scoreDto = null;
        if (q.getScore() != null) {
            scoreDto = QuotationScoreDto.builder()
                    .id(q.getScore().getId())
                    .quotationId(q.getId())
                    .priceScore(q.getScore().getPriceScore())
                    .deliveryScore(q.getScore().getDeliveryScore())
                    .qualityScore(q.getScore().getQualityScore())
                    .totalScore(q.getScore().getTotalScore())
                    .explanation(q.getScore().getExplanation())
                    .createdAt(q.getScore().getCreatedAt())
                    .build();
        }

        return QuotationDto.builder()
                .id(q.getId())
                .rfqId(q.getRfq().getId())
                .rfqNumber(q.getRfq().getRfqNumber())
                .supplierId(q.getSupplier().getId())
                .supplierName(q.getSupplier().getCompanyName())
                .status(q.getStatus())
                .totalAmount(q.getTotalAmount())
                .currency(q.getCurrency())
                .submittedAt(q.getSubmittedAt())
                .items(items)
                .score(scoreDto)
                .build();
    }

    private QuotationItemDto toQuotationItemDto(QuotationItem qi) {
        BigDecimal lineTotal = qi.getUnitPrice().multiply(BigDecimal.valueOf(qi.getRfqItem().getQuantity()));
        return QuotationItemDto.builder()
                .id(qi.getId())
                .quotationId(qi.getQuotation().getId())
                .rfqItemId(qi.getRfqItem().getId())
                .itemName(qi.getRfqItem().getRequisitionItem().getName())
                .quantity(qi.getRfqItem().getQuantity())
                .unitPrice(qi.getUnitPrice())
                .leadTimeDays(qi.getLeadTimeDays())
                .lineTotal(lineTotal)
                .build();
    }
}
