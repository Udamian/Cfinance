package com.cfinance.backend.valoracion;

import static com.cfinance.backend.valoracion.ValuationTestData.buy;
import static com.cfinance.backend.valoracion.ValuationTestData.sell;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Casos resueltos a mano del coste de los lotes abiertos. */
class CostBasisTest {

    private static void assertNumber(String expected, BigDecimal actual) {
        assertEquals(0, new BigDecimal(expected).compareTo(actual), "esperado " + expected + " pero fue " + actual);
    }

    private static LocalDate date(String iso) {
        return LocalDate.parse(iso);
    }

    @Test
    void aSaleRemovesTheCostOfTheOldestLotFirst() {
        // 10 por 1000 y 5 por 650; se venden 12: el primer lote entero y 2 de 5 del segundo (quedan 3 de 5).
        List<CostBasis.State> steps = CostBasis.steps(List.of(
                buy(1, "2025-01-10", "10", "1000"),
                buy(2, "2025-02-10", "5", "650"),
                sell(3, "2025-03-10", "12")));

        assertEquals(3, steps.size());
        assertNumber("10", steps.get(0).quantity());
        assertNumber("1000", steps.get(0).cost());
        assertNumber("15", steps.get(1).quantity());
        assertNumber("1650", steps.get(1).cost());
        assertNumber("3", steps.get(2).quantity());
        assertNumber("390", steps.get(2).cost());                    // 650 * 3 / 5
    }

    @Test
    void aPartiallySoldLotKeepsTheFractionOfItsCost() {
        List<CostBasis.State> steps = CostBasis.steps(List.of(buy(1, "2025-01-10", "3", "100"), sell(2, "2025-01-20", "1")));

        assertNumber("66.666667", steps.get(1).cost());                // 100 * 2 / 3
        assertEquals(6, steps.get(1).cost().scale());
    }

    @Test
    void sellingEverythingLeavesNoQuantityAndNoCost() {
        List<CostBasis.State> steps = CostBasis.steps(List.of(buy(1, "2025-01-10", "3", "100"), sell(2, "2025-01-20", "3")));

        assertNumber("0", steps.get(1).quantity());
        assertNumber("0", steps.get(1).cost());
    }

    @Test
    void aBuyAndASaleOnTheSameDayLeaveOneStepWithTheFinalState() {
        // La venta (id menor) se escribió antes, pero las compras del día cuentan primero.
        List<CostBasis.State> steps = CostBasis.steps(List.of(sell(1, "2025-01-10", "4"), buy(2, "2025-01-10", "10", "1000")));

        assertEquals(1, steps.size());
        assertNumber("6", steps.get(0).quantity());
        assertNumber("600", steps.get(0).cost());
    }

    @Test
    void atReturnsTheStateAtTheEndOfTheDayOrNothingBeforeTheFirstMovement() {
        List<CostBasis.State> steps = CostBasis.steps(List.of(buy(1, "2025-01-10", "10", "1000"), buy(2, "2025-02-10", "5", "650")));

        assertNumber("0", CostBasis.at(steps, date("2025-01-09")).quantity());
        assertNumber("10", CostBasis.at(steps, date("2025-01-10")).quantity());
        assertNumber("10", CostBasis.at(steps, date("2025-02-09")).quantity());
        assertNumber("15", CostBasis.at(steps, date("2025-02-10")).quantity());
        assertNumber("1650", CostBasis.at(steps, date("2030-01-01")).cost());
        assertNumber("0", CostBasis.at(List.of(), date("2025-01-01")).quantity());
    }

    @Test
    void aSaleAboveWhatWasBoughtIsRejected() {
        assertThrows(IllegalStateException.class,
                () -> CostBasis.steps(List.of(buy(1, "2025-01-10", "3", "100"), sell(2, "2025-01-20", "4"))));
    }
}
