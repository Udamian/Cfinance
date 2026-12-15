package com.cfinance.backend.operaciones;

import com.cfinance.backend.analisis.HorizonComparison;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * La misma compra frente a un ETF del catálogo (documento v2.0, sección 11.4). {@code capitalEur} es lo
 * pagado (importe indicado o cantidad por precio más comisión); la diferencia de cada plazo es alternativa
 * menos activo propio.
 *
 * @param alternativeEntryClose cierre de la alternativa en o antes de la fecha de compra
 * @param valuationDate la de la revisión, o la última fecha de la alternativa si es anterior
 */
public record TradeComparison(
        TradeView trade,
        String alternativeIsin,
        String alternativeName,
        BigDecimal capitalEur,
        LocalDate valuationDate,
        BigDecimal alternativeEntryClose,
        LocalDate alternativeEntryCloseDate,
        List<HorizonComparison> horizons,
        List<TradeReview.NoteView> notes) {
}
