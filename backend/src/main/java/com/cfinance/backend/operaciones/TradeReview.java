package com.cfinance.backend.operaciones;

import com.cfinance.backend.analisis.AnalysisNote;
import com.cfinance.backend.analisis.EntryContext;
import com.cfinance.backend.analisis.HorizonResult;
import com.cfinance.backend.analisis.MonthTiming;
import com.cfinance.backend.analisis.PurchaseAnalysis;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Revisión de una compra: qué se sabía ese día y qué ocurrió después (documento v2.0, sección 11).
 *
 * <p>Todas las rentabilidades y distancias son <b>fracciones</b>: 0,0345 es un 3,45 % (ADR 0003). Los
 * cálculos parten del cierre de la serie ({@code entryClose}), no del precio escrito en el formulario.
 *
 * @param valuationDate última fecha de precio común a las posiciones abiertas; nada posterior se usa
 * @param context contexto de entrada; {@code null} si había menos de 3 meses de histórico
 * @param horizons resultados a 1, 3 y 12 meses; {@code returnFraction} es {@code null} si el plazo no ha terminado
 */
public record TradeReview(
        TradeView trade,
        LocalDate valuationDate,
        BigDecimal entryClose,
        LocalDate entryCloseDate,
        ContextView context,
        List<HorizonView> horizons,
        DrawdownView worstDrawdown,
        TimingView timing,
        List<NoteView> notes) implements Review {

    /** {@code months} es 12 si el contexto es completo y entre 3 y 11 si es parcial. */
    public record ContextView(
            BigDecimal positionVsMean, BigDecimal positionInRange, BigDecimal distanceToMax, int months, boolean complete) {
    }

    /** Resultado a un plazo. En una venta es la variación del precio <b>después</b> de vender. */
    public record HorizonView(
            int months, LocalDate targetDate, boolean available, BigDecimal returnFraction, LocalDate closeDate) {
    }

    /** {@code fraction} es {@code null} (y {@code complete} falso) mientras no hayan pasado los 12 meses desde la compra. */
    public record DrawdownView(BigDecimal fraction, boolean complete) {
    }

    /**
     * Timing frente a azar (sección 11, punto 7). {@code percentileHigher} es la fracción de días del mes con un
     * cierre más alto que el de entrada (cuanto mayor, mejor entrada); {@code differenceFromMean} es la entrada
     * frente a la media del mes. Con {@code available} falso (mes sin terminar) los números son {@code null}.
     * Es una medida tosca, que no distingue habilidad de suerte.
     */
    public record TimingView(
            String month, boolean available, int tradingDays, BigDecimal percentileHigher, BigDecimal meanClose,
            BigDecimal differenceFromMean) {
    }

    public record NoteView(String code, String detail) {
    }

    static TradeReview of(TradeView trade, PurchaseAnalysis analysis, MonthTiming timing) {
        ContextView context = analysis.context().map(TradeReview::contextOf).orElse(null);
        return new TradeReview(
                trade,
                analysis.valuationDate(),
                analysis.entryClose(),
                analysis.entryCloseDate(),
                context,
                analysis.horizons().stream().map(TradeReview::horizonOf).toList(),
                new DrawdownView(analysis.worstDrawdown(), analysis.worstDrawdownComplete()),
                new TimingView(timing.month(), timing.available(), timing.tradingDays(), timing.percentileHigher(),
                        timing.meanClose(), timing.differenceFromMean()),
                analysis.notes().stream().map(TradeReview::noteOf).toList());
    }

    static ContextView contextOf(EntryContext c) {
        return new ContextView(c.positionVsMean(), c.positionInRange(), c.distanceToMax(), c.months(), c.complete());
    }

    static HorizonView horizonOf(HorizonResult h) {
        return new HorizonView(h.months(), h.targetDate(), h.available(), h.returnFraction(), h.closeDate());
    }

    static NoteView noteOf(AnalysisNote n) {
        return new NoteView(n.code().name(), n.detail());
    }
}
