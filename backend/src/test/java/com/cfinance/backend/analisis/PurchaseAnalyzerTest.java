package com.cfinance.backend.analisis;

import static com.cfinance.backend.analisis.TestSeries.assertFraction;
import static com.cfinance.backend.analisis.TestSeries.date;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.cfinance.backend.analisis.AnalysisNote.Code;
import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** Casos resueltos a mano de la revisión de una compra (documento v2.0, sección 11). */
class PurchaseAnalyzerTest {

    /** Compra el 2025-06-30 a 110. */
    private static final PriceSeries SERIES = TestSeries.of(
            "2024-06-30=100", "2024-12-31=120", "2025-03-31=80", "2025-06-30=110",
            "2025-07-30=121", "2025-08-15=77", "2025-09-30=99", "2026-06-30=132");

    private static boolean hasNote(PurchaseAnalysis analysis, Code code) {
        return analysis.notes().stream().anyMatch(note -> note.code() == code);
    }

    @Test
    void fullReviewWhenAllHorizonsHaveFinished() {
        PurchaseAnalysis analysis = PurchaseAnalyzer.analyze(SERIES, date("2025-06-30"), date("2026-06-30"));

        assertEquals(0, new BigDecimal("110").compareTo(analysis.entryClose()));
        assertEquals(date("2025-06-30"), analysis.entryCloseDate());

        EntryContext context = analysis.context().orElseThrow();
        assertFraction("0.07317073", context.positionVsMean());
        assertFraction("0.75", context.positionInRange());
        assertFraction("-0.08333333", context.distanceToMax());
        assertEquals(12, context.months());

        assertEquals(3, analysis.horizons().size());
        assertFraction("0.1", analysis.horizons().get(0).returnFraction());    // 121 / 110 - 1
        assertFraction("-0.1", analysis.horizons().get(1).returnFraction());   // 99 / 110 - 1
        assertFraction("0.2", analysis.horizons().get(2).returnFraction());    // 132 / 110 - 1
        assertEquals(date("2025-07-30"), analysis.horizons().get(0).targetDate());
        assertEquals(date("2026-06-30"), analysis.horizons().get(2).targetDate());

        assertFraction("-0.3", analysis.worstDrawdown());                      // 77 / 110 - 1
        assertTrue(analysis.worstDrawdownComplete());
        assertTrue(analysis.notes().isEmpty());
    }

    @Test
    void horizonsThatHaveNotFinishedAreNotAvailable() {
        PurchaseAnalysis analysis = PurchaseAnalyzer.analyze(SERIES, date("2025-06-30"), date("2025-10-15"));

        assertTrue(analysis.horizons().get(0).available());
        assertTrue(analysis.horizons().get(1).available());
        assertFalse(analysis.horizons().get(2).available());
        assertEquals(date("2026-06-30"), analysis.horizons().get(2).targetDate());
        assertEquals(null, analysis.horizons().get(2).returnFraction());
    }

    @Test
    void worstDrawdownIsPartialWhileTheTwelveMonthsAreRunning() {
        PurchaseAnalysis analysis = PurchaseAnalyzer.analyze(SERIES, date("2025-06-30"), date("2025-10-15"));

        assertFraction("-0.3", analysis.worstDrawdown());
        assertFalse(analysis.worstDrawdownComplete());
    }

    @Test
    void aHorizonBecomesAvailableOnItsTargetDate() {
        assertTrue(PurchaseAnalyzer.analyze(SERIES, date("2025-06-30"), date("2025-07-30"))
                .horizons().get(0).available());
        assertFalse(PurchaseAnalyzer.analyze(SERIES, date("2025-06-30"), date("2025-07-29"))
                .horizons().get(0).available());
    }

    @Test
    void valuingOnThePurchaseDayLeavesEverythingPending() {
        PurchaseAnalysis analysis = PurchaseAnalyzer.analyze(SERIES, date("2025-06-30"), date("2025-06-30"));

        assertTrue(analysis.horizons().stream().noneMatch(HorizonResult::available));
        assertFraction("0", analysis.worstDrawdown());
        assertFalse(analysis.worstDrawdownComplete());
    }

    @Test
    void worstDrawdownIsZeroWhenThePriceNeverFallsBelowTheEntry() {
        PriceSeries rising = TestSeries.of("2024-06-30=90", "2025-06-30=100", "2025-08-01=110", "2026-06-30=120");

        PurchaseAnalysis analysis = PurchaseAnalyzer.analyze(rising, date("2025-06-30"), date("2026-06-30"));

        assertFraction("0", analysis.worstDrawdown());
        assertTrue(analysis.worstDrawdownComplete());
    }

    @Test
    void purchaseOnADayWithoutQuoteUsesThePreviousCloseAndSaysSo() {
        // 2025-07-05 es sábado.
        PriceSeries series = TestSeries.of("2024-07-05=100", "2025-07-04=110");

        PurchaseAnalysis analysis = PurchaseAnalyzer.analyze(series, date("2025-07-05"), date("2025-07-05"));

        assertEquals(0, new BigDecimal("110").compareTo(analysis.entryClose()));
        assertEquals(date("2025-07-04"), analysis.entryCloseDate());
        assertFraction("0.04761905", analysis.context().orElseThrow().positionVsMean());  // 110 / 105 - 1
        assertTrue(hasNote(analysis, Code.CIERRE_ANTERIOR_USADO));
    }

    @Test
    void aHorizonOnADayWithoutQuoteUsesThePreviousCloseAndSaysSo() {
        PriceSeries series = TestSeries.of("2024-06-30=100", "2025-06-30=110", "2025-07-29=121");

        PurchaseAnalysis analysis = PurchaseAnalyzer.analyze(series, date("2025-06-30"), date("2025-08-01"));

        HorizonResult oneMonth = analysis.horizons().get(0);
        assertFraction("0.1", oneMonth.returnFraction());
        assertEquals(date("2025-07-29"), oneMonth.closeDate());
        assertTrue(oneMonth.usedPreviousClose());
        assertTrue(hasNote(analysis, Code.CIERRE_ANTERIOR_USADO));
        assertFalse(analysis.horizons().get(1).available());
    }

    @Test
    void aMonthLaterFromTheEndOfAMonthClampsToTheLastDay() {
        PriceSeries series = TestSeries.of("2024-01-31=100", "2025-01-31=110", "2025-02-28=121");

        PurchaseAnalysis analysis = PurchaseAnalyzer.analyze(series, date("2025-01-31"), date("2025-03-01"));

        HorizonResult oneMonth = analysis.horizons().get(0);
        assertEquals(date("2025-02-28"), oneMonth.targetDate());
        assertFalse(oneMonth.usedPreviousClose());
        assertFraction("0.1", oneMonth.returnFraction());
    }

    @Test
    void noNewSessionSinceThePurchaseMeansNoResultInsteadOfAFalseZero() {
        // La valoración es posterior al plazo, pero la serie no tiene ningún cierre nuevo.
        PriceSeries series = TestSeries.of("2024-06-30=100", "2025-06-30=110");

        PurchaseAnalysis analysis = PurchaseAnalyzer.analyze(series, date("2025-06-30"), date("2025-08-30"));

        assertFalse(analysis.horizons().get(0).available());
    }

    @Test
    void theContextAndTheEntryNeverChangeWhenLaterPricesChange() {
        Map<java.time.LocalDate, BigDecimal> altered = new LinkedHashMap<>();
        altered.put(date("2024-06-30"), new BigDecimal("100"));
        altered.put(date("2024-12-31"), new BigDecimal("120"));
        altered.put(date("2025-03-31"), new BigDecimal("80"));
        altered.put(date("2025-06-30"), new BigDecimal("110"));
        altered.put(date("2025-07-01"), new BigDecimal("9999"));
        altered.put(date("2025-08-15"), new BigDecimal("0.01"));
        altered.put(date("2026-06-30"), new BigDecimal("1"));

        PurchaseAnalysis original = PurchaseAnalyzer.analyze(SERIES, date("2025-06-30"), date("2026-06-30"));
        PurchaseAnalysis changed = PurchaseAnalyzer.analyze(PriceSeries.of(altered), date("2025-06-30"), date("2026-06-30"));

        assertEquals(original.context(), changed.context());
        assertEquals(original.entryClose(), changed.entryClose());
        assertFalse(original.horizons().equals(changed.horizons()));
    }

    @Test
    void partialContextIsReportedWithItsMonths() {
        PriceSeries series = TestSeries.of("2025-02-14=100", "2025-04-14=120", "2025-06-14=115");

        PurchaseAnalysis analysis = PurchaseAnalyzer.analyze(series, date("2025-06-14"), date("2025-06-14"));

        assertEquals(4, analysis.context().orElseThrow().months());
        assertTrue(analysis.notes().stream().anyMatch(
                n -> n.code() == Code.CONTEXTO_PARCIAL && n.detail().startsWith("4 ")));
    }

    @Test
    void contextIsOmittedWithLessThanThreeMonthsAndTheReviewContinues() {
        PriceSeries series = TestSeries.of("2025-04-14=100", "2025-06-14=110", "2025-07-14=121");

        PurchaseAnalysis analysis = PurchaseAnalyzer.analyze(series, date("2025-06-14"), date("2025-07-14"));

        assertTrue(analysis.context().isEmpty());
        assertTrue(hasNote(analysis, Code.CONTEXTO_OMITIDO));
        assertFraction("0.1", analysis.horizons().get(0).returnFraction());
    }

    @Test
    void backupDataBeforeTheBoundaryIsUsedAndNoted() {
        PriceSeries reference = TestSeries.of("2024-12-30=70", "2025-01-14=80");
        PriceSeries backup = TestSeries.of(
                "2024-01-02=48", "2024-01-14=50", "2024-06-28=60", "2024-12-30=69", "2025-01-14=999");
        PriceSeries spliced = PriceSeries.splice(reference, backup);

        PurchaseAnalysis analysis = PurchaseAnalyzer.analyze(spliced, date("2025-01-14"), date("2025-01-14"));

        // Ventana 2024-01-14 a 2025-01-14: 50, 60, 70, 80. Media 65; mínimo 50; máximo 80.
        EntryContext context = analysis.context().orElseThrow();
        assertEquals(12, context.months());
        assertFraction("0.23076923", context.positionVsMean());    // 80 / 65 - 1
        assertFraction("1", context.positionInRange());
        assertFraction("0", context.distanceToMax());
        assertTrue(analysis.notes().stream().anyMatch(
                n -> n.code() == Code.SERIE_RESPALDO && n.detail().contains("2024-12-30")));
    }

    @Test
    void noBackupNoteWhenTheWholeWindowIsInsideTheReference() {
        PriceSeries reference = TestSeries.of("2024-12-30=70", "2025-01-14=100", "2026-01-14=110");
        PriceSeries backup = TestSeries.of("2024-01-02=48");
        PriceSeries spliced = PriceSeries.splice(reference, backup);

        PurchaseAnalysis analysis = PurchaseAnalyzer.analyze(spliced, date("2026-01-14"), date("2026-01-14"));

        assertFalse(hasNote(analysis, Code.SERIE_RESPALDO));
    }

    @Test
    void valuationBeforeThePurchaseIsRejected() {
        assertThrows(IllegalArgumentException.class,
                () -> PurchaseAnalyzer.analyze(SERIES, date("2025-06-30"), date("2025-06-29")));
    }

    @Test
    void aPurchaseWithNoPriceOnOrBeforeItsDateIsRejected() {
        assertThrows(IllegalArgumentException.class,
                () -> PurchaseAnalyzer.analyze(SERIES, date("2024-06-29"), date("2025-06-30")));
    }
}
