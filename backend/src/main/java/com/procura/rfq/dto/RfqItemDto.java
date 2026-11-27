package com.procura.rfq.dto;

import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class RfqItemDto {
    private Long id;
    private Long rfqId;
    private Long requisitionItemId;
    private String itemName;
    private String categoryName;
    private Integer quantity;
}
