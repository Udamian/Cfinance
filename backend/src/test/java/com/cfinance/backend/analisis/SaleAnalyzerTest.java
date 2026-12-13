package com.cfinance.backend.analisis;

import static com.cfinance.backend.analisis.TestSeries.assertFraction;
import static com.cfinance.backend.analisis.TestSeries.date;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.cfinance.backend.analisis.AnalysisNote.Code;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

/**
 * Casos resueltos a mano de la revisión de una venta. Venta de 10 unidades el 2025-07-30 por 1.210 (a 121),
 * con la serie de {@link PurchaseAnalyzerTest}.
 */
class SaleAnalyzerTest {

    private static final PriceSeries SERIES = TestSeries.of(
            "2024-06-30=100", "2024-12-31=120", "2025-03-31=80", "2025-06-30=110",
            "2025-07-30=121", "2025-08-15=77", "2025-09-30=99", "2026-06-30=132");

    private static final BigDecimal TEN = new BigDecimal("10");
    private static final BigDecimal PROCEEDS = new BigDecimal("1210");

    @Test
    void exitContextUsesOnlyDataUpToTheSale() {
        SaleAnalysis analysis = SaleAnalyzer.analyze(SERIES, date("2025-07-30"), date("2026-06-30"), TEN, PROCEEDS);

        // Ventana 2024-07-30 a 2025-07-30: 120, 80, 110, 121. Media 107,75; mínimo 80; máximo 121 (el de la venta).
        EntryContext context = analysis.context().orElseThrow();
        assertFraction("0.12296984", context.positionVsMean());    // 121 / 107,75 - 1
        assertFraction("1", context.positionInRange());
        assertFraction("0", context.distanceToMax());
        assertTrue(context.complete());
        assertEquals(0, new BigDecimal("121").compareTo(analysis.exitClose()));
    }

    @Test
    void thePriceAfterTheSaleIsReportedWithoutJudgement() {
        SaleAnalysis analysis = SaleAnalyzer.analyze(SERIES, date("2025-07-30"), date("2026-06-30"), TEN, PROCEEDS);

        // 1 mes (2025-08-30, sin cotización): cierre del 08-15 = 77. 3 meses (2025-10-30): cierre del 09-30 = 99.
        assertFraction("-0.36363636", analysis.horizons().get(0).returnFraction());   // 77 / 121 - 1
        assertFraction("-0.18181818", analysis.horizons().get(1).returnFraction());   // 99 / 121 - 1
        assertFalse(analysis.horizons().get(2).available());                          // 12 meses: 2026-07-30
        assertTrue(analysis.notes().stream().anyMatch(n -> n.code() == Code.CIERRE_ANTERIOR_USADO));
    }

    @Test
    void whatWasSoldWouldBeWorthMoreOrLessIfHeld() {
        SaleAnalysis analysis = SaleAnalyzer.analyze(SERIES, date("2025-07-30"), date("2026-06-30"), TEN, PROCEEDS);

        assertEquals(0, new BigDecimal("1320").compareTo(analysis.valueIfHeld()));    // 10 x 132
        assertEquals(0, new BigDecimal("110").compareTo(analysis.difference()));       // 1.320 - 1.210
        assertEquals(date("2026-06-30"), analysis.valueCloseDate());
        assertEquals(6, analysis.valueIfHeld().scale());
    }

    @Test
    void ifThePriceFellTheDifferenceIsNegative() {
        // Valoración el 2025-09-30: cierre 99. 10 x 99 = 990 frente a 1.210 cobrados.
        SaleAnalysis analysis = SaleAnalyzer.analyze(SERIES, date("2025-07-30"), date("2025-09-30"), TEN, PROCEEDS);

        assertEquals(0, new BigDecimal("990").compareTo(analysis.valueIfHeld()));
        assertEquals(0, new BigDecimal("-220").compareTo(analysis.difference()));
    }

    @Test
    void aValuationDayWithoutQuoteUsesThePreviousCloseAndSaysSo() {
        // 2025-08-20 no cotiza: vale el cierre del 08-15 (77).
        SaleAnalysis analysis = SaleAnalyzer.analyze(SERIES, date("2025-07-30"), date("2025-08-20"), TEN, PROCEEDS);

        assertEquals(date("2025-08-15"), analysis.valueCloseDate());
        assertEquals(0, new BigDecimal("770").compareTo(analysis.valueIfHeld()));
        assertTrue(analysis.notes().stream().anyMatch(n -> n.detail().startsWith("valoración:")));
    }

    @Test
    void notesTalkAboutTheExitNotTheEntry() {
        // 2025-07-05 es sábado: se usa el cierre del viernes 07-04.
        PriceSeries series = TestSeries.of("2024-07-05=100", "2025-07-04=110", "2025-07-09=111");

        SaleAnalysis analysis = SaleAnalyzer.analyze(series, date("2025-07-05"), date("2025-07-09"), TEN, PROCEEDS);

        assertTrue(analysis.notes().stream().anyMatch(n -> n.detail().startsWith("salida: cierre de 2025-07-04")),
                analysis.notes().toString());
        assertFalse(analysis.notes().stream().anyMatch(n -> n.detail().startsWith("entrada")));
    }

    @Test
    void theExitContextNeverSeesLaterPrices() {
        PriceSeries altered = TestSeries.of(
                "2024-06-30=100", "2024-12-31=120", "2025-03-31=80", "2025-06-30=110",
                "2025-07-30=121", "2025-08-15=9999", "2026-06-30=1");

        SaleAnalysis original = SaleAnalyzer.analyze(SERIES, date("2025-07-30"), date("2026-06-30"), TEN, PROCEEDS);
        SaleAnalysis changed = SaleAnalyzer.analyze(altered, date("2025-07-30"), date("2026-06-30"), TEN, PROCEEDS);

        assertEquals(original.context(), changed.context());
        assertEquals(original.exitClose(), changed.exitClose());
    }

    @Test
    void aValuationBeforeTheSaleIsRejected() {
        assertThrows(IllegalArgumentException.class,
                () -> SaleAnalyzer.analyze(SERIES, date("2025-07-30"), date("2025-07-29"), TEN, PROCEEDS));
    }
}
