package com.procura.rfq.service;

import com.procura.rfq.domain.Quotation;
import com.procura.rfq.domain.QuotationItem;
import com.procura.rfq.domain.QuotationScore;
import com.procura.rfq.dto.EvaluationWeightsConfig;
import com.procura.rfq.repo.QuotationScoreRepository;
import com.procura.shared.exception.BusinessRuleException;
import com.procura.supplier.domain.Supplier;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
public class QuotationEvaluationService {

    private final QuotationScoreRepository quotationScoreRepository;

    private static final BigDecimal HUNDRED = new BigDecimal("100.00");
    private static final BigDecimal SCALE_FIVE = new BigDecimal("5.00");

    @Transactional
    public List<QuotationScore> evaluateQuotations(List<Quotation> quotations, EvaluationWeightsConfig weights) {
        if (quotations == null || quotations.isEmpty()) {
            return List.of();
        }

        BigDecimal sumWeights = weights.getPriceWeight()
                .add(weights.getDeliveryWeight())
                .add(weights.getQualityWeight());
        if (sumWeights.compareTo(new BigDecimal("1.00")) != 0 &&
            sumWeights.compareTo(new BigDecimal("100.00")) != 0) {
            throw new BusinessRuleException("EVALUATION", "Evaluation weights must total 100% (or 1.00). Current sum: " + sumWeights);
        }

        BigDecimal priceW = weights.getPriceWeight().compareTo(BigDecimal.ONE) > 0
                ? weights.getPriceWeight().divide(HUNDRED, 4, RoundingMode.HALF_UP)
                : weights.getPriceWeight();
        BigDecimal deliveryW = weights.getDeliveryWeight().compareTo(BigDecimal.ONE) > 0
                ? weights.getDeliveryWeight().divide(HUNDRED, 4, RoundingMode.HALF_UP)
                : weights.getDeliveryWeight();
        BigDecimal qualityW = weights.getQualityWeight().compareTo(BigDecimal.ONE) > 0
                ? weights.getQualityWeight().divide(HUNDRED, 4, RoundingMode.HALF_UP)
                : weights.getQualityWeight();

        BigDecimal minPrice = quotations.stream()
                .map(Quotation::getTotalAmount)
                .min(BigDecimal::compareTo)
                .orElse(BigDecimal.ONE);

        int minLeadDays = quotations.stream()
                .mapToInt(this::computeMaxLeadDays)
                .min()
                .orElse(1);
        if (minLeadDays <= 0) minLeadDays = 1;

        List<QuotationScore> scores = new ArrayList<>();

        for (Quotation q : quotations) {
            BigDecimal priceScore;
            if (q.getTotalAmount().compareTo(BigDecimal.ZERO) > 0) {
                priceScore = minPrice.divide(q.getTotalAmount(), 4, RoundingMode.HALF_UP)
                        .multiply(HUNDRED)
                        .setScale(2, RoundingMode.HALF_UP);
            } else {
                priceScore = BigDecimal.ZERO;
            }

            int leadDays = computeMaxLeadDays(q);
            if (leadDays <= 0) leadDays = 1;
            BigDecimal deliveryScore = BigDecimal.valueOf(minLeadDays)
                    .divide(BigDecimal.valueOf(leadDays), 4, RoundingMode.HALF_UP)
                    .multiply(HUNDRED)
                    .setScale(2, RoundingMode.HALF_UP);

            Supplier supplier = q.getSupplier();
            BigDecimal rating = supplier != null && supplier.getRatingAvg() != null
                    ? supplier.getRatingAvg()
                    : new BigDecimal("3.00");
            BigDecimal qualityScore = rating.divide(SCALE_FIVE, 4, RoundingMode.HALF_UP)
                    .multiply(HUNDRED)
                    .setScale(2, RoundingMode.HALF_UP);

            BigDecimal totalScore = priceScore.multiply(priceW)
                    .add(deliveryScore.multiply(deliveryW))
                    .add(qualityScore.multiply(qualityW))
                    .setScale(2, RoundingMode.HALF_UP);

            String explanation = String.format(
                    "Weighted evaluation: Price Score=%.2f (w=%.2f), Delivery Score=%.2f (w=%.2f), Quality Score=%.2f (w=%.2f) -> Total=%.2f",
                    priceScore, priceW, deliveryScore, deliveryW, qualityScore, qualityW, totalScore
            );

            QuotationScore qs = quotationScoreRepository.findByQuotationId(q.getId())
                    .orElseGet(() -> QuotationScore.builder().quotation(q).build());

            qs.setPriceScore(priceScore);
            qs.setDeliveryScore(deliveryScore);
            qs.setQualityScore(qualityScore);
            qs.setTotalScore(totalScore);
            qs.setExplanation(explanation);

            scores.add(quotationScoreRepository.save(qs));
        }

        return scores;
    }

    private int computeMaxLeadDays(Quotation quotation) {
        if (quotation.getItems() == null || quotation.getItems().isEmpty()) {
            return 1;
        }
        return quotation.getItems().stream()
                .mapToInt(QuotationItem::getLeadTimeDays)
                .max()
                .orElse(1);
    }
}
