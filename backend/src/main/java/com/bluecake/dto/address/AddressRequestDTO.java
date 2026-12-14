package com.bluecake.dto.address;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record AddressRequestDTO(
        @NotBlank(message = "Street address is required")
        @Size(max = 200, message = "Street address must not exceed 200 characters")
        String streetAddress,
        @NotBlank(message = "Neighborhood is required")
        @Size(max = 100, message = "Neighborhood must not exceed 100 characters")
        String neighborhood,
        @Size(max = 255, message = "Reference must not exceed 255 characters")
        String reference
) {
}
