package com.bluecake.service;

import com.bluecake.dto.report.ReportSummaryResponseDTO;
import com.bluecake.dto.report.TopProductResponseDTO;
import com.bluecake.enums.OrderStatus;
import com.bluecake.enums.PaymentStatus;
import com.bluecake.exception.BadRequestException;
import com.bluecake.repository.ReportRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Service implementing administrative sales reports (MOD-09 / HU-031, HU-032).
 */
@Service
@Transactional(readOnly = true)
public class ReportService {

    private static final int MIN_SUPPORTED_YEAR = 1000;
    private static final int MAX_SUPPORTED_YEAR = 9999;
    private static final LocalDate MAX_SUPPORTED_DATE = LocalDate.of(9999, 12, 31);
    private static final int MAX_TOP_PRODUCTS = 5;

    private final ReportRepository reportRepository;

    public ReportService(ReportRepository reportRepository) {
        this.reportRepository = reportRepository;
    }

    public ReportSummaryResponseDTO getSalesSummary(LocalDate startDate, LocalDate endDate) {
        DateRange range = resolveDateRange(startDate, endDate);

        BigDecimal rawTotalSales = reportRepository.sumEffectiveSales(
                OrderStatus.DELIVERED,
                PaymentStatus.APPROVED,
                PaymentStatus.REFUNDED,
                range.startInclusive(),
                range.endExclusive()
        );
        BigDecimal totalSales = (rawTotalSales == null ? BigDecimal.ZERO : rawTotalSales)
                .setScale(2, RoundingMode.HALF_UP);
        long totalOrders = reportRepository.countOrders(range.startInclusive(), range.endExclusive());

        return new ReportSummaryResponseDTO(totalSales, totalOrders);
    }

    public List<TopProductResponseDTO> getTopProducts(LocalDate startDate, LocalDate endDate) {
        DateRange range = resolveDateRange(startDate, endDate);

        return reportRepository.findTopProducts(
                OrderStatus.DELIVERED,
                PaymentStatus.APPROVED,
                PaymentStatus.REFUNDED,
                range.startInclusive(),
                range.endExclusive(),
                PageRequest.of(0, MAX_TOP_PRODUCTS)
        );
    }

    private DateRange resolveDateRange(LocalDate startDate, LocalDate endDate) {
        validateDateFilters(startDate, endDate);

        LocalDateTime startInclusive = startDate != null ? startDate.atStartOfDay() : null;
        LocalDateTime endExclusive = (endDate == null || endDate.equals(MAX_SUPPORTED_DATE))
                ? null
                : endDate.plusDays(1).atStartOfDay();
        return new DateRange(startInclusive, endExclusive);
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

    private record DateRange(LocalDateTime startInclusive, LocalDateTime endExclusive) {
    }
}
