package com.procura.rfq.dto;

import com.procura.rfq.domain.RfqStatus;
import lombok.Builder;
import lombok.Data;

import java.time.Instant;
import java.util.List;

@Data
@Builder
public class RfqDto {
    private Long id;
    private String rfqNumber;
    private Long requisitionId;
    private String requisitionNumber;
    private RfqStatus status;
    private Instant deadline;
    private Long version;
    private Instant createdAt;
    private Instant updatedAt;
    private List<RfqItemDto> items;
    private List<Long> invitedSupplierIds;
    private Integer quotationsCount;
}
