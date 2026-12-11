package com.bluecake.controller;

import com.bluecake.config.SecurityConfig;
import com.bluecake.dto.common.ActiveStatusRequestDTO;
import com.bluecake.dto.ingredient.IngredientRequestDTO;
import com.bluecake.dto.ingredient.IngredientResponseDTO;
import com.bluecake.enums.UnitOfMeasure;
import com.bluecake.exception.ConflictException;
import com.bluecake.exception.GlobalExceptionHandler;
import com.bluecake.exception.ResourceNotFoundException;
import com.bluecake.security.CustomUserDetailsService;
import com.bluecake.security.JwtAuthenticationFilter;
import com.bluecake.security.JwtService;
import com.bluecake.security.RestAccessDeniedHandler;
import com.bluecake.security.RestAuthenticationEntryPoint;
import com.bluecake.service.IngredientService;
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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(IngredientController.class)
@Import({
        SecurityConfig.class,
        JwtAuthenticationFilter.class,
        RestAuthenticationEntryPoint.class,
        RestAccessDeniedHandler.class,
        GlobalExceptionHandler.class
})
class IngredientControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private IngredientService ingredientService;

    @MockitoBean
    private JwtService jwtService;

    @MockitoBean
    private CustomUserDetailsService customUserDetailsService;

    @Test
    void shouldReturn401WhenUnauthenticated() throws Exception {
        mockMvc.perform(get("/api/admin/ingredients"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));
    }

    @Test
    @WithMockUser(roles = "CLIENT")
    void shouldReturn403ForClientRole() throws Exception {
        mockMvc.perform(get("/api/admin/ingredients"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void shouldListIngredientsForAdmin() throws Exception {
        when(ingredientService.getAll()).thenReturn(List.of(
                new IngredientResponseDTO(1L, "Harina de trigo", UnitOfMeasure.GRAM, 5000.0, true)
        ));

        mockMvc.perform(get("/api/admin/ingredients"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(1))
                .andExpect(jsonPath("$[0].name").value("Harina de trigo"))
                .andExpect(jsonPath("$[0].unitOfMeasure").value("GRAM"))
                .andExpect(jsonPath("$[0].stock").value(5000.0))
                .andExpect(jsonPath("$[0].active").value(true));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void shouldReturn404WhenIngredientNotFound() throws Exception {
        when(ingredientService.getById(999L)).thenThrow(new ResourceNotFoundException("Ingredient not found"));

        mockMvc.perform(get("/api/admin/ingredients/999"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.message").value("Ingredient not found"));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void shouldReturn400WhenIdIsNotPositive() throws Exception {
        mockMvc.perform(get("/api/admin/ingredients/0"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void shouldCreateIngredientWithZeroStock() throws Exception {
        IngredientRequestDTO request = new IngredientRequestDTO("Vainilla", UnitOfMeasure.MILLILITER);
        when(ingredientService.create(any(IngredientRequestDTO.class))).thenReturn(
                new IngredientResponseDTO(5L, "Vainilla", UnitOfMeasure.MILLILITER, 0.0, true)
        );

        mockMvc.perform(post("/api/admin/ingredients")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(5))
                .andExpect(jsonPath("$.stock").value(0.0))
                .andExpect(jsonPath("$.active").value(true));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void shouldReturn400WhenCreatePayloadIsInvalid() throws Exception {
        mockMvc.perform(post("/api/admin/ingredients")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"\",\"unitOfMeasure\":null}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void shouldReturn409WhenCreateNameDuplicatesExisting() throws Exception {
        IngredientRequestDTO request = new IngredientRequestDTO("Harina", UnitOfMeasure.GRAM);
        when(ingredientService.create(any(IngredientRequestDTO.class)))
                .thenThrow(new ConflictException("Ingredient name already exists"));

        mockMvc.perform(post("/api/admin/ingredients")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void shouldUpdateIngredientAndReturn200() throws Exception {
        IngredientRequestDTO request = new IngredientRequestDTO("Azúcar pulverizada", UnitOfMeasure.GRAM);
        when(ingredientService.update(eq(2L), any(IngredientRequestDTO.class))).thenReturn(
                new IngredientResponseDTO(2L, "Azúcar pulverizada", UnitOfMeasure.GRAM, 1500.0, true)
        );

        mockMvc.perform(put("/api/admin/ingredients/2")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Azúcar pulverizada"))
                .andExpect(jsonPath("$.stock").value(1500.0));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void shouldUpdateIngredientStatus() throws Exception {
        when(ingredientService.updateStatus(eq(2L), any(ActiveStatusRequestDTO.class))).thenReturn(
                new IngredientResponseDTO(2L, "Azúcar", UnitOfMeasure.GRAM, 1500.0, false)
        );

        mockMvc.perform(patch("/api/admin/ingredients/2/status")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"active\":false}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(false));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void shouldReturn400WhenStatusActiveIsNull() throws Exception {
        mockMvc.perform(patch("/api/admin/ingredients/2/status")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));
    }

    @Test
    void shouldPermitAdminIngredientsStaticPageAndScript() throws Exception {
        mockMvc.perform(get("/admin/ingredients.html"))
                .andExpect(status().isOk());

        mockMvc.perform(get("/js/admin/ingredients.js"))
                .andExpect(status().isOk());
    }
}
