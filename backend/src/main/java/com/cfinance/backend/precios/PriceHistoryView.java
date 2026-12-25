package com.cfinance.backend.precios;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Serie de cierres de un instrumento y las operaciones de una cartera sobre él (documento v2.0, sección 13,
 * {@code GET /instruments/{isin}/history}). La serie es la que usa el análisis: la de referencia y, antes de su
 * primera fecha, la de respaldo.
 *
 * @param points cierres por fecha, del más antiguo al más reciente
 * @param trades las operaciones de la cartera sobre este instrumento (vacío si no se indicó cartera)
 */
public record PriceHistoryView(String isin, String name, List<Point> points, List<Mark> trades) {

    /** {@code backup} es verdadero si el cierre viene de la serie de respaldo. */
    @Schema(name = "PriceHistoryPoint")
    public record Point(LocalDate date, BigDecimal close, boolean backup) {
    }

    /** Marca de una operación; {@code type} es {@code buy} o {@code sell}. */
    public record Mark(Long id, LocalDate date, String type, BigDecimal quantity, BigDecimal price) {
    }
}
