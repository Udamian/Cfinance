package com.cfinance.backend.efectivo;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Efectivo a una fecha (documento v2.0, sección 10): de cada cuenta cuenta el último tramo que ya había
 * empezado, con saldo × (1 + TAE) ^ (días desde el inicio del tramo / 365). Es una aproximación: los
 * intereses reales se abonan periódicamente. Es independiente de las operaciones.
 */
public final class CashCalculator {

    private CashCalculator() {
    }

    /** Efectivo total al final de {@code date}, con 6 decimales; cero si ningún tramo ha empezado. */
    public static BigDecimal balanceOn(List<CashSegment> segments, LocalDate date) {
        Map<String, CashSegment> current = new HashMap<>();
        for (CashSegment segment : segments) {
            if (segment.since().isAfter(date)) {
                continue;
            }
            CashSegment best = current.get(segment.name());
            if (best == null || segment.since().isAfter(best.since())) {
                current.put(segment.name(), segment);
            }
        }
        BigDecimal total = BigDecimal.ZERO;
        for (CashSegment segment : current.values()) {
            total = total.add(valueOf(segment, date));
        }
        return total.setScale(6, RoundingMode.HALF_EVEN);
    }

    static BigDecimal valueOf(CashSegment segment, LocalDate date) {
        if (segment.tae() == null || segment.tae().signum() == 0) {
            return segment.balance();
        }
        long days = ChronoUnit.DAYS.between(segment.since(), date);
        if (days == 0) {
            return segment.balance();
        }
        double factor = Math.pow(1.0 + segment.tae().doubleValue(), days / 365.0);
        return BigDecimal.valueOf(segment.balance().doubleValue() * factor).setScale(6, RoundingMode.HALF_EVEN);
    }
}
