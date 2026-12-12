package com.cfinance.backend.operaciones;

import java.util.Locale;
import java.util.Optional;

public enum TradeType {
    BUY("compra"),
    SELL("venta");

    private final String dbValue;

    TradeType(String dbValue) {
        this.dbValue = dbValue;
    }

    /** Valor de la columna {@code operacion.tipo}. */
    public String dbValue() {
        return dbValue;
    }

    /** Acepta {@code buy}/{@code sell} y {@code compra}/{@code venta}, sin distinguir mayúsculas. */
    public static Optional<TradeType> parse(String text) {
        if (text == null) {
            return Optional.empty();
        }
        return switch (text.strip().toLowerCase(Locale.ROOT)) {
            case "buy", "compra" -> Optional.of(BUY);
            case "sell", "venta" -> Optional.of(SELL);
            default -> Optional.empty();
        };
    }

    public static TradeType fromDb(String dbValue) {
        return dbValue.equals(BUY.dbValue) ? BUY : SELL;
    }
}
