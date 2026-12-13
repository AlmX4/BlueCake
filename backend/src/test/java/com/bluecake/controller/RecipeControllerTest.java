package com.bluecake.controller;

import com.bluecake.config.SecurityConfig;
import com.bluecake.dto.recipe.RecipeDetailRequestDTO;
import com.bluecake.dto.recipe.RecipeDetailResponseDTO;
import com.bluecake.dto.recipe.RecipeQuantityRequestDTO;
import com.bluecake.dto.recipe.RecipeResponseDTO;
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
import com.bluecake.service.RecipeService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(RecipeController.class)
@Import({
        SecurityConfig.class,
        JwtAuthenticationFilter.class,
        RestAuthenticationEntryPoint.class,
        RestAccessDeniedHandler.class,
        GlobalExceptionHandler.class
})
class RecipeControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private RecipeService recipeService;

    @MockitoBean
    private JwtService jwtService;

    @MockitoBean
    private CustomUserDetailsService customUserDetailsService;

    @Test
    void shouldReturn401WhenUnauthenticated() throws Exception {
        mockMvc.perform(get("/api/admin/variants/1/recipe"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));
    }

    @Test
    @WithMockUser(roles = "CLIENT")
    void shouldReturn403ForClientRole() throws Exception {
        mockMvc.perform(get("/api/admin/variants/1/recipe"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void shouldReturnRecipeForAdmin() throws Exception {
        when(recipeService.getByVariant(1L)).thenReturn(new RecipeResponseDTO(
                1L,
                List.of(new RecipeDetailResponseDTO(10L, 2L, "Harina", UnitOfMeasure.GRAM, 125.5))
        ));

        mockMvc.perform(get("/api/admin/variants/1/recipe"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.variantId").value(1))
                .andExpect(jsonPath("$.ingredients[0].id").value(10))
                .andExpect(jsonPath("$.ingredients[0].ingredientId").value(2))
                .andExpect(jsonPath("$.ingredients[0].ingredientName").value("Harina"))
                .andExpect(jsonPath("$.ingredients[0].unitOfMeasure").value("GRAM"))
                .andExpect(jsonPath("$.ingredients[0].quantity").value(125.5));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void shouldReturnEmptyRecipeWith200() throws Exception {
        when(recipeService.getByVariant(1L)).thenReturn(new RecipeResponseDTO(1L, List.of()));

        mockMvc.perform(get("/api/admin/variants/1/recipe"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.variantId").value(1))
                .andExpect(jsonPath("$.ingredients").isEmpty());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void shouldReturn400WhenVariantIdIsNotPositive() throws Exception {
        mockMvc.perform(get("/api/admin/variants/0/recipe"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void shouldAddIngredientAndReturn201() throws Exception {
        RecipeDetailRequestDTO request = new RecipeDetailRequestDTO(2L, 125.5);
        when(recipeService.addIngredient(eq(1L), any(RecipeDetailRequestDTO.class))).thenReturn(
                new RecipeDetailResponseDTO(10L, 2L, "Harina", UnitOfMeasure.GRAM, 125.5)
        );

        mockMvc.perform(post("/api/admin/variants/1/recipe")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(10))
                .andExpect(jsonPath("$.ingredientId").value(2))
                .andExpect(jsonPath("$.ingredientName").value("Harina"))
                .andExpect(jsonPath("$.quantity").value(125.5));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void shouldReturn400WhenAddPayloadIsInvalid() throws Exception {
        mockMvc.perform(post("/api/admin/variants/1/recipe")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void shouldReturn400WhenServiceRejectsFractionalUnitQuantity() throws Exception {
        when(recipeService.addIngredient(eq(1L), any(RecipeDetailRequestDTO.class)))
                .thenThrow(new BadRequestException(
                        "Quantity must be a whole number for ingredients measured in units"));

        mockMvc.perform(post("/api/admin/variants/1/recipe")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"ingredientId\":2,\"quantity\":2.5}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void shouldReturn404WhenVariantDoesNotExist() throws Exception {
        when(recipeService.getByVariant(99L))
                .thenThrow(new ResourceNotFoundException("Variant not found"));

        mockMvc.perform(get("/api/admin/variants/99/recipe"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.message").value("Variant not found"));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void shouldReturn409WhenIngredientIsDuplicated() throws Exception {
        when(recipeService.addIngredient(eq(1L), any(RecipeDetailRequestDTO.class)))
                .thenThrow(new ConflictException("Ingredient already exists in the recipe"));

        mockMvc.perform(post("/api/admin/variants/1/recipe")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"ingredientId\":2,\"quantity\":125.5}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void shouldUpdateRecipeDetailQuantityAndReturn200() throws Exception {
        RecipeQuantityRequestDTO request = new RecipeQuantityRequestDTO(250.75);
        when(recipeService.updateQuantity(eq(10L), any(RecipeQuantityRequestDTO.class))).thenReturn(
                new RecipeDetailResponseDTO(10L, 2L, "Harina", UnitOfMeasure.GRAM, 250.75)
        );

        mockMvc.perform(put("/api/admin/recipe-details/10")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.quantity").value(250.75));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void shouldReturn400WhenQuantityIsMissingOnUpdate() throws Exception {
        mockMvc.perform(put("/api/admin/recipe-details/10")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void shouldReturn404WhenRecipeDetailDoesNotExistOnUpdate() throws Exception {
        when(recipeService.updateQuantity(eq(99L), any(RecipeQuantityRequestDTO.class)))
                .thenThrow(new ResourceNotFoundException("Recipe detail not found"));

        mockMvc.perform(put("/api/admin/recipe-details/99")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"quantity\":10.0}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void shouldDeleteRecipeDetailAndReturn204() throws Exception {
        mockMvc.perform(delete("/api/admin/recipe-details/10"))
                .andExpect(status().isNoContent());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void shouldReturn404WhenDeletingMissingRecipeDetail() throws Exception {
        org.mockito.Mockito.doThrow(new ResourceNotFoundException("Recipe detail not found"))
                .when(recipeService).remove(99L);

        mockMvc.perform(delete("/api/admin/recipe-details/99"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
    }

    @Test
    void shouldPermitAdminRecipeStaticPageAndScript() throws Exception {
        mockMvc.perform(get("/admin/recipe.html"))
                .andExpect(status().isOk());

        mockMvc.perform(get("/js/admin/recipe.js"))
                .andExpect(status().isOk());
    }
}
