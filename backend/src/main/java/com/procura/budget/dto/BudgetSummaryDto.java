package com.procura.budget.dto;

import java.math.BigDecimal;

public record BudgetSummaryDto(
    Long departmentId,
    String departmentName,
    BigDecimal allocated,
    BigDecimal reserved,
    BigDecimal committed,
    BigDecimal spent,
    BigDecimal available,
    String currency
) {}
