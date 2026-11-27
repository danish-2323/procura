package com.procura.rfq.dto;

import lombok.Builder;
import lombok.Data;

import java.math.BigDecimal;
import java.time.Instant;

@Data
@Builder
public class QuotationScoreDto {
    private Long id;
    private Long quotationId;
    private BigDecimal priceScore;
    private BigDecimal deliveryScore;
    private BigDecimal qualityScore;
    private BigDecimal totalScore;
    private String explanation;
    private Instant createdAt;
}
