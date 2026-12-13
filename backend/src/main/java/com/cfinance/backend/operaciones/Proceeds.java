package com.cfinance.backend.operaciones;

import java.math.BigDecimal;
import java.math.RoundingMode;

/** Lo cobrado por una venta (documento v2.0, sección 9: {@code importe_eur} incluye la comisión). */
final class Proceeds {

    private Proceeds() {
    }

    /**
     * El importe indicado si lo hay; si no, cantidad por precio menos la comisión (cero si no se indicó).
     * Siempre con 6 decimales, como las columnas de dinero.
     */
    static BigDecimal of(BigDecimal quantity, BigDecimal price, BigDecimal commission, BigDecimal amountEur) {
        BigDecimal amount = amountEur != null
                ? amountEur
                : quantity.multiply(price).subtract(commission == null ? BigDecimal.ZERO : commission);
        return amount.setScale(6, RoundingMode.HALF_EVEN);
    }
}
