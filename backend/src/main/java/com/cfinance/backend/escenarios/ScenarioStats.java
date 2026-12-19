package com.cfinance.backend.escenarios;

import java.math.BigDecimal;
import java.util.List;

/**
 * Lo que dio un activo en todas las ventanas de un horizonte, solo hacia atrás (documento v2.0, sección 11, punto 6).
 *
 * @param horizonMonths duración de cada ventana
 * @param windows número de días posibles de compra con el horizonte completo
 * @param yearsOfHistory años entre el primer y el último cierre
 * @param independentWindows ventanas que no se solapan, aproximadas: histórico entre horizonte
 * @param shortHistory menos de 5 años de datos
 * @param enough hay al menos {@value ScenarioCalculator#MIN_WINDOWS} ventanas; si no, no se muestra la distribución
 * @param distribution la distribución de resultados; {@code null} si no hay ventanas suficientes
 * @param risk volatilidad y peor caída de la serie; {@code null} si hay menos de dos cierres
 */
public record ScenarioStats(
        int horizonMonths,
        int windows,
        BigDecimal yearsOfHistory,
        int independentWindows,
        boolean shortHistory,
        boolean enough,
        Distribution distribution,
        Risk risk) {

    /** Distribución de resultados (fracciones: 0.0345 es 3,45 %). */
    public record Distribution(
            BigDecimal min, BigDecimal p10, BigDecimal median, BigDecimal p90, BigDecimal max,
            BigDecimal negativeShare, List<Bin> bins) {
    }

    /** Un tramo del histograma: ventanas cuyo resultado cae en [from, to). */
    public record Bin(BigDecimal from, BigDecimal to, int count) {
    }

    /**
     * @param annualVolatility desviación estándar de los retornos diarios por la raíz de 252
     * @param worstDrawdown peor caída histórica de la serie (≤ 0)
     */
    public record Risk(BigDecimal annualVolatility, BigDecimal worstDrawdown) {
    }
}
