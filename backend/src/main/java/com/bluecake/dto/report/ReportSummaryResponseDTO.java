package com.bluecake.dto.report;

import java.math.BigDecimal;

/**
 * Response DTO for administrative sales summary indicators (MOD-09 / HU-031).
 */
public record ReportSummaryResponseDTO(
        BigDecimal totalSales,
        Long totalOrders
) {
}
