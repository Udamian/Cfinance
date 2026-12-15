package com.cfinance.backend.analisis;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Revisa una compra con la serie de precios del instrumento (documento v2.0, sección 11).
 *
 * <p>Es un cálculo puro: no accede a la base de datos ni a la hora del sistema. El contexto de
 * entrada se calcula sobre la serie recortada a la fecha de compra, de modo que es imposible que use
 * datos posteriores.
 */
public final class PurchaseAnalyzer {

    static final int[] HORIZON_MONTHS = {1, 3, 12};
    private static final int DRAWDOWN_MONTHS = 12;

    private PurchaseAnalyzer() {
    }

    /**
     * @param series serie de cierres del instrumento (con empalme de respaldo si lo hay)
     * @param purchaseDate fecha de la compra
     * @param valuationDate fecha de los últimos datos fiables; nada posterior se usa
     */
    public static PurchaseAnalysis analyze(PriceSeries series, LocalDate purchaseDate, LocalDate valuationDate) {
        if (valuationDate.isBefore(purchaseDate)) {
            throw new IllegalArgumentException("La fecha de valoración es anterior a la compra");
        }

        PriceSeries known = series.upTo(purchaseDate);
        PricePoint entry = known.closeOnOrBefore(purchaseDate).orElseThrow(() ->
                new IllegalArgumentException("No hay ningún cierre en o antes de " + purchaseDate));

        List<AnalysisNote> notes = new ArrayList<>();
        if (!entry.date().equals(purchaseDate)) {
            notes.add(new AnalysisNote(AnalysisNote.Code.CIERRE_ANTERIOR_USADO,
                    "entrada: cierre de " + entry.date()));
        }

        Optional<EntryContext> context = EntryContextCalculator.compute(known, purchaseDate, entry.close());
        if (context.isEmpty()) {
            notes.add(new AnalysisNote(AnalysisNote.Code.CONTEXTO_OMITIDO,
                    "menos de " + EntryContextCalculator.MINIMUM_MONTHS + " meses de histórico"));
        } else {
            if (!context.get().complete()) {
                notes.add(new AnalysisNote(AnalysisNote.Code.CONTEXTO_PARCIAL,
                        context.get().months() + " meses de histórico"));
            }
        }

        PriceSeries available = series.upTo(valuationDate);
        List<HorizonResult> horizons = new ArrayList<>();
        for (int months : HORIZON_MONTHS) {
            HorizonResult result = horizon(available, purchaseDate, valuationDate, entry, months);
            if (result.usedPreviousClose()) {
                notes.add(new AnalysisNote(AnalysisNote.Code.CIERRE_ANTERIOR_USADO,
                        months + " m: cierre de " + result.closeDate()));
            }
            horizons.add(result);
        }

        LocalDate drawdownEnd = purchaseDate.plusMonths(DRAWDOWN_MONTHS);
        boolean drawdownComplete = !drawdownEnd.isAfter(valuationDate);
        // Spec §9: sin los 12 meses completos no hay peor caída (un mínimo parcial engañaría).
        BigDecimal worstDrawdown = null;
        if (drawdownComplete) {
            BigDecimal lowest = available.between(purchaseDate, drawdownEnd).stream()
                    .map(PricePoint::close)
                    .reduce(entry.close(), BigDecimal::min);
            worstDrawdown = Fractions.change(lowest, entry.close());
        }

        // Primera fecha de la que depende el análisis: la ventana del contexto o, sin contexto, la entrada.
        LocalDate earliestUsed = context.isPresent()
                ? EntryContextCalculator.windowStart(known, purchaseDate)
                : entry.date();
        series.backupBoundary()
                .filter(boundary -> earliestUsed.isBefore(boundary))
                .ifPresent(boundary -> notes.add(new AnalysisNote(AnalysisNote.Code.SERIE_RESPALDO,
                        "datos del listado de respaldo anteriores a " + boundary)));

        return new PurchaseAnalysis(purchaseDate, valuationDate, entry.close(), entry.date(), context,
                List.copyOf(horizons), worstDrawdown, drawdownComplete, List.copyOf(notes));
    }

    private static HorizonResult horizon(
            PriceSeries available, LocalDate purchaseDate, LocalDate valuationDate, PricePoint entry, int months) {
        LocalDate target = purchaseDate.plusMonths(months);
        if (target.isAfter(valuationDate)) {
            return HorizonResult.unavailable(months, target);
        }
        Optional<PricePoint> close = available.closeOnOrBefore(target);
        // Sin ningún cierre nuevo desde la compra no hay resultado que mostrar: sería un 0 engañoso.
        if (close.isEmpty() || !close.get().date().isAfter(entry.date())) {
            return HorizonResult.unavailable(months, target);
        }
        return new HorizonResult(months, target, Fractions.change(close.get().close(), entry.close()),
                close.get().date());
    }
}
