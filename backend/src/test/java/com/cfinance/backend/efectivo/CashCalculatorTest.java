package com.cfinance.backend.efectivo;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Casos resueltos a mano del efectivo remunerado (documento v2.0, sección 10). */
class CashCalculatorTest {

    private static CashSegment segment(String name, String since, String balance, String tae) {
        return new CashSegment(name, LocalDate.parse(since), new BigDecimal(balance), tae == null ? null : new BigDecimal(tae));
    }

    private static void assertNumber(String expected, BigDecimal actual) {
        assertEquals(0, new BigDecimal(expected).compareTo(actual), "esperado " + expected + " pero fue " + actual);
    }

    private static LocalDate date(String iso) {
        return LocalDate.parse(iso);
    }

    @Test
    void cashWithoutInterestKeepsItsBalance() {
        assertNumber("1000", CashCalculator.balanceOn(List.of(segment("Cuenta", "2025-01-01", "1000", null)), date("2025-03-01")));
        assertNumber("1000", CashCalculator.balanceOn(List.of(segment("Cuenta", "2025-01-01", "1000", "0")), date("2025-03-01")));
    }

    @Test
    void aYearAtTheTaeGrowsByExactlyTheTae() {
        // 365 días: 1000 * 1,0365 = 1036,5
        assertNumber("1036.5", CashCalculator.balanceOn(
                List.of(segment("Cuenta", "2025-01-01", "1000", "0.0365")), date("2026-01-01")));
    }

    @Test
    void partOfAYearUsesTheFractionOfTheExponent() {
        // TAE del 100 %: 73 días son 0,2 de año y 2 ^ 0,2 = 1,148698355
        assertNumber("1148.698355", CashCalculator.balanceOn(
                List.of(segment("Cuenta", "2025-01-01", "1000", "1")), date("2025-03-15")));
    }

    @Test
    void theDayTheSegmentStartsItIsWorthItsBalance() {
        assertNumber("1000", CashCalculator.balanceOn(
                List.of(segment("Cuenta", "2025-01-01", "1000", "0.5")), date("2025-01-01")));
    }

    @Test
    void aNewSegmentOfTheSameAccountReplacesThePreviousOne() {
        List<CashSegment> segments = List.of(
                segment("Cuenta", "2025-01-01", "1000", null),
                segment("Cuenta", "2025-02-01", "1500", null));

        assertNumber("1000", CashCalculator.balanceOn(segments, date("2025-01-31")));
        assertNumber("1500", CashCalculator.balanceOn(segments, date("2025-02-01")));
        assertNumber("1500", CashCalculator.balanceOn(segments, date("2025-12-31")));
    }

    @Test
    void differentAccountsAddUpAndNothingCountsBeforeItsFirstSegment() {
        List<CashSegment> segments = List.of(
                segment("Cuenta", "2025-01-01", "1000", null),
                segment("Hucha", "2025-03-01", "250.50", null));

        assertNumber("0", CashCalculator.balanceOn(segments, date("2024-12-31")));
        assertNumber("1000", CashCalculator.balanceOn(segments, date("2025-02-28")));
        assertNumber("1250.5", CashCalculator.balanceOn(segments, date("2025-03-01")));
        assertNumber("0", CashCalculator.balanceOn(List.of(), date("2025-03-01")));
    }
}
