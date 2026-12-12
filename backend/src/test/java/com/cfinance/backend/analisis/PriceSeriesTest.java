package com.cfinance.backend.analisis;

import static com.cfinance.backend.analisis.TestSeries.date;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Map;
import org.junit.jupiter.api.Test;

class PriceSeriesTest {

    private final PriceSeries series = TestSeries.of("2025-01-02=100", "2025-01-03=101", "2025-01-08=105");

    @Test
    void closeOnOrBeforeReturnsTheExactDayWhenItTraded() {
        PricePoint point = series.closeOnOrBefore(date("2025-01-03")).orElseThrow();

        assertEquals(date("2025-01-03"), point.date());
        assertEquals(new BigDecimal("101"), point.close());
    }

    @Test
    void closeOnOrBeforeFallsBackToThePreviousSession() {
        PricePoint point = series.closeOnOrBefore(date("2025-01-06")).orElseThrow();

        assertEquals(date("2025-01-03"), point.date());
    }

    @Test
    void closeOnOrBeforeIsEmptyBeforeTheFirstSession() {
        assertTrue(series.closeOnOrBefore(date("2025-01-01")).isEmpty());
    }

    @Test
    void betweenIncludesBothEndsAndIsChronological() {
        var points = series.between(date("2025-01-03"), date("2025-01-08"));

        assertEquals(2, points.size());
        assertEquals(date("2025-01-03"), points.get(0).date());
        assertEquals(date("2025-01-08"), points.get(1).date());
    }

    @Test
    void betweenWithAReversedRangeIsEmpty() {
        assertTrue(series.between(date("2025-01-08"), date("2025-01-02")).isEmpty());
    }

    @Test
    void upToDropsLaterSessions() {
        PriceSeries cut = series.upTo(date("2025-01-05"));

        assertEquals(date("2025-01-03"), cut.lastDate());
        assertEquals(date("2025-01-02"), cut.firstDate());
    }

    @Test
    void closesMustBePositive() {
        assertThrows(IllegalArgumentException.class,
                () -> PriceSeries.of(Map.of(LocalDate.parse("2025-01-02"), BigDecimal.ZERO)));
        assertThrows(IllegalArgumentException.class,
                () -> PriceSeries.of(Map.of(LocalDate.parse("2025-01-02"), new BigDecimal("-1"))));
    }

    @Test
    void spliceUsesTheBackupOnlyBeforeTheFirstReferenceDate() {
        PriceSeries reference = TestSeries.of("2024-12-30=70", "2025-01-14=80");
        PriceSeries backup = TestSeries.of("2024-01-02=48", "2024-12-27=66", "2024-12-30=69", "2025-01-14=999");

        PriceSeries spliced = PriceSeries.splice(reference, backup);

        assertEquals(date("2024-01-02"), spliced.firstDate());
        assertEquals(date("2025-01-14"), spliced.lastDate());
        assertEquals(new BigDecimal("70"), spliced.closeOnOrBefore(date("2024-12-30")).orElseThrow().close());
        assertEquals(new BigDecimal("80"), spliced.closeOnOrBefore(date("2025-01-14")).orElseThrow().close());
        assertEquals(new BigDecimal("66"), spliced.closeOnOrBefore(date("2024-12-29")).orElseThrow().close());
        assertEquals(date("2024-12-30"), spliced.backupBoundary().orElseThrow());
        assertTrue(spliced.isBackup(date("2024-12-27")));
        assertFalse(spliced.isBackup(date("2024-12-30")));
    }

    @Test
    void spliceWithABackupThatStartsLaterHasNoBoundary() {
        PriceSeries reference = TestSeries.of("2024-12-30=70");
        PriceSeries backup = TestSeries.of("2025-03-03=80");

        PriceSeries spliced = PriceSeries.splice(reference, backup);

        assertTrue(spliced.backupBoundary().isEmpty());
        assertEquals(date("2024-12-30"), spliced.firstDate());
        assertEquals(date("2024-12-30"), spliced.lastDate());
    }

    @Test
    void upToKeepsTheBoundaryOnlyWhileBackupDataRemains() {
        PriceSeries spliced = PriceSeries.splice(
                TestSeries.of("2024-12-30=70", "2025-01-14=80"),
                TestSeries.of("2024-01-02=48", "2024-12-27=66"));

        assertTrue(spliced.upTo(date("2024-12-28")).backupBoundary().isPresent());
        assertTrue(spliced.upTo(date("2025-01-14")).backupBoundary().isPresent());
        assertTrue(spliced.upTo(date("2023-12-31")).isEmpty());
    }

    @Test
    void spliceNeedsAReference() {
        PriceSeries empty = PriceSeries.of(Map.of());

        assertThrows(IllegalArgumentException.class,
                () -> PriceSeries.splice(empty, TestSeries.of("2024-01-02=48")));
    }
}
