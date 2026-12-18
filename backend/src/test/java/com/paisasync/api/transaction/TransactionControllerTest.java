package com.paisasync.api.transaction;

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
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(controllers = TransactionController.class)
@Import(GlobalExceptionHandler.class)
class TransactionControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private TransactionService transactionService;

    @Test
    void listAndCrudEndpointsReturnExpectedResponses() throws Exception {
        UUID txId = UUID.randomUUID();
        UUID catId = UUID.randomUUID();
        UUID accId = UUID.randomUUID();

        TransactionResponse tx = new TransactionResponse(
                txId,
                TransactionClassification.EXPENSE,
                LegacyTransactionType.debit,
                48_600L,
                "Zomato",
                LocalDate.of(2026, 12, 18),
                catId,
                accId,
                null,
                null,
                null,
                Instant.parse("2026-12-18T00:00:00Z"),
                Instant.parse("2026-12-18T00:00:00Z")
        );
        when(transactionService.listTransactions(
                TransactionClassification.EXPENSE, accId, null, LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 31),
                "zomato", 0, 20, "txDate,desc"
        )).thenReturn(new PagedTransactionResponse(List.of(tx), 0, 20, 1L, 1, false, false));
        when(transactionService.createTransaction(any(TransactionRequest.class))).thenReturn(tx);
        when(transactionService.updateTransaction(eq(txId), any(TransactionRequest.class))).thenReturn(tx);
        doNothing().when(transactionService).deleteTransaction(txId);

        mockMvc.perform(get("/api/v1/transactions")
                        .param("classification", "EXPENSE")
                        .param("accountId", accId.toString())
                        .param("fromDate", "2026-12-01")
                        .param("toDate", "2026-12-31")
                        .param("q", "zomato"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].merchant").value("Zomato"))
                .andExpect(jsonPath("$.totalElements").value(1));

        verify(transactionService).listTransactions(
                TransactionClassification.EXPENSE, accId, null, LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 31),
                "zomato", 0, 20, "txDate,desc"
        );

        mockMvc.perform(post("/api/v1/transactions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"classification":"EXPENSE","amountPaise":48600,"merchant":"Zomato","txDate":"2026-12-18","categoryId":"%s","accountId":"%s"}
                                """.formatted(catId, accId)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(txId.toString()));

        mockMvc.perform(put("/api/v1/transactions/{id}", txId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"classification":"EXPENSE","amountPaise":48600,"merchant":"Zomato","txDate":"2026-12-18","categoryId":"%s","accountId":"%s"}
                                """.formatted(catId, accId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(txId.toString()));

        mockMvc.perform(delete("/api/v1/transactions/{id}", txId))
                .andExpect(status().isNoContent());
    }

    @Test
    void rejectsMalformedParamsAndValidationErrorsWith400ProblemDetail() throws Exception {
        mockMvc.perform(post("/api/v1/transactions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"classification":"EXPENSE","amountPaise":0}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("validation-failed"))
                .andExpect(jsonPath("$.errors.amountPaise").exists())
                .andExpect(jsonPath("$.errors.txDate").exists());

        mockMvc.perform(get("/api/v1/transactions/not-a-uuid"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("invalid-parameter"));

        mockMvc.perform(get("/api/v1/transactions").param("classification", "INVALID"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("invalid-parameter"));
    }
}
