package spending.tracker.backend.controller;

import lombok.SneakyThrows;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import spending.tracker.backend.base.BaseSpringBootTest;
import spending.tracker.backend.util.TestDataUtils;

import java.math.BigDecimal;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

public class SpendingControllerTest extends BaseSpringBootTest {

    @Autowired
    private TestDataUtils testDataUtils;

    @Test
    @SneakyThrows
    @DisplayName("должен вернуть все траты пользователя")
    public void testGetAllSpending() {
        mockMvc.perform(get("/api/v1/spending")
                        .header(X_USER_EMAIL_HEADER, "test@example.com"))
                .andExpect(status().isOk());
    }

    @Test
    @SneakyThrows
    @DisplayName("должен создать трату с валидным email пользователя")
    public void testCreateSpending_withUserEmail() {
        var user = testDataUtils.createUser("spending-test@example.com");
        var category = testDataUtils.createCategory(user, "Food");
        Long categoryId = category.getId();

        String spendingJson = "{\"amount\":1500.50,\"categoryId\":" + categoryId + ",\"description\":\"Dinner at the restaurant\"}";
        mockMvc.perform(post("/api/v1/spending")
                        .header(X_USER_EMAIL_HEADER, "spending-test@example.com")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(spendingJson))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.userEmail").value("spending-test@example.com"))
                .andExpect(jsonPath("$.amount").value(1500.50))
                .andExpect(jsonPath("$.categoryName").value("Food"));
    }

    @Test
    @SneakyThrows
    @DisplayName("должен вернуть существующую трату при повторном POST с тем же clientId")
    public void testCreateSpending_withSameClientId_isIdempotent() {
        var user = testDataUtils.createUser("spending-idempotent@example.com");
        var category = testDataUtils.createCategory(user, "Food");
        Long categoryId = category.getId();

        String spendingJson = "{\"amount\":150.50,\"categoryId\":" + categoryId
                + ",\"description\":\"Offline\",\"date\":\"2025-02-03\",\"clientId\":\"client-uuid-1\"}";

        mockMvc.perform(post("/api/v1/spending")
                        .header(X_USER_EMAIL_HEADER, "spending-idempotent@example.com")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(spendingJson))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.clientId").value("client-uuid-1"))
                .andExpect(jsonPath("$.date").value("2025-02-03"));

        Long firstId = testDataUtils.findSpendingIdByClientId(user.getId(), "client-uuid-1");

        mockMvc.perform(post("/api/v1/spending")
                        .header(X_USER_EMAIL_HEADER, "spending-idempotent@example.com")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(spendingJson))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(firstId));

        mockMvc.perform(get("/api/v1/spending")
                        .header(X_USER_EMAIL_HEADER, "spending-idempotent@example.com"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1));
    }

    @Test
    @SneakyThrows
    @DisplayName("должен вернуть 400 при clientId длиннее 64 символов")
    public void testCreateSpending_clientIdTooLong_validationError() {
        var user = testDataUtils.createUser("spending-long-client@example.com");
        var category = testDataUtils.createCategory(user, "Food");
        String clientId = "a".repeat(65);

        String spendingJson = "{\"amount\":10.00,\"categoryId\":" + category.getId()
                + ",\"clientId\":\"" + clientId + "\"}";
        mockMvc.perform(post("/api/v1/spending")
                        .header(X_USER_EMAIL_HEADER, "spending-long-client@example.com")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(spendingJson))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.validationErrors.clientId").exists());
    }

    @Test
    @SneakyThrows
    @DisplayName("должен вернуть структурированный код CATEGORY_NOT_FOUND при создании траты с несуществующей категорией")
    public void testCreateSpending_categoryNotFound_structuredCode() {
        testDataUtils.createUser("spending-no-category@example.com");
        String spendingJson = "{\"amount\":10.00,\"categoryId\":999999}";
        mockMvc.perform(post("/api/v1/spending")
                        .header(X_USER_EMAIL_HEADER, "spending-no-category@example.com")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(spendingJson))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("CATEGORY_NOT_FOUND"));
    }

    @Test
    @SneakyThrows
    @DisplayName("должен вернуть RESOURCE_NOT_FOUND при создании траты с несуществующей подкатегорией")
    public void testCreateSpending_subCategoryNotFound_genericCode() {
        var user = testDataUtils.createUser("spending-no-subcategory@example.com");
        var category = testDataUtils.createCategory(user, "Food");
        String spendingJson = "{\"amount\":10.00,\"categoryId\":" + category.getId()
                + ",\"subcategoryId\":999999}";
        mockMvc.perform(post("/api/v1/spending")
                        .header(X_USER_EMAIL_HEADER, "spending-no-subcategory@example.com")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(spendingJson))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("RESOURCE_NOT_FOUND"));
    }

    @Test
    @SneakyThrows
    @DisplayName("должен обновить трату пользователя")
    public void testUpdateSpending() {
        var user = testDataUtils.createUser("update-test@example.com");
        var category = testDataUtils.createCategory(user, "Food");
        var newCategory = testDataUtils.createCategory(user, "Transport");
        var spending = testDataUtils.createSpending(user, category, new BigDecimal("100.00"), "Initial");
        Long spendingId = spending.getId();

        String updateJson = "{\"amount\":200.00,\"categoryId\":" + newCategory.getId() + ",\"date\":\"2024-01-15\",\"description\":\"Updated\"}";
        mockMvc.perform(put("/api/v1/spending/" + spendingId)
                        .header(X_USER_EMAIL_HEADER, "update-test@example.com")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(updateJson))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.amount").value(200.00))
                .andExpect(jsonPath("$.categoryName").value("Transport"))
                .andExpect(jsonPath("$.description").value("Updated"))
                .andExpect(jsonPath("$.date").value("2024-01-15"))
                .andExpect(jsonPath("$.userEmail").value("update-test@example.com"));
    }

    @Test
    @SneakyThrows
    @DisplayName("должен обновить трату с подкатегорией")
    public void testUpdateSpending_withSubCategory() {
        var user = testDataUtils.createUser("update-subcategory@example.com");
        var category = testDataUtils.createCategory(user, "Я");
        var subCategory = testDataUtils.createSubCategory(user, category, "Уход");
        var spending = testDataUtils.createSpending(user, category, new BigDecimal("100.00"), "Initial");
        Long spendingId = spending.getId();

        String updateJson = "{\"amount\":1800.00,\"categoryId\":" + category.getId()
                + ",\"subcategoryId\":" + subCategory.getId()
                + ",\"date\":\"2026-11-18\",\"description\":\"Сыворотка\"}";
        mockMvc.perform(put("/api/v1/spending/" + spendingId)
                        .header(X_USER_EMAIL_HEADER, "update-subcategory@example.com")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(updateJson))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.amount").value(1800.00))
                .andExpect(jsonPath("$.subcategoryName").value("Уход"));
    }

    @Test
    @SneakyThrows
    @DisplayName("должен вернуть 404 при попытке обновить чужую трату")
    public void testUpdateSpending_anotherUser_notFound() {
        var owner = testDataUtils.createUser("spending-owner@example.com");
        var category = testDataUtils.createCategory(owner, "Food");
        var spending = testDataUtils.createSpending(owner, category, new BigDecimal("100.00"), "Initial");

        String updateJson = "{\"amount\":200.00,\"categoryId\":" + category.getId() + "}";
        mockMvc.perform(put("/api/v1/spending/" + spending.getId())
                        .header(X_USER_EMAIL_HEADER, "intruder@example.com")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(updateJson))
                .andExpect(status().isNotFound());
    }

    @Test
    @SneakyThrows
    @DisplayName("должен вернуть 404 Not Found при удалении несуществующей траты")
    public void testDeleteSpending_notFound() {
        mockMvc.perform(delete("/api/v1/spending/999")
                        .header(X_USER_EMAIL_HEADER, "test@example.com"))
                .andExpect(status().isNotFound());
    }
}