package com.bluecake.controller;

import com.bluecake.dto.address.AddressRequestDTO;
import com.bluecake.dto.address.AddressResponseDTO;
import com.bluecake.dto.common.ErrorResponseDTO;
import com.bluecake.service.AddressService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api")
@Tag(name = "Addresses", description = "Client delivery address management endpoints")
public class AddressController {

    private final AddressService addressService;

    public AddressController(AddressService addressService) {
        this.addressService = addressService;
    }

    @GetMapping("/addresses")
    @Operation(summary = "List authenticated client delivery addresses")
    @ApiResponse(responseCode = "200", description = "Addresses listed")
    @ApiResponse(responseCode = "401", description = "Authentication required",
            content = @Content(schema = @Schema(implementation = ErrorResponseDTO.class)))
    @ApiResponse(responseCode = "403", description = "CLIENT role required",
            content = @Content(schema = @Schema(implementation = ErrorResponseDTO.class)))
    public List<AddressResponseDTO> listMyAddresses() {
        return addressService.listMyAddresses();
    }

    @GetMapping("/addresses/{id}")
    @Operation(summary = "Get a client delivery address by ID")
    @ApiResponse(responseCode = "200", description = "Address found")
    @ApiResponse(responseCode = "400", description = "Invalid address ID",
            content = @Content(schema = @Schema(implementation = ErrorResponseDTO.class)))
    @ApiResponse(responseCode = "401", description = "Authentication required",
            content = @Content(schema = @Schema(implementation = ErrorResponseDTO.class)))
    @ApiResponse(responseCode = "403", description = "Access denied",
            content = @Content(schema = @Schema(implementation = ErrorResponseDTO.class)))
    @ApiResponse(responseCode = "404", description = "Address not found",
            content = @Content(schema = @Schema(implementation = ErrorResponseDTO.class)))
    public AddressResponseDTO getMyAddress(@PathVariable @Positive Long id) {
        return addressService.getMyAddress(id);
    }

    @PostMapping("/addresses")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Create a client delivery address in Cúcuta")
    @ApiResponse(responseCode = "201", description = "Address created")
    @ApiResponse(responseCode = "400", description = "Invalid address data",
            content = @Content(schema = @Schema(implementation = ErrorResponseDTO.class)))
    @ApiResponse(responseCode = "401", description = "Authentication required",
            content = @Content(schema = @Schema(implementation = ErrorResponseDTO.class)))
    @ApiResponse(responseCode = "403", description = "CLIENT role required",
            content = @Content(schema = @Schema(implementation = ErrorResponseDTO.class)))
    @ApiResponse(responseCode = "404", description = "Authenticated user not found",
            content = @Content(schema = @Schema(implementation = ErrorResponseDTO.class)))
    public AddressResponseDTO createAddress(@Valid @RequestBody AddressRequestDTO request) {
        return addressService.createAddress(request);
    }

    @PutMapping("/addresses/{id}")
    @Operation(summary = "Update a client delivery address")
    @ApiResponse(responseCode = "200", description = "Address updated")
    @ApiResponse(responseCode = "400", description = "Invalid address ID or data",
            content = @Content(schema = @Schema(implementation = ErrorResponseDTO.class)))
    @ApiResponse(responseCode = "401", description = "Authentication required",
            content = @Content(schema = @Schema(implementation = ErrorResponseDTO.class)))
    @ApiResponse(responseCode = "403", description = "Access denied",
            content = @Content(schema = @Schema(implementation = ErrorResponseDTO.class)))
    @ApiResponse(responseCode = "404", description = "Address not found",
            content = @Content(schema = @Schema(implementation = ErrorResponseDTO.class)))
    public AddressResponseDTO updateAddress(@PathVariable @Positive Long id,
                                            @Valid @RequestBody AddressRequestDTO request) {
        return addressService.updateAddress(id, request);
    }

    @DeleteMapping("/addresses/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Delete a client delivery address")
    @ApiResponse(responseCode = "204", description = "Address deleted", content = @Content)
    @ApiResponse(responseCode = "400", description = "Invalid address ID",
            content = @Content(schema = @Schema(implementation = ErrorResponseDTO.class)))
    @ApiResponse(responseCode = "401", description = "Authentication required",
            content = @Content(schema = @Schema(implementation = ErrorResponseDTO.class)))
    @ApiResponse(responseCode = "403", description = "Access denied",
            content = @Content(schema = @Schema(implementation = ErrorResponseDTO.class)))
    @ApiResponse(responseCode = "404", description = "Address not found",
            content = @Content(schema = @Schema(implementation = ErrorResponseDTO.class)))
    public void deleteAddress(@PathVariable @Positive Long id) {
        addressService.deleteAddress(id);
    }
}
