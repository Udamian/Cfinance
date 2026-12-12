package com.cfinance.backend.analisis;

import java.math.BigDecimal;

/**
 * Contexto de entrada: dónde estaba el precio respecto a los últimos 12 meses, usando solo datos
 * hasta la fecha de la operación.
 *
 * @param positionVsMean precio entre la media de cierres, menos 1 (0,05 = 5 % por encima de la media)
 * @param positionInRange posición dentro del rango de 12 meses: 0 en el mínimo, 1 en el máximo
 * @param distanceToMax precio entre el máximo, menos 1 (nunca positivo)
 * @param months meses de histórico usados: 12 si es completo, entre 3 y 11 si es parcial
 */
public record EntryContext(
        BigDecimal positionVsMean,
        BigDecimal positionInRange,
        BigDecimal distanceToMax,
        int months) {

    public static final int FULL_MONTHS = 12;

    public boolean complete() {
        return months == FULL_MONTHS;
    }
}
