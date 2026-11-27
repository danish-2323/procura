package com.procura.rfq.dto;

import lombok.Builder;
import lombok.Data;

import java.math.BigDecimal;

@Data
@Builder
public class QuotationItemDto {
    private Long id;
    private Long quotationId;
    private Long rfqItemId;
    private String itemName;
    private Integer quantity;
    private BigDecimal unitPrice;
    private Integer leadTimeDays;
    private BigDecimal lineTotal;
}
