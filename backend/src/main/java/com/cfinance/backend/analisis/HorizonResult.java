package com.cfinance.backend.analisis;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Resultado de una compra a un plazo.
 *
 * @param months plazo en meses (1, 3 o 12)
 * @param targetDate fecha de la operación más el plazo
 * @param returnFraction {@code P(fecha + plazo) / P(fecha) - 1}; {@code null} si el plazo aún no ha terminado
 * @param closeDate fecha del cierre usado (puede ser anterior a {@code targetDate}); {@code null} si no hay resultado
 */
public record HorizonResult(int months, LocalDate targetDate, BigDecimal returnFraction, LocalDate closeDate) {

    public static HorizonResult unavailable(int months, LocalDate targetDate) {
        return new HorizonResult(months, targetDate, null, null);
    }

    public boolean available() {
        return returnFraction != null;
    }

    /** Verdadero si ese día no cotizó y se usó el cierre anterior. */
    public boolean usedPreviousClose() {
        return available() && !closeDate.equals(targetDate);
    }
}
