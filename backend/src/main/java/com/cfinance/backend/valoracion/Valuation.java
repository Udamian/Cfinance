package com.cfinance.backend.valoracion;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Posiciones de una cartera a la fecha de valoración (documento v2.0, sección 10). Todo en euros; las
 * rentabilidades son fracciones (0,0345 = 3,45 %, ADR 0003).
 *
 * @param valuationDate menor de las últimas fechas de precio de los instrumentos con posición abierta;
 *     {@code null} si no hay posiciones que valorar
 * @param returnFraction ganancia entre coste; {@code null} si el coste es cero
 * @param withoutPrices instrumentos con posición abierta pero sin ningún precio: no se pueden valorar
 * @param tradesAfterValuationDate operaciones posteriores a la fecha de valoración (por ejemplo, la compra
 *     de un lunes cuando otro instrumento solo llega hasta el viernes): todavía no cuentan
 */
public record Valuation(
        LocalDate valuationDate,
        List<Position> positions,
        BigDecimal value,
        BigDecimal cost,
        BigDecimal gain,
        BigDecimal returnFraction,
        List<String> withoutPrices,
        int tradesAfterValuationDate) {

    /**
     * Una posición abierta.
     *
     * @param closeDate fecha del cierre usado; anterior a la de valoración si ese día no cotizó
     * @param lastPriceDate último precio guardado del instrumento
     * @param limitsValuationDate verdadero si este instrumento es el que hace bajar la fecha de valoración
     *     porque otro tiene precios más recientes
     */
    public record Position(
            String isin,
            String name,
            BigDecimal quantity,
            BigDecimal close,
            LocalDate closeDate,
            LocalDate lastPriceDate,
            BigDecimal value,
            BigDecimal cost,
            BigDecimal gain,
            BigDecimal returnFraction,
            boolean previousCloseUsed,
            boolean limitsValuationDate) {
    }
}
