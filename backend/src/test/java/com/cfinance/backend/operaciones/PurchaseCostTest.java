package com.cfinance.backend.operaciones;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

/** Coste de una compra (documento v2.0, sección 10). */
class PurchaseCostTest {

    private static BigDecimal n(String value) {
        return new BigDecimal(value);
    }

    private static void assertNumber(String expected, BigDecimal actual) {
        assertEquals(0, n(expected).compareTo(actual), "esperado " + expected + " pero fue " + actual);
        assertEquals(6, actual.scale());
    }

    @Test
    void theIndicatedAmountWinsOverQuantityTimesPrice() {
        assertNumber("498", PurchaseCost.of(n("5"), n("100"), n("3"), n("498")));
    }

    @Test
    void withoutAnAmountItIsQuantityTimesPricePlusTheCommission() {
        assertNumber("1005", PurchaseCost.of(n("10"), n("100"), n("5"), null));
        assertNumber("1000", PurchaseCost.of(n("10"), n("100"), null, null));
        assertNumber("123.456789", PurchaseCost.of(n("3"), n("41.152263"), null, null));  // 3 * 41,152263 = 123,456789
    }
}
