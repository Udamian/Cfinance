package com.cfinance.backend.operaciones;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class ProceedsTest {

    private static BigDecimal n(String v) {
        return new BigDecimal(v);
    }

    @Test
    void theGivenAmountWins() {
        assertEquals(n("1209.500000"), Proceeds.of(n("10"), n("121"), n("1"), n("1209.5")));
    }

    @Test
    void withoutAmountItIsQuantityTimesPriceMinusTheCommission() {
        assertEquals(n("1209.000000"), Proceeds.of(n("10"), n("121"), n("1"), null));
    }

    @Test
    void withoutAmountOrCommissionItIsQuantityTimesPrice() {
        assertEquals(n("1210.000000"), Proceeds.of(n("10"), n("121"), null, null));
    }

    @Test
    void itIsRoundedToSixDecimals() {
        assertEquals(n("0.333334"), Proceeds.of(n("1"), n("1"), null, n("0.3333335")));   // mitad: al par
    }
}
