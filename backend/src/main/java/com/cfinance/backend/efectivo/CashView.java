package com.cfinance.backend.efectivo;

import java.math.BigDecimal;
import java.time.LocalDate;

/** Un tramo de efectivo tal como lo ve el front. {@code tae} es una fracción (0,03 = 3 %) o {@code null}. */
public record CashView(Long id, Long portfolioId, String name, LocalDate since, BigDecimal balance, BigDecimal tae) {

    static CashView of(CashEntity e) {
        return new CashView(e.getId(), e.getPortfolioId(), e.getName(), e.getSince(), e.getBalance(), e.getTae());
    }
}
