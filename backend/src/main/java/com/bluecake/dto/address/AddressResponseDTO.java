package com.bluecake.dto.address;

public record AddressResponseDTO(
        Long id,
        String streetAddress,
        String neighborhood,
        String city,
        String reference
) {
}
