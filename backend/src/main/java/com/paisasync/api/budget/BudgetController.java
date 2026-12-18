package com.paisasync.api.budget;

import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** REST controller for managing monthly expense category budgets. */
@RestController
@RequestMapping("/api/v1/budgets")
public class BudgetController {

    private final BudgetService budgetService;

    public BudgetController(BudgetService budgetService) {
        this.budgetService = budgetService;
    }

    @GetMapping
    public BudgetListResponse listBudgets(@RequestParam(required = false) String month) {
        return budgetService.listBudgets(month);
    }

    @GetMapping("/{id}")
    public BudgetProgressResponse getBudget(@PathVariable UUID id) {
        return budgetService.getBudget(id);
    }

    @PostMapping
    public ResponseEntity<BudgetProgressResponse> createBudget(@Valid @RequestBody BudgetRequest request) {
        BudgetProgressResponse created = budgetService.createBudget(request);
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @PutMapping("/{id}")
    public BudgetProgressResponse updateBudget(
            @PathVariable UUID id,
            @Valid @RequestBody BudgetRequest request
    ) {
        return budgetService.updateBudget(id, request);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteBudget(@PathVariable UUID id) {
        budgetService.deleteBudget(id);
    }
}
