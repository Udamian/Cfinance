package com.cfinance.backend.carteras;

public record PortfolioView(Long id, String name, boolean demo) {

    static PortfolioView of(PortfolioEntity p) {
        return new PortfolioView(p.getId(), p.getName(), p.isDemo());
    }
}
