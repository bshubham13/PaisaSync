package com.paisasync.api.budget;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.paisasync.api.common.exception.GlobalExceptionHandler;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(controllers = BudgetController.class)
@Import(GlobalExceptionHandler.class)
class BudgetControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private BudgetService budgetService;

    @Test
    void crudEndpointsReturnExpectedPayloads() throws Exception {
        UUID budgetId = UUID.randomUUID();
        UUID catId = UUID.randomUUID();
        BudgetProgressResponse progress = new BudgetProgressResponse(
                budgetId,
                "2026-12",
                catId,
                100_000L,
                80_000L,
                20_000L,
                80.0,
                BudgetStatus.warning,
                2L,
                Instant.parse("2026-12-01T00:00:00Z"),
                Instant.parse("2026-12-01T00:00:00Z")
        );
        BudgetSummaryResponse summary = new BudgetSummaryResponse(100_000L, 80_000L, 20_000L, 80.0, 1, 0);

        when(budgetService.listBudgets("2026-12")).thenReturn(new BudgetListResponse(List.of(progress), summary));
        when(budgetService.getBudget(budgetId)).thenReturn(progress);
        when(budgetService.createBudget(any(BudgetRequest.class))).thenReturn(progress);
        when(budgetService.updateBudget(eq(budgetId), any(BudgetRequest.class))).thenReturn(progress);
        doNothing().when(budgetService).deleteBudget(budgetId);

        mockMvc.perform(get("/api/v1/budgets").param("month", "2026-12"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].status").value("warning"))
                .andExpect(jsonPath("$.summary.warningCount").value(1));

        verify(budgetService).listBudgets("2026-12");

        mockMvc.perform(post("/api/v1/budgets")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"month":"2026-12","categoryId":"%s","limitPaise":100000}
                                """.formatted(catId)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(budgetId.toString()));

        mockMvc.perform(put("/api/v1/budgets/{id}", budgetId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"month":"2026-12","categoryId":"%s","limitPaise":100000}
                                """.formatted(catId)))
                .andExpect(status().isOk());

        mockMvc.perform(delete("/api/v1/budgets/{id}", budgetId))
                .andExpect(status().isNoContent());
    }

    @Test
    void rejectsInvalidPayloadsAndMalformedIdsWith400() throws Exception {
        mockMvc.perform(post("/api/v1/budgets")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"month":"2026-13","limitPaise":0}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("validation-failed"))
                .andExpect(jsonPath("$.errors.month").exists())
                .andExpect(jsonPath("$.errors.categoryId").exists())
                .andExpect(jsonPath("$.errors.limitPaise").exists());

        mockMvc.perform(get("/api/v1/budgets/not-a-uuid"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("invalid-parameter"));
    }
}
