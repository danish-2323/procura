package com.procura.rfq.dto;

import com.procura.rfq.domain.QuotationStatus;
import lombok.Builder;
import lombok.Data;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

@Data
@Builder
public class QuotationDto {
    private Long id;
    private Long rfqId;
    private String rfqNumber;
    private Long supplierId;
    private String supplierName;
    private QuotationStatus status;
    private BigDecimal totalAmount;
    private String currency;
    private Instant submittedAt;
    private List<QuotationItemDto> items;
    private QuotationScoreDto score;
}
