package com.cfinance.backend.instrumentos;

import java.util.Arrays;
import java.util.Optional;

/**
 * Bolsas admitidas. {@link #name()} coincide con {@code cotizacion.mercado} y con las bolsas que
 * conoce el recolector ({@code sessions.py}); las dos cotizan en euros.
 */
public enum Market {
    XETRA("Xetra", ".DE"),
    MILAN("Milán", ".MI");

    private final String displayName;
    private final String suffix;

    Market(String displayName, String suffix) {
        this.displayName = displayName;
        this.suffix = suffix;
    }

    public String displayName() {
        return displayName;
    }

    public String suffix() {
        return suffix;
    }

    public static Optional<Market> ofSymbol(String symbol) {
        return Arrays.stream(values()).filter(m -> symbol.endsWith(m.suffix)).findFirst();
    }
}
