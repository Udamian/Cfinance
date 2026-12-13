package com.cfinance.backend.analisis;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/**
 * Revisión de una venta (documento v2.0, sección 11.5). Se presenta sin juicio: un precio posterior más
 * alto o más bajo no dice si vender fue una buena decisión.
 *
 * @param exitClose cierre de la serie el día de la venta (o el anterior si no cotizó)
 * @param context contexto de salida (mismas reglas que el de entrada, solo con datos hasta la venta)
 * @param horizons variación del precio del activo a 1, 3 y 12 meses <b>después</b> de vender
 * @param valueIfHeld valor a la fecha de valoración de las unidades vendidas, si se hubieran mantenido
 * @param valueCloseDate fecha del cierre usado para ese valor (anterior a la valoración si ese día no cotizó)
 * @param proceeds lo cobrado por la venta
 * @param difference {@code valueIfHeld - proceeds}: positivo si las unidades valen hoy más de lo cobrado
 */
public record SaleAnalysis(
        LocalDate saleDate,
        LocalDate valuationDate,
        BigDecimal exitClose,
        LocalDate exitCloseDate,
        Optional<EntryContext> context,
        List<HorizonResult> horizons,
        BigDecimal valueIfHeld,
        LocalDate valueCloseDate,
        BigDecimal proceeds,
        BigDecimal difference,
        List<AnalysisNote> notes) {
}
