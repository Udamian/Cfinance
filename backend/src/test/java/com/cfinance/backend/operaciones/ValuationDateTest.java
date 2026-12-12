package com.cfinance.backend.operaciones;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class ValuationDateTest {

    private static ExistingTrade buy(String quantity) {
        return new ExistingTrade(1L, LocalDate.parse("2025-01-01"), TradeType.BUY, new BigDecimal(quantity), BigDecimal.ONE);
    }

    private static ExistingTrade sell(String quantity) {
        return new ExistingTrade(2L, LocalDate.parse("2025-02-01"), TradeType.SELL, new BigDecimal(quantity), BigDecimal.ONE);
    }

    private static LocalDate d(String iso) {
        return LocalDate.parse(iso);
    }

    @Test
    void withOneInstrumentItIsItsLastPriceDate() {
        Optional<LocalDate> date = ValuationDate.compute("A", Map.of("A", List.of(buy("1"))), Map.of("A", d("2026-06-30")));

        assertEquals(Optional.of(d("2026-06-30")), date);
    }

    @Test
    void itIsTheEarliestLastDateOfTheOpenPositions() {
        Optional<LocalDate> date = ValuationDate.compute("A",
                Map.of("A", List.of(buy("1")), "B", List.of(buy("1"))),
                Map.of("A", d("2026-06-30"), "B", d("2026-06-26")));

        assertEquals(Optional.of(d("2026-06-26")), date);
    }

    @Test
    void aClosedPositionDoesNotHoldBackTheDate() {
        Optional<LocalDate> date = ValuationDate.compute("A",
                Map.of("A", List.of(buy("1")), "B", List.of(buy("2"), sell("2"))),
                Map.of("A", d("2026-06-30"), "B", d("2026-01-02")));

        assertEquals(Optional.of(d("2026-06-30")), date);
    }

    @Test
    void theReviewedInstrumentAlwaysCountsEvenIfItsPositionIsClosed() {
        Optional<LocalDate> date = ValuationDate.compute("B",
                Map.of("A", List.of(buy("1")), "B", List.of(buy("2"), sell("2"))),
                Map.of("A", d("2026-06-30"), "B", d("2026-01-02")));

        assertEquals(Optional.of(d("2026-01-02")), date);
    }

    @Test
    void anInstrumentWithoutPricesIsIgnored() {
        Optional<LocalDate> date = ValuationDate.compute("A",
                Map.of("A", List.of(buy("1")), "B", List.of(buy("1"))),
                Map.of("A", d("2026-06-30")));

        assertEquals(Optional.of(d("2026-06-30")), date);
    }

    @Test
    void withoutAnyPriceThereIsNoDate() {
        assertTrue(ValuationDate.compute("A", Map.of("A", List.of(buy("1"))), Map.of()).isEmpty());
    }
}
