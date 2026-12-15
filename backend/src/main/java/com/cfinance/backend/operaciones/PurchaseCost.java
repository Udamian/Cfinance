package com.cfinance.backend.operaciones;

import java.math.BigDecimal;
import java.math.RoundingMode;

/** Coste de una compra (documento v2.0, sección 10). */
public final class PurchaseCost {

    private PurchaseCost() {
    }

    /**
     * El importe indicado ({@code importe_eur}, que ya incluye la comisión) si lo hay; si no, cantidad por
     * precio unitario más la comisión si se informó. Siempre con 6 decimales.
     */
    public static BigDecimal of(BigDecimal quantity, BigDecimal price, BigDecimal commission, BigDecimal amountEur) {
        BigDecimal cost = amountEur != null
                ? amountEur
                : quantity.multiply(price).add(commission == null ? BigDecimal.ZERO : commission);
        return cost.setScale(6, RoundingMode.HALF_EVEN);
    }
}
