package com.cfinance.backend.operaciones;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Casos resueltos a mano de los lotes FIFO (documento v2.0, sección 11.5). */
class FifoLedgerTest {

    private static ExistingTrade buy(long id, String date, String quantity, String price) {
        return new ExistingTrade(id, LocalDate.parse(date), TradeType.BUY, new BigDecimal(quantity), new BigDecimal(price));
    }

    private static ExistingTrade sell(long id, String date, String quantity, String price) {
        return new ExistingTrade(id, LocalDate.parse(date), TradeType.SELL, new BigDecimal(quantity), new BigDecimal(price));
    }

    private static void assertNumber(String expected, BigDecimal actual) {
        assertEquals(0, new BigDecimal(expected).compareTo(actual), "esperado " + expected + " pero fue " + actual);
    }

    @Test
    void aSaleConsumesTheOldestLotFirstAndThenTheNext() {
        // Compra 10 a 100 y 5 a 120. Vende 12 a 130: 10 del primer lote (+30 cada una) y 2 del segundo (+10 cada una).
        FifoLedger.Result result = FifoLedger.compute(List.of(
                buy(1, "2025-01-01", "10", "100"),
                buy(2, "2025-02-01", "5", "120"),
                sell(3, "2025-03-01", "12", "130")));

        List<FifoLedger.Consumption> consumed = result.consumedBy(3);
        assertEquals(2, consumed.size());
        assertEquals(1L, consumed.get(0).purchaseId());
        assertNumber("10", consumed.get(0).quantity());
        assertEquals(2L, consumed.get(1).purchaseId());
        assertNumber("2", consumed.get(1).quantity());
        assertNumber("320", result.realizedGain(3));            // 10 x 30 + 2 x 10

        assertNumber("0", result.lots().get(0).pendingQuantity());
        assertNumber("3", result.lots().get(1).pendingQuantity());
        assertNumber("10", result.lots().get(0).initialQuantity());
    }

    @Test
    void severalSalesContinueWhereThePreviousOneLeftOff() {
        FifoLedger.Result result = FifoLedger.compute(List.of(
                buy(1, "2025-01-01", "10", "100"),
                sell(2, "2025-02-01", "3", "110"),
                sell(3, "2025-03-01", "4", "120")));

        assertNumber("30", result.realizedGain(2));              // 3 x 10
        assertNumber("80", result.realizedGain(3));              // 4 x 20
        assertNumber("3", result.lots().get(0).pendingQuantity());
    }

    @Test
    void aLossIsNegative() {
        FifoLedger.Result result = FifoLedger.compute(List.of(
                buy(1, "2025-01-01", "10", "100"), sell(2, "2025-02-01", "10", "90")));

        assertNumber("-100", result.realizedGain(2));
    }

    @Test
    void theOrderOfTheInputDoesNotMatter() {
        FifoLedger.Result result = FifoLedger.compute(List.of(
                sell(3, "2025-03-01", "12", "130"),
                buy(2, "2025-02-01", "5", "120"),
                buy(1, "2025-01-01", "10", "100")));

        assertNumber("320", result.realizedGain(3));
    }

    @Test
    void aPurchaseAndASaleOnTheSameDayAreOrderedBuyFirst() {
        FifoLedger.Result result = FifoLedger.compute(List.of(
                sell(2, "2025-01-01", "5", "110"), buy(1, "2025-01-01", "5", "100")));

        assertNumber("50", result.realizedGain(2));
    }

    @Test
    void aSaleWithoutEnoughUnitsIsAnInternalError() {
        assertThrows(IllegalStateException.class, () -> FifoLedger.compute(List.of(
                buy(1, "2025-01-01", "10", "100"), sell(2, "2025-02-01", "10.000001", "110"))));
    }

    @Test
    void anUnsoldLotKeepsItsWholeQuantityAndASaleWithoutConsumptionHasNoGain() {
        FifoLedger.Result result = FifoLedger.compute(List.of(buy(1, "2025-01-01", "10", "100")));

        assertNumber("10", result.lots().get(0).pendingQuantity());
        assertTrue(result.consumedBy(99).isEmpty());
        assertNumber("0", result.realizedGain(99));
    }

    @Test
    void theGainIsReportedWithSixDecimals() {
        FifoLedger.Result result = FifoLedger.compute(List.of(
                buy(1, "2025-01-01", "3", "100.123456"), sell(2, "2025-02-01", "3", "100.5")));

        assertEquals(6, result.realizedGain(2).scale());
        assertNumber("1.129632", result.realizedGain(2));        // (100,5 - 100,123456) x 3
    }
}
