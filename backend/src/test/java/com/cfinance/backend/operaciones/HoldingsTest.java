package com.cfinance.backend.operaciones;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

class HoldingsTest {

    private static ExistingTrade trade(Long id, String date, TradeType type, String quantity) {
        return new ExistingTrade(id, LocalDate.parse(date), type, new BigDecimal(quantity), BigDecimal.ONE);
    }

    @Test
    void noShortfallWhenEverySaleIsCovered() {
        assertTrue(Holdings.firstShortfall(List.of(
                trade(1L, "2025-01-01", TradeType.BUY, "10"),
                trade(2L, "2025-02-01", TradeType.SELL, "4"),
                trade(3L, "2025-03-01", TradeType.SELL, "6"))).isEmpty());
    }

    @Test
    void theOrderOfTheListDoesNotMatter() {
        assertTrue(Holdings.firstShortfall(List.of(
                trade(3L, "2025-03-01", TradeType.SELL, "6"),
                trade(2L, "2025-02-01", TradeType.SELL, "4"),
                trade(1L, "2025-01-01", TradeType.BUY, "10"))).isEmpty());
    }

    @Test
    void reportsTheFirstDateWithANegativeBalance() {
        Holdings.Shortfall shortfall = Holdings.firstShortfall(List.of(
                trade(1L, "2025-01-01", TradeType.BUY, "10"),
                trade(2L, "2025-02-01", TradeType.SELL, "11"),
                trade(3L, "2025-03-01", TradeType.SELL, "5"))).orElseThrow();

        assertEquals(LocalDate.parse("2025-02-01"), shortfall.date());
        assertEquals(0, new BigDecimal("-1").compareTo(shortfall.balance()));
    }

    @Test
    void aTradeWithoutIdSortsAfterTheOthersOfItsDay() {
        // La venta nueva (sin id) del mismo día que la compra se ordena después y queda cubierta.
        assertTrue(Holdings.firstShortfall(List.of(
                trade(null, "2025-01-01", TradeType.SELL, "10"),
                trade(1L, "2025-01-01", TradeType.BUY, "10"))).isEmpty());
    }

    @Test
    void heldOnCountsEverythingUpToAndIncludingTheDate() {
        List<ExistingTrade> trades = List.of(
                trade(1L, "2025-01-01", TradeType.BUY, "10"),
                trade(2L, "2025-02-01", TradeType.SELL, "4"),
                trade(3L, "2025-03-01", TradeType.BUY, "100"));

        assertEquals(0, new BigDecimal("10").compareTo(Holdings.heldOn(trades, LocalDate.parse("2025-01-31"))));
        assertEquals(0, new BigDecimal("6").compareTo(Holdings.heldOn(trades, LocalDate.parse("2025-02-01"))));
        assertEquals(0, new BigDecimal("0").compareTo(Holdings.heldOn(trades, LocalDate.parse("2024-12-31"))));
    }
}
