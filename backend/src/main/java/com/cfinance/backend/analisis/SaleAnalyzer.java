package com.cfinance.backend.analisis;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * Revisa una venta mirando la salida (documento v2.0, sección 11.5): contexto de salida con datos hasta
 * la venta, variación del precio tras vender y valor actual de lo vendido si se hubiera mantenido.
 *
 * <p>Reutiliza el cálculo de {@link PurchaseAnalyzer}, que parte de una fecha y una serie y no sabe si
 * la operación es compra o venta; aquí se descarta la peor caída, que no aplica a una venta. Es un
 * cálculo puro y, como en las compras, no puede mirar datos posteriores a la fecha en el contexto.
 */
public final class SaleAnalyzer {

    private static final int MONEY_SCALE = 6;

    private SaleAnalyzer() {
    }

    /**
     * @param quantity unidades vendidas
     * @param proceeds lo cobrado por la venta, en euros
     * @param valuationDate fecha de los últimos datos fiables; no puede ser anterior a la venta
     */
    public static SaleAnalysis analyze(
            PriceSeries series, LocalDate saleDate, LocalDate valuationDate, BigDecimal quantity, BigDecimal proceeds) {
        PurchaseAnalysis base = PurchaseAnalyzer.analyze(series, saleDate, valuationDate);

        List<AnalysisNote> notes = new ArrayList<>();
        for (AnalysisNote note : base.notes()) {
            // El texto de la nota habla de «entrada»; en una venta es la salida.
            notes.add(new AnalysisNote(note.code(), note.detail().replaceFirst("^entrada:", "salida:")));
        }

        PricePoint valuationClose = series.closeOnOrBefore(valuationDate).orElseThrow();
        if (!valuationClose.date().equals(valuationDate)) {
            notes.add(new AnalysisNote(AnalysisNote.Code.CIERRE_ANTERIOR_USADO,
                    "valoración: cierre de " + valuationClose.date()));
        }
        BigDecimal valueIfHeld = quantity.multiply(valuationClose.close()).setScale(MONEY_SCALE, RoundingMode.HALF_EVEN);
        BigDecimal difference = valueIfHeld.subtract(proceeds.setScale(MONEY_SCALE, RoundingMode.HALF_EVEN));

        return new SaleAnalysis(saleDate, valuationDate, base.entryClose(), base.entryCloseDate(), base.context(),
                base.horizons(), valueIfHeld, valuationClose.date(), proceeds, difference, List.copyOf(notes));
    }
}
