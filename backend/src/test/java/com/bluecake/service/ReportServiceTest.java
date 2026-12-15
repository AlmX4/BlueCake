package com.bluecake.service;

import com.bluecake.dto.report.ReportSummaryResponseDTO;
import com.bluecake.dto.report.TopProductResponseDTO;
import com.bluecake.enums.OrderStatus;
import com.bluecake.enums.PaymentStatus;
import com.bluecake.exception.BadRequestException;
import com.bluecake.repository.ReportRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ReportServiceTest {

    private static final Pageable TOP_FIVE_PAGEABLE = PageRequest.of(0, 5);

    @Mock
    private ReportRepository reportRepository;

    @InjectMocks
    private ReportService reportService;

    @Test
    void shouldReturnFullHistorySummaryWhenNoDateFiltersProvided() {
        when(reportRepository.sumEffectiveSales(
                OrderStatus.DELIVERED, PaymentStatus.APPROVED, PaymentStatus.REFUNDED, null, null))
                .thenReturn(new BigDecimal("175000.5"));
        when(reportRepository.countOrders(null, null)).thenReturn(7L);

        ReportSummaryResponseDTO result = reportService.getSalesSummary(null, null);

        assertEquals(new BigDecimal("175000.50"), result.totalSales());
        assertEquals(7L, result.totalOrders());
        verify(reportRepository).sumEffectiveSales(
                OrderStatus.DELIVERED, PaymentStatus.APPROVED, PaymentStatus.REFUNDED, null, null);
        verify(reportRepository).countOrders(null, null);
    }

    @Test
    void shouldApplyStartOfDayWhenOnlyStartDateProvided() {
        LocalDate start = LocalDate.of(2026, 12, 1);
        LocalDateTime expectedStart = LocalDateTime.of(2026, 12, 1, 0, 0);

        when(reportRepository.sumEffectiveSales(
                OrderStatus.DELIVERED, PaymentStatus.APPROVED, PaymentStatus.REFUNDED, expectedStart, null))
                .thenReturn(new BigDecimal("60000.00"));
        when(reportRepository.countOrders(expectedStart, null)).thenReturn(2L);

        ReportSummaryResponseDTO result = reportService.getSalesSummary(start, null);

        assertEquals(new BigDecimal("60000.00"), result.totalSales());
        assertEquals(2L, result.totalOrders());
    }

    @Test
    void shouldApplyExclusiveNextDayStartWhenOnlyEndDateProvided() {
        LocalDate end = LocalDate.of(2026, 12, 31);
        LocalDateTime expectedEndExclusive = LocalDateTime.of(2027, 1, 1, 0, 0);

        when(reportRepository.sumEffectiveSales(
                OrderStatus.DELIVERED, PaymentStatus.APPROVED, PaymentStatus.REFUNDED, null, expectedEndExclusive))
                .thenReturn(new BigDecimal("120000.00"));
        when(reportRepository.countOrders(null, expectedEndExclusive)).thenReturn(4L);

        ReportSummaryResponseDTO result = reportService.getSalesSummary(null, end);

        assertEquals(new BigDecimal("120000.00"), result.totalSales());
        assertEquals(4L, result.totalOrders());
    }

    @Test
    void shouldApplyInclusiveDateRangeWhenBothDatesProvided() {
        LocalDate start = LocalDate.of(2026, 12, 1);
        LocalDate end = LocalDate.of(2026, 12, 31);
        LocalDateTime expectedStart = LocalDateTime.of(2026, 12, 1, 0, 0);
        LocalDateTime expectedEndExclusive = LocalDateTime.of(2027, 1, 1, 0, 0);

        when(reportRepository.sumEffectiveSales(
                OrderStatus.DELIVERED, PaymentStatus.APPROVED, PaymentStatus.REFUNDED,
                expectedStart, expectedEndExclusive))
                .thenReturn(new BigDecimal("250000.00"));
        when(reportRepository.countOrders(expectedStart, expectedEndExclusive)).thenReturn(9L);

        ReportSummaryResponseDTO result = reportService.getSalesSummary(start, end);

        assertEquals(new BigDecimal("250000.00"), result.totalSales());
        assertEquals(9L, result.totalOrders());
    }

    @Test
    void shouldAllowSameDayStartAndEndDateRange() {
        LocalDate sameDay = LocalDate.of(2026, 12, 15);
        LocalDateTime expectedStart = LocalDateTime.of(2026, 12, 15, 0, 0);
        LocalDateTime expectedEndExclusive = LocalDateTime.of(2026, 12, 16, 0, 0);

        when(reportRepository.sumEffectiveSales(
                OrderStatus.DELIVERED, PaymentStatus.APPROVED, PaymentStatus.REFUNDED,
                expectedStart, expectedEndExclusive))
                .thenReturn(new BigDecimal("55000"));
        when(reportRepository.countOrders(expectedStart, expectedEndExclusive)).thenReturn(1L);

        ReportSummaryResponseDTO result = reportService.getSalesSummary(sameDay, sameDay);

        assertEquals(new BigDecimal("55000.00"), result.totalSales());
        assertEquals(1L, result.totalOrders());
    }

    @Test
    void shouldNormalizeNullOrZeroSalesToScaleTwoWhenNoDataFound() {
        when(reportRepository.sumEffectiveSales(
                OrderStatus.DELIVERED, PaymentStatus.APPROVED, PaymentStatus.REFUNDED, null, null))
                .thenReturn(null);
        when(reportRepository.countOrders(null, null)).thenReturn(0L);

        ReportSummaryResponseDTO fromNull = reportService.getSalesSummary(null, null);
        assertEquals(new BigDecimal("0.00"), fromNull.totalSales());
        assertEquals(0L, fromNull.totalOrders());

        when(reportRepository.sumEffectiveSales(
                OrderStatus.DELIVERED, PaymentStatus.APPROVED, PaymentStatus.REFUNDED, null, null))
                .thenReturn(BigDecimal.ZERO);

        ReportSummaryResponseDTO fromZero = reportService.getSalesSummary(null, null);
        assertEquals(new BigDecimal("0.00"), fromZero.totalSales());
        assertEquals(0L, fromZero.totalOrders());
    }

    @Test
    void shouldThrowBadRequestWhenStartDateIsAfterEndDate() {
        LocalDate start = LocalDate.of(2026, 12, 20);
        LocalDate end = LocalDate.of(2026, 12, 10);

        BadRequestException ex = assertThrows(
                BadRequestException.class,
                () -> reportService.getSalesSummary(start, end)
        );
        assertEquals("startDate must not be after endDate", ex.getMessage());
        verify(reportRepository, never()).sumEffectiveSales(any(), any(), any(), any(), any());
        verify(reportRepository, never()).countOrders(any(), any());
    }

    @Test
    void shouldRejectDatesOutsideSupportedMysqlDatetimeBounds() {
        assertThrows(BadRequestException.class,
                () -> reportService.getSalesSummary(LocalDate.of(999, 12, 31), null));
        assertThrows(BadRequestException.class,
                () -> reportService.getSalesSummary(LocalDate.of(10000, 1, 1), null));
        assertThrows(BadRequestException.class,
                () -> reportService.getSalesSummary(null, LocalDate.of(999, 12, 31)));
        assertThrows(BadRequestException.class,
                () -> reportService.getSalesSummary(null, LocalDate.of(10000, 1, 1)));

        verify(reportRepository, never()).sumEffectiveSales(any(), any(), any(), any(), any());
        verify(reportRepository, never()).countOrders(any(), any());
    }

    @Test
    void shouldAcceptMaxMysqlDateAsEndDateWithoutOverflowingEndExclusive() {
        LocalDate minDate = LocalDate.of(1000, 1, 1);
        LocalDate maxDate = LocalDate.of(9999, 12, 31);

        // endDate = 9999-12-31 alone -> endExclusive is null
        when(reportRepository.sumEffectiveSales(
                OrderStatus.DELIVERED, PaymentStatus.APPROVED, PaymentStatus.REFUNDED, null, null))
                .thenReturn(new BigDecimal("55000.00"));
        when(reportRepository.countOrders(null, null)).thenReturn(1L);

        ReportSummaryResponseDTO onlyMaxEnd = reportService.getSalesSummary(null, maxDate);
        assertEquals(new BigDecimal("55000.00"), onlyMaxEnd.totalSales());
        assertEquals(1L, onlyMaxEnd.totalOrders());

        // startDate = 1000-01-01, endDate = 9999-12-31 -> startInclusive = 1000-01-01T00:00, endExclusive = null
        when(reportRepository.sumEffectiveSales(
                OrderStatus.DELIVERED, PaymentStatus.APPROVED, PaymentStatus.REFUNDED,
                minDate.atStartOfDay(), null))
                .thenReturn(BigDecimal.ZERO);
        when(reportRepository.countOrders(minDate.atStartOfDay(), null)).thenReturn(0L);

        ReportSummaryResponseDTO fullSupportedSpan = reportService.getSalesSummary(minDate, maxDate);
        assertEquals(new BigDecimal("0.00"), fullSupportedSpan.totalSales());
        assertEquals(0L, fullSupportedSpan.totalOrders());

        // Same-day max range: startDate = 9999-12-31, endDate = 9999-12-31
        when(reportRepository.sumEffectiveSales(
                OrderStatus.DELIVERED, PaymentStatus.APPROVED, PaymentStatus.REFUNDED,
                maxDate.atStartOfDay(), null))
                .thenReturn(new BigDecimal("95000.00"));
        when(reportRepository.countOrders(maxDate.atStartOfDay(), null)).thenReturn(2L);

        ReportSummaryResponseDTO sameMaxDay = reportService.getSalesSummary(maxDate, maxDate);
        assertEquals(new BigDecimal("95000.00"), sameMaxDay.totalSales());
        assertEquals(2L, sameMaxDay.totalOrders());
    }

    @Test
    void shouldReturnFullHistoryTopProductsWhenNoDateFiltersProvided() {
        List<TopProductResponseDTO> expected = List.of(
                new TopProductResponseDTO(1L, "Torta de Chocolate", 14L),
                new TopProductResponseDTO(2L, "Cheesecake de Fresa", 9L)
        );
        when(reportRepository.findTopProducts(
                OrderStatus.DELIVERED, PaymentStatus.APPROVED, PaymentStatus.REFUNDED,
                null, null, TOP_FIVE_PAGEABLE))
                .thenReturn(expected);

        List<TopProductResponseDTO> result = reportService.getTopProducts(null, null);

        assertEquals(expected, result);
        verify(reportRepository).findTopProducts(
                OrderStatus.DELIVERED, PaymentStatus.APPROVED, PaymentStatus.REFUNDED,
                null, null, TOP_FIVE_PAGEABLE);
    }

    @Test
    void shouldApplyStartOfDayWhenOnlyStartDateProvidedForTopProducts() {
        LocalDate start = LocalDate.of(2026, 12, 1);
        LocalDateTime expectedStart = LocalDateTime.of(2026, 12, 1, 0, 0);
        List<TopProductResponseDTO> expected = List.of(
                new TopProductResponseDTO(3L, "Red Velvet", 6L)
        );

        when(reportRepository.findTopProducts(
                OrderStatus.DELIVERED, PaymentStatus.APPROVED, PaymentStatus.REFUNDED,
                expectedStart, null, TOP_FIVE_PAGEABLE))
                .thenReturn(expected);

        List<TopProductResponseDTO> result = reportService.getTopProducts(start, null);

        assertEquals(expected, result);
        verify(reportRepository).findTopProducts(
                OrderStatus.DELIVERED, PaymentStatus.APPROVED, PaymentStatus.REFUNDED,
                expectedStart, null, TOP_FIVE_PAGEABLE);
    }

    @Test
    void shouldApplyExclusiveNextDayStartWhenOnlyEndDateProvidedForTopProducts() {
        LocalDate end = LocalDate.of(2026, 12, 31);
        LocalDateTime expectedEndExclusive = LocalDateTime.of(2027, 1, 1, 0, 0);
        List<TopProductResponseDTO> expected = List.of(
                new TopProductResponseDTO(4L, "Tres Leches", 11L)
        );

        when(reportRepository.findTopProducts(
                OrderStatus.DELIVERED, PaymentStatus.APPROVED, PaymentStatus.REFUNDED,
                null, expectedEndExclusive, TOP_FIVE_PAGEABLE))
                .thenReturn(expected);

        List<TopProductResponseDTO> result = reportService.getTopProducts(null, end);

        assertEquals(expected, result);
        verify(reportRepository).findTopProducts(
                OrderStatus.DELIVERED, PaymentStatus.APPROVED, PaymentStatus.REFUNDED,
                null, expectedEndExclusive, TOP_FIVE_PAGEABLE);
    }

    @Test
    void shouldApplyInclusiveDateRangeWhenBothDatesProvidedForTopProducts() {
        LocalDate start = LocalDate.of(2026, 12, 1);
        LocalDate end = LocalDate.of(2026, 12, 31);
        LocalDateTime expectedStart = LocalDateTime.of(2026, 12, 1, 0, 0);
        LocalDateTime expectedEndExclusive = LocalDateTime.of(2027, 1, 1, 0, 0);
        List<TopProductResponseDTO> expected = List.of(
                new TopProductResponseDTO(1L, "Torta de Chocolate", 20L)
        );

        when(reportRepository.findTopProducts(
                OrderStatus.DELIVERED, PaymentStatus.APPROVED, PaymentStatus.REFUNDED,
                expectedStart, expectedEndExclusive, TOP_FIVE_PAGEABLE))
                .thenReturn(expected);

        List<TopProductResponseDTO> result = reportService.getTopProducts(start, end);

        assertEquals(expected, result);
        verify(reportRepository).findTopProducts(
                OrderStatus.DELIVERED, PaymentStatus.APPROVED, PaymentStatus.REFUNDED,
                expectedStart, expectedEndExclusive, TOP_FIVE_PAGEABLE);
    }

    @Test
    void shouldAllowSameDayStartAndEndDateRangeForTopProducts() {
        LocalDate sameDay = LocalDate.of(2026, 12, 15);
        LocalDateTime expectedStart = LocalDateTime.of(2026, 12, 15, 0, 0);
        LocalDateTime expectedEndExclusive = LocalDateTime.of(2026, 12, 16, 0, 0);
        List<TopProductResponseDTO> expected = List.of(
                new TopProductResponseDTO(5L, "Cupcake Vainilla", 3L)
        );

        when(reportRepository.findTopProducts(
                OrderStatus.DELIVERED, PaymentStatus.APPROVED, PaymentStatus.REFUNDED,
                expectedStart, expectedEndExclusive, TOP_FIVE_PAGEABLE))
                .thenReturn(expected);

        List<TopProductResponseDTO> result = reportService.getTopProducts(sameDay, sameDay);

        assertEquals(expected, result);
    }

    @Test
    void shouldReturnEmptyListWhenNoTopProductsFound() {
        when(reportRepository.findTopProducts(
                OrderStatus.DELIVERED, PaymentStatus.APPROVED, PaymentStatus.REFUNDED,
                null, null, TOP_FIVE_PAGEABLE))
                .thenReturn(List.of());

        List<TopProductResponseDTO> result = reportService.getTopProducts(null, null);

        assertTrue(result.isEmpty());
    }

    @Test
    void shouldThrowBadRequestForTopProductsWhenStartDateIsAfterEndDate() {
        LocalDate start = LocalDate.of(2026, 12, 20);
        LocalDate end = LocalDate.of(2026, 12, 10);

        BadRequestException ex = assertThrows(
                BadRequestException.class,
                () -> reportService.getTopProducts(start, end)
        );
        assertEquals("startDate must not be after endDate", ex.getMessage());
        verify(reportRepository, never()).findTopProducts(any(), any(), any(), any(), any(), any());
    }

    @Test
    void shouldRejectDatesOutsideSupportedMysqlDatetimeBoundsForTopProducts() {
        assertThrows(BadRequestException.class,
                () -> reportService.getTopProducts(LocalDate.of(999, 12, 31), null));
        assertThrows(BadRequestException.class,
                () -> reportService.getTopProducts(LocalDate.of(10000, 1, 1), null));
        assertThrows(BadRequestException.class,
                () -> reportService.getTopProducts(null, LocalDate.of(999, 12, 31)));
        assertThrows(BadRequestException.class,
                () -> reportService.getTopProducts(null, LocalDate.of(10000, 1, 1)));

        verify(reportRepository, never()).findTopProducts(any(), any(), any(), any(), any(), any());
    }

    @Test
    void shouldAcceptMaxMysqlDateAsEndDateForTopProductsWithoutOverflowingEndExclusive() {
        LocalDate minDate = LocalDate.of(1000, 1, 1);
        LocalDate maxDate = LocalDate.of(9999, 12, 31);
        List<TopProductResponseDTO> expected = List.of(
                new TopProductResponseDTO(7L, "Torta Especial", 5L)
        );

        when(reportRepository.findTopProducts(
                OrderStatus.DELIVERED, PaymentStatus.APPROVED, PaymentStatus.REFUNDED,
                null, null, TOP_FIVE_PAGEABLE))
                .thenReturn(expected);
        assertEquals(expected, reportService.getTopProducts(null, maxDate));

        when(reportRepository.findTopProducts(
                OrderStatus.DELIVERED, PaymentStatus.APPROVED, PaymentStatus.REFUNDED,
                minDate.atStartOfDay(), null, TOP_FIVE_PAGEABLE))
                .thenReturn(List.of());
        assertTrue(reportService.getTopProducts(minDate, maxDate).isEmpty());

        when(reportRepository.findTopProducts(
                OrderStatus.DELIVERED, PaymentStatus.APPROVED, PaymentStatus.REFUNDED,
                maxDate.atStartOfDay(), null, TOP_FIVE_PAGEABLE))
                .thenReturn(expected);
        assertEquals(expected, reportService.getTopProducts(maxDate, maxDate));
    }
}
