package com.cfinance.backend.analisis;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Casos resueltos a mano del comparador (documento v2.0, sección 11.4). */
class AlternativeComparatorTest {

    private static HorizonResult result(int months, String fraction) {
        LocalDate target = LocalDate.parse("2025-06-30").plusMonths(months);
        return fraction == null
                ? HorizonResult.unavailable(months, target)
                : new HorizonResult(months, target, new BigDecimal(fraction), target);
    }

    private static void assertNumber(String expected, BigDecimal actual) {
        assertEquals(0, new BigDecimal(expected).compareTo(actual), "esperado " + expected + " pero fue " + actual);
    }

    @Test
    void theDifferenceIsTheAlternativeMinusTheOwnAsset() {
        // 1000 euros: el activo propio sube un 10 % y la alternativa un 4 %; a 3 meses, -10 % frente a +2 %.
        List<HorizonComparison> result = AlternativeComparator.compare(new BigDecimal("1000"),
                List.of(result(1, "0.1"), result(3, "-0.1"), result(12, null)),
                List.of(result(1, "0.04"), result(3, "0.02"), result(12, null)));

        assertEquals(3, result.size());
        HorizonComparison one = result.get(0);
        assertTrue(one.available());
        assertNumber("1100", one.ownValueEur());
        assertNumber("1040", one.altValueEur());
        assertNumber("-60", one.differenceEur());
        assertNumber("-0.06", one.differencePoints());
        HorizonComparison three = result.get(1);
        assertNumber("900", three.ownValueEur());
        assertNumber("1020", three.altValueEur());
        assertNumber("120", three.differenceEur());
        assertNumber("0.12", three.differencePoints());
    }

    @Test
    void aHorizonMissingInEitherSideIsNotAvailable() {
        List<HorizonComparison> result = AlternativeComparator.compare(new BigDecimal("1000"),
                List.of(result(1, "0.1"), result(3, null)),
                List.of(result(1, null), result(3, "0.02")));

        for (HorizonComparison comparison : result) {
            assertFalse(comparison.available());
            assertNull(comparison.differenceEur());
            assertNull(comparison.ownValueEur());
        }
        assertEquals(1, result.get(0).months());
        assertEquals(LocalDate.parse("2025-07-30"), result.get(0).targetDate());
    }

    @Test
    void mismatchedHorizonsAreRejected() {
        assertThrows(IllegalArgumentException.class, () -> AlternativeComparator.compare(
                BigDecimal.TEN, List.of(result(1, "0.1")), List.of(result(3, "0.1"))));
        assertThrows(IllegalArgumentException.class, () -> AlternativeComparator.compare(
                BigDecimal.TEN, List.of(result(1, "0.1")), List.of()));
    }
}
