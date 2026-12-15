package com.bluecake.dto.report;

/**
 * Response DTO for administrative top-selling products report (MOD-09 / HU-032).
 */
public record TopProductResponseDTO(
        Long productId,
        String productName,
        Long unitsSold
) {
}
