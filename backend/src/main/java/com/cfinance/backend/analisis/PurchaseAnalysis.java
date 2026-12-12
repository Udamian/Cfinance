package com.cfinance.backend.analisis;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/**
 * Revisión de una compra: qué se sabía el día de la compra y qué ocurrió después.
 *
 * @param entryClose cierre de la serie en o antes de la fecha de compra (no el precio del formulario)
 * @param entryCloseDate fecha de ese cierre
 * @param context contexto de entrada; vacío si había menos de 3 meses de histórico
 * @param horizons resultados a 1, 3 y 12 meses, en ese orden
 * @param worstDrawdown valor mínimo posterior entre la compra y 12 meses después (o la fecha de valoración),
 *     relativo al cierre de entrada; nunca positivo
 * @param worstDrawdownComplete falso si la ventana de 12 meses aún no ha terminado
 */
public record PurchaseAnalysis(
        LocalDate purchaseDate,
        LocalDate valuationDate,
        BigDecimal entryClose,
        LocalDate entryCloseDate,
        Optional<EntryContext> context,
        List<HorizonResult> horizons,
        BigDecimal worstDrawdown,
        boolean worstDrawdownComplete,
        List<AnalysisNote> notes) {
}
