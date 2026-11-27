package com.procura.budget.api;

import com.procura.budget.dto.BudgetSummaryDto;
import com.procura.budget.service.BudgetService;
import com.procura.shared.response.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/departments/{id}/budget")
@RequiredArgsConstructor
@Tag(name = "Department Budget", description = "Endpoints for fiscal budget calculations and ledger status")
public class BudgetController {

    private final BudgetService budgetService;

    @GetMapping("/summary")
    @Operation(summary = "Get departmental budget summary including allocated, reserved, committed, spent and available")
    public ResponseEntity<ApiResponse<BudgetSummaryDto>> getBudgetSummary(@PathVariable Long id) {
        BudgetSummaryDto summary = budgetService.getDepartmentBudgetSummary(id);
        return ResponseEntity.ok(ApiResponse.ok(summary));
    }
}
