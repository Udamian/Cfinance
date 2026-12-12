package com.cfinance.backend.analisis;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Collection;

/**
 * Aritmética de fracciones del análisis. Se calcula con 12 decimales y se devuelve con 8, que es la
 * escala de las columnas {@code NUMERIC(14,8)} de la tabla {@code analisis} (ADR 0003).
 */
final class Fractions {

    static final int SCALE = 8;
    private static final int WORK_SCALE = 12;
    private static final RoundingMode ROUNDING = RoundingMode.HALF_EVEN;

    private Fractions() {
    }

    /** {@code value / base - 1}. */
    static BigDecimal change(BigDecimal value, BigDecimal base) {
        return value.divide(base, WORK_SCALE, ROUNDING).subtract(BigDecimal.ONE).setScale(SCALE, ROUNDING);
    }

    /** {@code (value - low) / (high - low)}; cero si el rango es nulo (serie plana). */
    static BigDecimal position(BigDecimal value, BigDecimal low, BigDecimal high) {
        BigDecimal range = high.subtract(low);
        if (range.signum() == 0) {
            return BigDecimal.ZERO.setScale(SCALE);
        }
        return value.subtract(low).divide(range, SCALE, ROUNDING);
    }

    static BigDecimal mean(Collection<BigDecimal> values) {
        BigDecimal sum = values.stream().reduce(BigDecimal.ZERO, BigDecimal::add);
        return sum.divide(BigDecimal.valueOf(values.size()), WORK_SCALE, ROUNDING);
    }
}
