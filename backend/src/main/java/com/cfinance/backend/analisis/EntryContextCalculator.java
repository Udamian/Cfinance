package com.cfinance.backend.analisis;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;

/** Calcula el contexto de entrada (documento v2.0, sección 11.1). */
public final class EntryContextCalculator {

    /** Con menos meses de histórico que estos, el contexto no se calcula. */
    public static final int MINIMUM_MONTHS = 3;

    private EntryContextCalculator() {
    }

    /**
     * @param series serie que NO puede contener cierres posteriores a {@code date}: así el contexto
     *     nunca mira el futuro, y si alguien se equivoca al llamar, falla en lugar de calcular mal
     * @param date fecha de la operación
     * @param entryClose cierre de la serie en o antes de {@code date}
     * @return el contexto, o vacío si hay menos de {@value #MINIMUM_MONTHS} meses de histórico
     */
    public static Optional<EntryContext> compute(PriceSeries series, LocalDate date, BigDecimal entryClose) {
        if (series.isEmpty() || series.lastDate().isAfter(date)) {
            throw new IllegalArgumentException("La serie del contexto no puede tener datos posteriores a " + date);
        }

        LocalDate fullWindowStart = date.minusMonths(EntryContext.FULL_MONTHS);
        int months;
        LocalDate windowStart;
        if (!series.firstDate().isAfter(fullWindowStart)) {
            months = EntryContext.FULL_MONTHS;
            windowStart = fullWindowStart;
        } else {
            months = (int) ChronoUnit.MONTHS.between(series.firstDate(), date);
            if (months < MINIMUM_MONTHS) {
                return Optional.empty();
            }
            windowStart = series.firstDate();
        }

        List<BigDecimal> closes = series.between(windowStart, date).stream().map(PricePoint::close).toList();
        BigDecimal low = closes.stream().min(BigDecimal::compareTo).orElseThrow();
        BigDecimal high = closes.stream().max(BigDecimal::compareTo).orElseThrow();

        return Optional.of(new EntryContext(
                Fractions.change(entryClose, Fractions.mean(closes)),
                Fractions.position(entryClose, low, high),
                Fractions.change(entryClose, high),
                months));
    }

    /** Primera fecha de la ventana que usaría el contexto, para saber si toca la serie de respaldo. */
    static LocalDate windowStart(PriceSeries series, LocalDate date) {
        LocalDate fullWindowStart = date.minusMonths(EntryContext.FULL_MONTHS);
        return series.firstDate().isAfter(fullWindowStart) ? series.firstDate() : fullWindowStart;
    }
}
