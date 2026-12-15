package com.cfinance.backend.carteras;

import java.math.BigDecimal;

/** Ajustes de una cartera. {@code defaultAlternative} es {@code null} si no hay ninguna. */
public record SettingsView(Long portfolioId, String defaultAlternative, int staleDays, BigDecimal priceDeviationPct) {

    static SettingsView of(PortfolioEntity p) {
        return new SettingsView(p.getId(), p.getDefaultAlternative(), p.getStaleDays(), p.getPriceDeviationPct());
    }
}
