package com.cfinance.backend.valoracion;

import static com.cfinance.backend.valoracion.ValuationTestData.buy;
import static com.cfinance.backend.valoracion.ValuationTestData.holding;
import static com.cfinance.backend.valoracion.ValuationTestData.prices;
import static com.cfinance.backend.valoracion.ValuationTestData.sell;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Casos resueltos a mano de la valoración de posiciones (documento v2.0, sección 10). */
class PositionsCalculatorTest {

    private static void assertNumber(String expected, BigDecimal actual) {
        assertEquals(0, new BigDecimal(expected).compareTo(actual), "esperado " + expected + " pero fue " + actual);
    }

    /** A llega hasta el 30 de junio; B solo hasta el 27, así que B marca la fecha de valoración. */
    private static List<Holding> twoInstruments() {
        return List.of(
                holding("A", prices("2025-01-10=100", "2025-06-30=120"), buy(1, "2025-01-10", "10", "1000")),
                holding("B", prices("2025-02-03=100", "2025-06-27=90"), buy(2, "2025-02-03", "5", "500")));
    }

    @Test
    void theValuationDateIsTheEarliestLastPriceDateOfTheOpenPositions() {
        Valuation valuation = PositionsCalculator.compute(twoInstruments());

        assertEquals(LocalDate.parse("2025-06-27"), valuation.valuationDate());
    }

    @Test
    void positionsAreValuedWithTheCloseOfThatDateAndTheirCost() {
        Valuation valuation = PositionsCalculator.compute(twoInstruments());

        assertEquals(2, valuation.positions().size());
        Valuation.Position a = valuation.positions().get(0);          // la de más valor va primero
        Valuation.Position b = valuation.positions().get(1);
        assertEquals("A", a.isin());
        assertNumber("1000", a.value());                              // 10 * 100 (último cierre hasta el 27)
        assertNumber("1000", a.cost());
        assertNumber("0", a.gain());
        assertNumber("0", a.returnFraction());
        assertEquals("B", b.isin());
        assertNumber("450", b.value());                               // 5 * 90
        assertNumber("500", b.cost());
        assertNumber("-50", b.gain());
        assertNumber("-0.1", b.returnFraction());

        assertNumber("1450", valuation.value());
        assertNumber("1500", valuation.cost());
        assertNumber("-50", valuation.gain());
        assertNumber("-0.03333333", valuation.returnFraction());
    }

    @Test
    void itSaysWhichInstrumentHoldsTheDateBackAndWhichUsedAPreviousClose() {
        Valuation valuation = PositionsCalculator.compute(twoInstruments());

        Valuation.Position a = valuation.positions().get(0);
        Valuation.Position b = valuation.positions().get(1);
        assertFalse(a.limitsValuationDate());
        assertTrue(a.previousCloseUsed());
        assertEquals(LocalDate.parse("2025-01-10"), a.closeDate());
        assertEquals(LocalDate.parse("2025-06-30"), a.lastPriceDate());
        assertTrue(b.limitsValuationDate());
        assertFalse(b.previousCloseUsed());
    }

    @Test
    void whenAllInstrumentsEndOnTheSameDayNoneIsHoldingTheDateBack() {
        Valuation valuation = PositionsCalculator.compute(List.of(
                holding("A", prices("2025-01-10=100", "2025-06-30=120"), buy(1, "2025-01-10", "10", "1000")),
                holding("B", prices("2025-02-03=100", "2025-06-30=90"), buy(2, "2025-02-03", "5", "500"))));

        assertTrue(valuation.positions().stream().noneMatch(Valuation.Position::limitsValuationDate));
    }

    @Test
    void closedPositionsDoNotCountNorMoveTheValuationDate() {
        List<Holding> holdings = new java.util.ArrayList<>(twoInstruments());
        holdings.add(holding("C", prices("2025-01-10=10", "2025-03-01=12"),
                buy(3, "2025-01-10", "5", "50"), sell(4, "2025-03-01", "5")));

        Valuation valuation = PositionsCalculator.compute(holdings);

        assertEquals(LocalDate.parse("2025-06-27"), valuation.valuationDate());
        assertEquals(2, valuation.positions().size());
    }

    @Test
    void aPartiallySoldPositionKeepsOnlyTheCostOfWhatIsLeft() {
        Valuation valuation = PositionsCalculator.compute(List.of(
                holding("A", prices("2025-01-10=100", "2025-06-30=120"),
                        buy(1, "2025-01-10", "10", "1000"), sell(2, "2025-03-01", "4"))));

        Valuation.Position a = valuation.positions().get(0);
        assertNumber("6", a.quantity());
        assertNumber("720", a.value());                               // 6 * 120
        assertNumber("600", a.cost());                                // 1000 * 6 / 10
        assertNumber("120", a.gain());
        assertNumber("0.2", a.returnFraction());
    }

    @Test
    void tradesAfterTheValuationDateDoNotCountYetAndAreReported() {
        // El lunes 30 se compra más de A y D solo existe desde esa fecha, pero B llega hasta el 27.
        Valuation valuation = PositionsCalculator.compute(List.of(
                holding("A", prices("2025-01-10=100", "2025-06-30=120"),
                        buy(1, "2025-01-10", "10", "1000"), buy(5, "2025-06-30", "2", "240")),
                holding("B", prices("2025-02-03=100", "2025-06-27=90"), buy(2, "2025-02-03", "5", "500")),
                holding("D", prices("2025-06-30=50"), buy(6, "2025-06-30", "1", "50"))));

        assertEquals(LocalDate.parse("2025-06-27"), valuation.valuationDate());
        assertEquals(2, valuation.positions().size());                // D todavía no existe ese día
        assertNumber("10", valuation.positions().get(0).quantity());
        assertEquals(2, valuation.tradesAfterValuationDate());
    }

    @Test
    void anInstrumentWithoutPricesIsListedAndDoesNotBreakTheValuation() {
        Valuation valuation = PositionsCalculator.compute(List.of(
                holding("A", prices("2025-01-10=100", "2025-06-30=120"), buy(1, "2025-01-10", "10", "1000")),
                holding("Z", prices(), buy(2, "2025-02-03", "5", "500"))));

        assertEquals(List.of("Z"), valuation.withoutPrices());
        assertEquals(1, valuation.positions().size());
        assertEquals(LocalDate.parse("2025-06-30"), valuation.valuationDate());
    }

    @Test
    void withoutOpenPositionsThereIsNoValuationDate() {
        Valuation valuation = PositionsCalculator.compute(List.of(
                holding("C", prices("2025-01-10=10"), buy(3, "2025-01-10", "5", "50"), sell(4, "2025-01-20", "5"))));

        assertNull(valuation.valuationDate());
        assertTrue(valuation.positions().isEmpty());
        assertNull(valuation.returnFraction());
        assertNumber("0", valuation.value());
    }
}
