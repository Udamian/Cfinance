package com.cfinance.backend.valoracion;

import static com.cfinance.backend.valoracion.ValuationTestData.buy;
import static com.cfinance.backend.valoracion.ValuationTestData.holding;
import static com.cfinance.backend.valoracion.ValuationTestData.prices;
import static com.cfinance.backend.valoracion.ValuationTestData.sell;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Casos resueltos a mano de la evolución diaria (documento v2.0, sección 10). */
class EvolutionCalculatorTest {

    private static final LocalDate NEVER = LocalDate.parse("2999-01-01");

    private static void assertNumber(String expected, BigDecimal actual) {
        assertEquals(0, new BigDecimal(expected).compareTo(actual), "esperado " + expected + " pero fue " + actual);
    }

    private static LocalDate date(String iso) {
        return LocalDate.parse(iso);
    }

    private static List<EvolutionCalculator.Point> run(List<Holding> holdings, String to) {
        return EvolutionCalculator.compute(holdings, d -> BigDecimal.ZERO, date(to));
    }

    @Test
    void thereIsOnePointPerCalendarDayAndWeekendsUseTheLastClose() {
        // Compra el jueves 2; cierres el jueves, el viernes y el lunes; sábado y domingo repiten el del viernes.
        List<EvolutionCalculator.Point> points = run(List.of(
                holding("A", prices("2025-01-02=100", "2025-01-03=110", "2025-01-06=105"), buy(1, "2025-01-02", "10", "1000"))),
                "2025-01-06");

        assertEquals(5, points.size());
        assertEquals(date("2025-01-02"), points.get(0).date());
        assertNumber("1000", points.get(0).investments());
        assertNumber("0", points.get(0).gain());
        assertNumber("1100", points.get(1).investments());
        assertNumber("100", points.get(1).gain());
        assertNumber("1100", points.get(2).investments());            // sábado
        assertNumber("1100", points.get(3).investments());            // domingo
        assertNumber("1050", points.get(4).investments());
        assertNumber("50", points.get(4).gain());
    }

    @Test
    void aNewContributionDoesNotLookLikeReturn() {
        // El día 6 se compran 5 más por 520 (a 104): el valor sube a 1575, el coste a 1520 y la ganancia es 55.
        List<EvolutionCalculator.Point> points = run(List.of(
                holding("A", prices("2025-01-02=100", "2025-01-03=110", "2025-01-06=105"),
                        buy(1, "2025-01-02", "10", "1000"), buy(2, "2025-01-06", "5", "520"))),
                "2025-01-06");

        EvolutionCalculator.Point before = points.get(3);
        EvolutionCalculator.Point last = points.get(4);
        assertNumber("100", before.gain());
        assertNumber("1000", before.cost());
        assertNumber("1575", last.investments());
        assertNumber("1520", last.cost());
        assertNumber("55", last.gain());
    }

    @Test
    void cashIsAddedToThePatrimonyButNotToTheGain() {
        List<EvolutionCalculator.Point> points = EvolutionCalculator.compute(
                List.of(holding("A", prices("2025-01-02=100", "2025-01-03=110"), buy(1, "2025-01-02", "10", "1000"))),
                d -> d.isBefore(date("2025-01-03")) ? BigDecimal.ZERO : new BigDecimal("200"),
                date("2025-01-03"));

        assertNumber("1000", points.get(0).patrimony());
        assertNumber("0", points.get(0).cash());
        assertNumber("1300", points.get(1).patrimony());              // 1100 + 200
        assertNumber("100", points.get(1).gain());
    }

    @Test
    void aSoldPositionStopsCountingItsValueAndItsCost() {
        List<EvolutionCalculator.Point> points = run(List.of(
                holding("A", prices("2025-01-02=100", "2025-01-03=110", "2025-01-04=120"),
                        buy(1, "2025-01-02", "10", "1000"), sell(2, "2025-01-03", "10"))),
                "2025-01-04");

        assertNumber("1000", points.get(0).investments());
        assertNumber("0", points.get(1).investments());
        assertNumber("0", points.get(1).cost());
        assertNumber("0", points.get(2).gain());
    }

    @Test
    void severalInstrumentsAddUp() {
        List<EvolutionCalculator.Point> points = run(List.of(
                holding("A", prices("2025-01-02=100", "2025-01-03=110"), buy(1, "2025-01-02", "10", "1000")),
                holding("B", prices("2025-01-02=20", "2025-01-03=18"), buy(2, "2025-01-03", "50", "950"))),
                "2025-01-03");

        assertNumber("1000", points.get(0).investments());
        assertNumber("1000", points.get(0).cost());
        assertNumber("2000", points.get(1).investments());           // 1100 + 50 * 18
        assertNumber("1950", points.get(1).cost());
        assertNumber("50", points.get(1).gain());
    }

    @Test
    void aDayWithoutAnyCloseYetCountsAtCostSoItAddsNoGainOrLoss() {
        List<EvolutionCalculator.Point> points = run(List.of(
                holding("A", prices("2025-01-03=60"), buy(1, "2025-01-02", "10", "500"))), "2025-01-03");

        assertNumber("500", points.get(0).investments());
        assertNumber("0", points.get(0).gain());
        assertNumber("600", points.get(1).investments());
    }

    @Test
    void thereIsNothingToShowWithoutTradesOrBeforeTheFirstOne() {
        assertTrue(run(List.of(), "2025-01-03").isEmpty());
        assertTrue(run(List.of(holding("A", prices("2025-01-10=100"), buy(1, "2025-01-10", "1", "100"))), "2025-01-03").isEmpty());
        assertTrue(EvolutionCalculator.compute(List.of(), d -> BigDecimal.ZERO, NEVER).isEmpty());
    }
}
