package com.cfinance.backend.analisis;

import static com.cfinance.backend.analisis.TestSeries.assertFraction;
import static com.cfinance.backend.analisis.TestSeries.date;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/** Casos resueltos a mano del contexto de entrada (documento v2.0, sección 11.1). */
class EntryContextCalculatorTest {

    @Test
    void fullContextWithTwelveMonthsOfHistory() {
        // Ventana 2024-06-30 a 2025-06-30: 100, 120, 80, 110. Media 102,5; mínimo 80; máximo 120.
        PriceSeries series = TestSeries.of("2024-06-30=100", "2024-12-31=120", "2025-03-31=80", "2025-06-30=110");

        EntryContext context = EntryContextCalculator
                .compute(series, date("2025-06-30"), new BigDecimal("110")).orElseThrow();

        assertFraction("0.07317073", context.positionVsMean());    // 110 / 102,5 - 1
        assertFraction("0.75", context.positionInRange());         // (110 - 80) / (120 - 80)
        assertFraction("-0.08333333", context.distanceToMax());    // 110 / 120 - 1
        assertEquals(12, context.months());
        assertTrue(context.complete());
    }

    @Test
    void sessionsOlderThanTwelveMonthsAreIgnored() {
        // El 2024-06-29 queda fuera de la ventana: con él la media y el máximo serían otros.
        PriceSeries series = TestSeries.of("2024-06-29=500", "2024-06-30=100", "2025-06-30=110");

        EntryContext context = EntryContextCalculator
                .compute(series, date("2025-06-30"), new BigDecimal("110")).orElseThrow();

        assertFraction("0.04761905", context.positionVsMean());    // 110 / 105 - 1
        assertFraction("0", context.distanceToMax());              // el máximo de la ventana es 110
    }

    @Test
    void partialContextUsesWhatIsAvailableAndRecordsTheMonths() {
        // 2025-02-14 a 2025-06-14 son 4 meses. Media 111,666…; mínimo 100; máximo 120.
        PriceSeries series = TestSeries.of("2025-02-14=100", "2025-04-14=120", "2025-06-14=115");

        EntryContext context = EntryContextCalculator
                .compute(series, date("2025-06-14"), new BigDecimal("115")).orElseThrow();

        assertEquals(4, context.months());
        assertFalse(context.complete());
        assertFraction("0.02985075", context.positionVsMean());    // 115 / 111,6667 - 1
        assertFraction("0.75", context.positionInRange());         // (115 - 100) / 20
        assertFraction("-0.04166667", context.distanceToMax());    // 115 / 120 - 1
    }

    @Test
    void exactlyThreeMonthsIsTheMinimum() {
        PriceSeries series = TestSeries.of("2025-03-14=100", "2025-06-14=110");

        Optional<EntryContext> context = EntryContextCalculator.compute(series, date("2025-06-14"), new BigDecimal("110"));

        assertEquals(3, context.orElseThrow().months());
    }

    @Test
    void threeMonthsMinusADayIsNotEnough() {
        PriceSeries series = TestSeries.of("2025-03-15=100", "2025-06-14=110");

        assertTrue(EntryContextCalculator.compute(series, date("2025-06-14"), new BigDecimal("110")).isEmpty());
    }

    @Test
    void twelveMonthsExactlyIsComplete() {
        PriceSeries series = TestSeries.of("2024-06-30=100", "2025-06-30=110");

        EntryContext context = EntryContextCalculator
                .compute(series, date("2025-06-30"), new BigDecimal("110")).orElseThrow();

        assertEquals(12, context.months());
    }

    @Test
    void twelveMonthsMinusADayIsPartialWithElevenMonths() {
        PriceSeries series = TestSeries.of("2024-07-01=100", "2025-06-30=110");

        EntryContext context = EntryContextCalculator
                .compute(series, date("2025-06-30"), new BigDecimal("110")).orElseThrow();

        assertEquals(11, context.months());
        assertFalse(context.complete());
    }

    @Test
    void aFlatSeriesHasNoRangeAndPositionsInTheRangeAsZero() {
        PriceSeries series = TestSeries.of("2024-06-30=100", "2025-06-30=100");

        EntryContext context = EntryContextCalculator
                .compute(series, date("2025-06-30"), new BigDecimal("100")).orElseThrow();

        assertFraction("0", context.positionInRange());
        assertFraction("0", context.positionVsMean());
    }

    @Test
    void refusesASeriesThatContainsTheFuture() {
        PriceSeries series = TestSeries.of("2024-06-30=100", "2025-06-30=110", "2025-07-01=111");

        assertThrows(IllegalArgumentException.class,
                () -> EntryContextCalculator.compute(series, date("2025-06-30"), new BigDecimal("110")));
    }
}
