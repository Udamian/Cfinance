package com.cfinance.backend.valoracion;

import java.time.LocalDate;
import java.util.List;

/**
 * Respuesta de {@code GET /portfolio/evolution}: un punto por día natural desde la primera operación hasta la
 * fecha de valoración. Vacía si la cartera no tiene operaciones.
 *
 * @param valuationDate último día de la serie; {@code null} si no hay operaciones
 */
public record EvolutionView(Long portfolioId, LocalDate valuationDate, List<EvolutionCalculator.Point> points) {
}
