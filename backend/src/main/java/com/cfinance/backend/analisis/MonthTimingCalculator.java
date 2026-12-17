package com.cfinance.backend.analisis;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;

/** Calcula el {@link MonthTiming} de una compra con los cierres de su mes (documento v2.0, sección 11, punto 7). */
public final class MonthTimingCalculator {

    private MonthTimingCalculator() {
    }

    /**
     * @param entryClose cierre de entrada de la compra (el de la serie, no el del formulario)
     * @param valuationDate el mes cuenta como terminado si {@code valuationDate} no es anterior a su último día natural
     */
    public static MonthTiming compute(PriceSeries series, LocalDate purchaseDate, BigDecimal entryClose, LocalDate valuationDate) {
        YearMonth month = YearMonth.from(purchaseDate);
        List<PricePoint> closes = series.between(month.atDay(1), month.atEndOfMonth());
        if (closes.isEmpty() || valuationDate.isBefore(month.atEndOfMonth())) {
            return new MonthTiming(month.toString(), false, closes.size(), null, null, null);
        }
        long higher = closes.stream().filter(p -> p.close().compareTo(entryClose) > 0).count();
        BigDecimal percentile = BigDecimal.valueOf(higher)
                .divide(BigDecimal.valueOf(closes.size()), Fractions.SCALE, RoundingMode.HALF_EVEN);
        BigDecimal mean = closes.stream().map(PricePoint::close).reduce(BigDecimal.ZERO, BigDecimal::add)
                .divide(BigDecimal.valueOf(closes.size()), 6, RoundingMode.HALF_EVEN);
        return new MonthTiming(month.toString(), true, closes.size(), percentile, mean, Fractions.change(entryClose, mean));
    }
}
