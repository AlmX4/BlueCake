package com.bluecake.service;

import com.bluecake.dto.report.ReportSummaryResponseDTO;
import com.bluecake.enums.OrderStatus;
import com.bluecake.enums.PaymentStatus;
import com.bluecake.exception.BadRequestException;
import com.bluecake.repository.ReportRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * Service implementing administrative sales summary calculations (MOD-09 / HU-031).
 */
@Service
@Transactional(readOnly = true)
public class ReportService {

    private static final int MIN_SUPPORTED_YEAR = 1000;
    private static final int MAX_SUPPORTED_YEAR = 9999;
    private static final LocalDate MAX_SUPPORTED_DATE = LocalDate.of(9999, 12, 31);

    private final ReportRepository reportRepository;

    public ReportService(ReportRepository reportRepository) {
        this.reportRepository = reportRepository;
    }

    public ReportSummaryResponseDTO getSalesSummary(LocalDate startDate, LocalDate endDate) {
        validateDateFilters(startDate, endDate);

        LocalDateTime startInclusive = startDate != null ? startDate.atStartOfDay() : null;
        LocalDateTime endExclusive = (endDate == null || endDate.equals(MAX_SUPPORTED_DATE))
                ? null
                : endDate.plusDays(1).atStartOfDay();

        BigDecimal rawTotalSales = reportRepository.sumEffectiveSales(
                OrderStatus.DELIVERED,
                PaymentStatus.APPROVED,
                PaymentStatus.REFUNDED,
                startInclusive,
                endExclusive
        );
        BigDecimal totalSales = (rawTotalSales == null ? BigDecimal.ZERO : rawTotalSales)
                .setScale(2, RoundingMode.HALF_UP);
        long totalOrders = reportRepository.countOrders(startInclusive, endExclusive);

        return new ReportSummaryResponseDTO(totalSales, totalOrders);
    }

    private void validateDateFilters(LocalDate startDate, LocalDate endDate) {
        if (startDate != null
                && (startDate.getYear() < MIN_SUPPORTED_YEAR || startDate.getYear() > MAX_SUPPORTED_YEAR)) {
            throw new BadRequestException("startDate must be between 1000-01-01 and 9999-12-31");
        }
        if (endDate != null
                && (endDate.getYear() < MIN_SUPPORTED_YEAR || endDate.getYear() > MAX_SUPPORTED_YEAR)) {
            throw new BadRequestException("endDate must be between 1000-01-01 and 9999-12-31");
        }
        if (startDate != null && endDate != null && startDate.isAfter(endDate)) {
            throw new BadRequestException("startDate must not be after endDate");
        }
    }
}
