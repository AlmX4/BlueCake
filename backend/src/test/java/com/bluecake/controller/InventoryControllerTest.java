package com.bluecake.controller;

import com.bluecake.config.SecurityConfig;
import com.bluecake.dto.inventory.FinishedOrderResponseDTO;
import com.bluecake.dto.inventory.FinishedStockResponseDTO;
import com.bluecake.dto.inventory.IngredientMovementRequestDTO;
import com.bluecake.dto.inventory.IngredientMovementResponseDTO;
import com.bluecake.dto.inventory.ProductMovementResponseDTO;
import com.bluecake.enums.IngredientMovementReason;
import com.bluecake.enums.MovementType;
import com.bluecake.enums.ProductMovementReason;
import com.bluecake.enums.UnitOfMeasure;
import com.bluecake.exception.BadRequestException;
import com.bluecake.exception.ConflictException;
import com.bluecake.exception.GlobalExceptionHandler;
import com.bluecake.exception.ResourceNotFoundException;
import com.bluecake.security.CustomUserDetailsService;
import com.bluecake.security.JwtAuthenticationFilter;
import com.bluecake.security.JwtService;
import com.bluecake.security.RestAccessDeniedHandler;
import com.bluecake.security.RestAuthenticationEntryPoint;
import com.bluecake.service.InventoryService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDateTime;
import java.util.List;

import static org.hamcrest.Matchers.nullValue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(InventoryController.class)
@Import({
        SecurityConfig.class,
        JwtAuthenticationFilter.class,
        RestAuthenticationEntryPoint.class,
        RestAccessDeniedHandler.class,
        GlobalExceptionHandler.class
})
class InventoryControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private InventoryService inventoryService;

    @MockitoBean
    private JwtService jwtService;

    @MockitoBean
    private CustomUserDetailsService customUserDetailsService;

    @Test
    void shouldReturn401WhenUnauthenticated() throws Exception {
        mockMvc.perform(post("/api/admin/inventory/ingredient-movements")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(validPayload()))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));
    }

    @Test
    @WithMockUser(roles = "CLIENT")
    void shouldReturn403ForClientRole() throws Exception {
        mockMvc.perform(post("/api/admin/inventory/ingredient-movements")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(validPayload()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void shouldRegisterManualMovementAndReturn201() throws Exception {
        when(inventoryService.registerManualMovement(any(IngredientMovementRequestDTO.class))).thenReturn(
                new IngredientMovementResponseDTO(9L, 1L, "Harina", UnitOfMeasure.GRAM, null,
                        MovementType.IN, IngredientMovementReason.RESTOCK, 250.5,
                        "Compra de harina", LocalDateTime.of(2026, 12, 11, 10, 30))
        );

        mockMvc.perform(post("/api/admin/inventory/ingredient-movements")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(validPayload()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(9))
                .andExpect(jsonPath("$.ingredientId").value(1))
                .andExpect(jsonPath("$.ingredientName").value("Harina"))
                .andExpect(jsonPath("$.unitOfMeasure").value("GRAM"))
                .andExpect(jsonPath("$.orderId").value(nullValue()))
                .andExpect(jsonPath("$.type").value("IN"))
                .andExpect(jsonPath("$.reason").value("RESTOCK"))
                .andExpect(jsonPath("$.quantity").value(250.5))
                .andExpect(jsonPath("$.description").value("Compra de harina"))
                .andExpect(jsonPath("$.createdAt").value("2026-12-11T10:30:00"));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void shouldReturn400WhenPayloadIsInvalid() throws Exception {
        mockMvc.perform(post("/api/admin/inventory/ingredient-movements")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void shouldReturn400WhenIngredientIdIsNotPositive() throws Exception {
        mockMvc.perform(post("/api/admin/inventory/ingredient-movements")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"ingredientId":0,"type":"IN","reason":"RESTOCK",
                                 "quantity":10.0,"description":"Compra"}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void shouldReturn400WhenDescriptionIsBlank() throws Exception {
        mockMvc.perform(post("/api/admin/inventory/ingredient-movements")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"ingredientId":1,"type":"IN","reason":"RESTOCK",
                                 "quantity":10.0,"description":"   "}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void shouldReturn400WhenDescriptionExceeds255Characters() throws Exception {
        String longDescription = "x".repeat(256);

        mockMvc.perform(post("/api/admin/inventory/ingredient-movements")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new IngredientMovementRequestDTO(
                                1L, MovementType.IN, IngredientMovementReason.RESTOCK,
                                10.0, longDescription))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void shouldReturn400WhenServiceRejectsDisallowedCombination() throws Exception {
        when(inventoryService.registerManualMovement(any(IngredientMovementRequestDTO.class)))
                .thenThrow(new BadRequestException("Movement type and reason combination is not allowed"));

        mockMvc.perform(post("/api/admin/inventory/ingredient-movements")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new IngredientMovementRequestDTO(
                                1L, MovementType.IN, IngredientMovementReason.ORDER_CONFIRMATION,
                                5.0, "Pedido"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.message").value("Movement type and reason combination is not allowed"));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void shouldReturn404WhenIngredientDoesNotExist() throws Exception {
        when(inventoryService.registerManualMovement(any(IngredientMovementRequestDTO.class)))
                .thenThrow(new ResourceNotFoundException("Ingredient not found"));

        mockMvc.perform(post("/api/admin/inventory/ingredient-movements")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(validPayload()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.message").value("Ingredient not found"));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void shouldReturn409WhenOutboundMovementExceedsStock() throws Exception {
        when(inventoryService.registerManualMovement(any(IngredientMovementRequestDTO.class)))
                .thenThrow(new ConflictException("Insufficient stock for the requested outbound movement"));

        mockMvc.perform(post("/api/admin/inventory/ingredient-movements")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(validPayload()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.message")
                        .value("Insufficient stock for the requested outbound movement"));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void shouldNotExposeEditOrDeleteEndpointsForMovements() throws Exception {
        mockMvc.perform(put("/api/admin/inventory/ingredient-movements")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(validPayload()))
                .andExpect(status().isMethodNotAllowed());

        mockMvc.perform(delete("/api/admin/inventory/ingredient-movements"))
                .andExpect(status().isMethodNotAllowed());
    }

    @Test
    void shouldPermitAdminInventoryStaticPageAndScript() throws Exception {
        mockMvc.perform(get("/admin/inventory.html"))
                .andExpect(status().isOk());

        mockMvc.perform(get("/js/admin/inventory.js"))
                .andExpect(status().isOk());
    }

    @Test
    void shouldReturn401WhenUnauthenticatedForInventoryQueries() throws Exception {
        for (String path : List.of(
                "/api/admin/inventory/ingredient-movements",
                "/api/admin/inventory/product-movements",
                "/api/admin/inventory/finished-products")) {
            mockMvc.perform(get(path))
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.status").value(401));
        }
    }

    @Test
    @WithMockUser(roles = "CLIENT")
    void shouldReturn403ForClientRoleOnInventoryQueries() throws Exception {
        for (String path : List.of(
                "/api/admin/inventory/ingredient-movements",
                "/api/admin/inventory/product-movements",
                "/api/admin/inventory/finished-products")) {
            mockMvc.perform(get(path))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.status").value(403));
        }
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void shouldReturnEmptyListsForInventoryQueries() throws Exception {
        when(inventoryService.listIngredientMovements()).thenReturn(List.of());
        when(inventoryService.listProductMovements()).thenReturn(List.of());
        when(inventoryService.listFinishedStock()).thenReturn(List.of());

        mockMvc.perform(get("/api/admin/inventory/ingredient-movements"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isEmpty());
        mockMvc.perform(get("/api/admin/inventory/product-movements"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isEmpty());
        mockMvc.perform(get("/api/admin/inventory/finished-products"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isEmpty());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void shouldListIngredientMovements() throws Exception {
        when(inventoryService.listIngredientMovements()).thenReturn(List.of(
                new IngredientMovementResponseDTO(9L, 1L, "Harina", UnitOfMeasure.GRAM, 5L,
                        MovementType.OUT, IngredientMovementReason.ORDER_CONFIRMATION, 250.5,
                        "Order confirmation #5", LocalDateTime.of(2026, 12, 15, 10, 30))));

        mockMvc.perform(get("/api/admin/inventory/ingredient-movements"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(9))
                .andExpect(jsonPath("$[0].ingredientId").value(1))
                .andExpect(jsonPath("$[0].ingredientName").value("Harina"))
                .andExpect(jsonPath("$[0].unitOfMeasure").value("GRAM"))
                .andExpect(jsonPath("$[0].orderId").value(5))
                .andExpect(jsonPath("$[0].type").value("OUT"))
                .andExpect(jsonPath("$[0].reason").value("ORDER_CONFIRMATION"))
                .andExpect(jsonPath("$[0].quantity").value(250.5))
                .andExpect(jsonPath("$[0].description").value("Order confirmation #5"));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void shouldListProductMovements() throws Exception {
        when(inventoryService.listProductMovements()).thenReturn(List.of(
                new ProductMovementResponseDTO(12L, 21L, 5L, 7L, "Torta histórica",
                        "Grande", "Vainilla", MovementType.IN,
                        ProductMovementReason.PRODUCTION_COMPLETED, 3,
                        "Production completed for order #5",
                        LocalDateTime.of(2026, 12, 15, 11, 0))));

        mockMvc.perform(get("/api/admin/inventory/product-movements"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(12))
                .andExpect(jsonPath("$[0].orderItemId").value(21))
                .andExpect(jsonPath("$[0].orderId").value(5))
                .andExpect(jsonPath("$[0].variantId").value(7))
                .andExpect(jsonPath("$[0].productName").value("Torta histórica"))
                .andExpect(jsonPath("$[0].size").value("Grande"))
                .andExpect(jsonPath("$[0].flavor").value("Vainilla"))
                .andExpect(jsonPath("$[0].type").value("IN"))
                .andExpect(jsonPath("$[0].reason").value("PRODUCTION_COMPLETED"))
                .andExpect(jsonPath("$[0].quantity").value(3))
                .andExpect(jsonPath("$[0].description").value("Production completed for order #5"));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void shouldListFinishedProductsWithReadyOrders() throws Exception {
        when(inventoryService.listFinishedStock()).thenReturn(List.of(
                new FinishedStockResponseDTO(7L, "Torta", "Grande", "Vainilla", 4,
                        List.of(new FinishedOrderResponseDTO(5L, 2),
                                new FinishedOrderResponseDTO(6L, 2)))));

        mockMvc.perform(get("/api/admin/inventory/finished-products"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].variantId").value(7))
                .andExpect(jsonPath("$[0].productName").value("Torta"))
                .andExpect(jsonPath("$[0].size").value("Grande"))
                .andExpect(jsonPath("$[0].flavor").value("Vainilla"))
                .andExpect(jsonPath("$[0].finishedStock").value(4))
                .andExpect(jsonPath("$[0].orders[0].orderId").value(5))
                .andExpect(jsonPath("$[0].orders[0].quantity").value(2))
                .andExpect(jsonPath("$[0].orders[1].orderId").value(6))
                .andExpect(jsonPath("$[0].orders[1].quantity").value(2));
    }

    private String validPayload() {
        return """
                {"ingredientId":1,"type":"IN","reason":"RESTOCK",
                 "quantity":250.5,"description":"Compra de harina"}
                """;
    }
}
