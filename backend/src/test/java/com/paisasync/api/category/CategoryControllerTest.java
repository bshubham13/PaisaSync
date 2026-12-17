package com.paisasync.api.category;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.paisasync.api.common.exception.GlobalExceptionHandler;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(controllers = CategoryController.class)
@Import(GlobalExceptionHandler.class)
class CategoryControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private CategoryService categoryService;

    @Test
    void listCategoriesDefaultsIncludeArchivedToFalse() throws Exception {
        UUID id = UUID.randomUUID();
        when(categoryService.listCategories(null, false)).thenReturn(List.of(
                new CategoryResponse(
                        id,
                        "food_dining",
                        "Food & Dining",
                        CategoryType.expense,
                        true,
                        false,
                        "utensils",
                        "bg-accent/10 text-accent",
                        false
                )
        ));

        mockMvc.perform(get("/api/v1/categories"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].name").value("Food & Dining"));

        verify(categoryService).listCategories(null, false);
    }

    @Test
    void listCategoriesSupportsTypeAndIncludeArchivedParams() throws Exception {
        when(categoryService.listCategories(CategoryType.expense, true)).thenReturn(List.of());

        mockMvc.perform(get("/api/v1/categories")
                        .param("type", "expense")
                        .param("includeArchived", "true"))
                .andExpect(status().isOk());

        verify(categoryService).listCategories(CategoryType.expense, true);
    }

    @Test
    void rejectsInvalidTypeQueryParamAndInvalidBody() throws Exception {
        mockMvc.perform(get("/api/v1/categories").param("type", "transfer"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("invalid-parameter"));

        mockMvc.perform(post("/api/v1/categories")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"","type":"expense"}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("validation-failed"))
                .andExpect(jsonPath("$.errors.name").exists());

        mockMvc.perform(patch("/api/v1/categories/{id}", UUID.randomUUID())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":""}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("validation-failed"));
    }

    @Test
    void createCategoryReturns201() throws Exception {
        UUID id = UUID.randomUUID();
        when(categoryService.createCategory(any(CreateCategoryRequest.class))).thenReturn(
                new CategoryResponse(
                        id,
                        null,
                        "Pet Care",
                        CategoryType.expense,
                        false,
                        false,
                        "heart_pulse",
                        "bg-chart-coral/10 text-chart-coral",
                        false
                )
        );

        mockMvc.perform(post("/api/v1/categories")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Pet Care","type":"expense","iconKey":"heart_pulse","accentClass":"bg-chart-coral/10 text-chart-coral"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(id.toString()))
                .andExpect(jsonPath("$.iconKey").value("heart_pulse"));
    }
}
