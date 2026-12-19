package com.cfinance.backend.escenarios;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.cfinance.backend.analisis.PriceSeries;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.IntToDoubleFunction;
import org.junit.jupiter.api.Test;

class ScenarioCalculatorTest {

    /** Un cierre por día natural desde {@code start}; el precio lo da la función del número de día. */
    private static PriceSeries daily(String start, int days, IntToDoubleFunction price) {
        Map<LocalDate, BigDecimal> closes = new LinkedHashMap<>();
        LocalDate first = LocalDate.parse(start);
        for (int i = 0; i < days; i++) {
            closes.put(first.plusDays(i), BigDecimal.valueOf(price.applyAsDouble(i)));
        }
        return PriceSeries.of(closes);
    }

    private static void assertValue(String expected, BigDecimal actual) {
        assertEquals(0, new BigDecimal(expected).compareTo(actual), "esperado " + expected + " pero fue " + actual);
    }

    private static void assertClose(double expected, double actual) {
        assertTrue(Math.abs(expected - actual) < 1e-12, "esperado " + expected + " pero fue " + actual);
    }

    @Test
    void aFlatSeriesGivesZeroEverywhere() {
        ScenarioStats stats = ScenarioCalculator.compute(daily("2020-01-01", 800, i -> 100), 3);

        assertTrue(stats.enough());
        ScenarioStats.Distribution d = stats.distribution();
        assertValue("0", d.min());
        assertValue("0", d.p10());
        assertValue("0", d.median());
        assertValue("0", d.p90());
        assertValue("0", d.max());
        assertValue("0", d.negativeShare());
        assertEquals(1, d.bins().size());
        assertEquals(stats.windows(), d.bins().get(0).count());
        assertValue("0", stats.risk().annualVolatility());
        assertValue("0", stats.risk().worstDrawdown());
    }

    @Test
    void aStepDownIsSeenByTheWindowsThatCrossIt() {
        // 500 días a 100 y después a 50: toda ventana que cruza el escalón pierde un 50 %.
        PriceSeries series = daily("2020-01-01", 1000, i -> i < 500 ? 100 : 50);

        ScenarioStats stats = ScenarioCalculator.compute(series, 1);

        ScenarioStats.Distribution d = stats.distribution();
        assertValue("-0.5", d.min());
        assertValue("0", d.max());
        assertTrue(d.negativeShare().doubleValue() > 0 && d.negativeShare().doubleValue() < 0.1, d.negativeShare().toString());
        assertValue("-0.5", stats.risk().worstDrawdown());
        // La volatilidad sale de un único salto diario de -50 %.
        assertTrue(stats.risk().annualVolatility().doubleValue() > 0);
    }

    @Test
    void windowsNeedTheWholeHorizonInsideTheSeries() {
        // Del 2020-01-01 al 2021-01-01 (367 días): con horizonte de 12 meses solo el primer día tiene ventana completa.
        double[] results = ScenarioCalculator.windowResults(daily("2020-01-01", 367, i -> 100 + i), 12);

        assertEquals(1, results.length);
        assertEquals(1, ScenarioCalculator.windowResults(daily("2020-01-01", 367, i -> 100), 12).length);
        // Con horizonte de 1 mes: cada día hasta el 1 de diciembre incluido (2020 es bisiesto).
        assertEquals(336, ScenarioCalculator.windowResults(daily("2020-01-01", 367, i -> 100), 1).length);
    }

    @Test
    void withFewerWindowsThanTheMinimumTheDistributionIsNotShown() {
        ScenarioStats stats = ScenarioCalculator.compute(daily("2020-01-01", 300, i -> 100 + i), 3);

        assertFalse(stats.enough());
        assertNull(stats.distribution());
        assertTrue(stats.windows() < ScenarioCalculator.MIN_WINDOWS);
        assertNotNull(stats.risk()); // el riesgo se informa aunque no haya ventanas suficientes
    }

    @Test
    void theSampleQualityIsReported() {
        ScenarioStats stats = ScenarioCalculator.compute(daily("2020-01-01", 730, i -> 100 + i), 12);

        assertValue("2.0", stats.yearsOfHistory());
        assertEquals(1, stats.independentWindows());
        assertTrue(stats.shortHistory());
        assertFalse(ScenarioCalculator.compute(daily("2010-01-01", 2200, i -> 100 + i), 12).shortHistory());
    }

    @Test
    void quantilesInterpolateBetweenNeighbours() {
        double[] sorted = new double[101];
        for (int i = 0; i <= 100; i++) {
            sorted[i] = i / 100.0;
        }
        assertClose(0.10, ScenarioCalculator.quantile(sorted, 0.10));
        assertClose(0.50, ScenarioCalculator.quantile(sorted, 0.50));
        assertClose(0.25, ScenarioCalculator.quantile(new double[] {0.1, 0.2, 0.3, 0.4}, 0.5));
    }

    @Test
    void binsAreAlignedSoThatZeroIsAnEdge() {
        List<ScenarioStats.Bin> bins = ScenarioCalculator.bins(new double[] {-0.03, -0.005, 0.0, 0.015, 0.02});

        assertValue("-0.03", bins.get(0).from());
        assertValue("0.03", bins.get(bins.size() - 1).to());
        assertTrue(bins.stream().anyMatch(b -> b.from().signum() == 0), "el 0 % es el borde de un tramo");
        assertEquals(5, bins.stream().mapToInt(ScenarioStats.Bin::count).sum());
        // -0.03 en el primer tramo; -0.005 en [-0.01, 0); 0.0 y 0.015 en [0, 0.01) y [0.01, 0.02); 0.02 en [0.02, 0.03).
        assertEquals(1, bins.get(0).count());
        assertEquals(1, bins.stream().filter(b -> b.from().signum() == 0).findFirst().orElseThrow().count());
        assertEquals(1, bins.get(bins.size() - 1).count());
    }

    @Test
    void thePercentileIsTheShareOfWindowsAtOrBelow() {
        double[] windows = {-0.1, 0.0, 0.1, 0.2};

        assertEquals(75, ScenarioCalculator.percentileOf(windows, 0.1));
        assertEquals(0, ScenarioCalculator.percentileOf(windows, -0.2));
        assertEquals(100, ScenarioCalculator.percentileOf(windows, 0.5));
    }
}
