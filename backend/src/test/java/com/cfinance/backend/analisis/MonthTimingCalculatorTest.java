package com.cfinance.backend.analisis;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * Casos resueltos a mano del timing frente a azar (documento v2.0, sección 11, punto 7).
 * Junio de 2025 tiene cinco cierres: 100, 110, 90, 105 y 95; su media es 100.
 */
class MonthTimingCalculatorTest {

    private static final PriceSeries JUNE = series(
            "2025-05-30=98", "2025-06-02=100", "2025-06-03=110", "2025-06-04=90", "2025-06-05=105", "2025-06-06=95",
            "2025-07-01=500");

    private static PriceSeries series(String... entries) {
        Map<LocalDate, BigDecimal> closes = new LinkedHashMap<>();
        for (String entry : entries) {
            String[] parts = entry.split("=");
            closes.put(LocalDate.parse(parts[0]), new BigDecimal(parts[1]));
        }
        return PriceSeries.of(closes);
    }

    private static LocalDate date(String iso) {
        return LocalDate.parse(iso);
    }

    private static void assertNumber(String expected, BigDecimal actual) {
        assertEquals(0, new BigDecimal(expected).compareTo(actual), "esperado " + expected + " pero fue " + actual);
    }

    private static MonthTiming timing(String purchase, String entryClose, String valuation) {
        return MonthTimingCalculator.compute(JUNE, date(purchase), new BigDecimal(entryClose), date(valuation));
    }

    @Test
    void theCheapestDayOfTheMonthHasMostDaysAboveIt() {
        MonthTiming t = timing("2025-06-04", "90", "2025-07-01");

        assertTrue(t.available());
        assertEquals("2025-06", t.month());
        assertEquals(5, t.tradingDays());
        assertNumber("0.8", t.percentileHigher());           // 100, 110, 105 y 95 están por encima de 90
        assertNumber("100", t.meanClose());
        assertNumber("-0.1", t.differenceFromMean());         // 90 / 100 - 1
    }

    @Test
    void theDearestDayOfTheMonthHasNoDayAboveIt() {
        MonthTiming t = timing("2025-06-03", "110", "2025-07-01");

        assertNumber("0", t.percentileHigher());
        assertNumber("0.1", t.differenceFromMean());
    }

    @Test
    void aDayInTheMiddleSplitsTheMonth() {
        MonthTiming t = timing("2025-06-05", "105", "2025-07-01");

        assertNumber("0.2", t.percentileHigher());           // solo 110 está por encima
        assertNumber("0.05", t.differenceFromMean());
    }

    @Test
    void anEqualCloseIsNotHigher() {
        MonthTiming t = timing("2025-06-02", "100", "2025-07-01");

        assertNumber("0.4", t.percentileHigher());           // 110 y 105; el propio 100 no cuenta
    }

    @Test
    void afterTheMonthEndsClosesOfOtherMonthsDoNotCount() {
        // El cierre de 500 del 1 de julio y el de 98 del 30 de mayo quedan fuera de la media y del recuento.
        MonthTiming t = timing("2025-06-04", "90", "2025-07-01");

        assertEquals(5, t.tradingDays());
        assertNumber("100", t.meanClose());
    }

    @Test
    void aMonthThatHasNotEndedYetIsNotAvailable() {
        MonthTiming running = timing("2025-06-04", "90", "2025-06-29");

        assertFalse(running.available());
        assertEquals(5, running.tradingDays());
        assertNull(running.percentileHigher());
        assertNull(running.meanClose());
        assertNull(running.differenceFromMean());
    }

    @Test
    void theMonthCountsAsFinishedOnItsLastNaturalDay() {
        assertTrue(timing("2025-06-04", "90", "2025-06-30").available());
        assertFalse(timing("2025-06-04", "90", "2025-06-29").available());
    }

    @Test
    void anEntryCloseFromAnEarlierMonthIsComparedWithTheMonthOfThePurchase() {
        // Compra en domingo 1 de junio: el cierre de entrada es el del 30 de mayo (98); el mes es junio.
        MonthTiming t = timing("2025-06-01", "98", "2025-07-01");

        assertEquals("2025-06", t.month());
        assertNumber("0.6", t.percentileHigher());           // 100, 110 y 105 por encima de 98; 90 y 95, no
        assertNumber("-0.02", t.differenceFromMean());
    }

    @Test
    void aMonthWithoutAnyCloseIsNotAvailable() {
        MonthTiming t = MonthTimingCalculator.compute(JUNE, date("2025-09-10"), new BigDecimal("100"), date("2026-01-01"));

        assertFalse(t.available());
        assertEquals(0, t.tradingDays());
    }
}
