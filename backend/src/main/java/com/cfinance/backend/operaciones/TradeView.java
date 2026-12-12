package com.cfinance.backend.operaciones;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

/** Operación tal como la devuelve la API; {@code type} es {@code BUY} o {@code SELL}. */
public record TradeView(
        Long id,
        Long portfolioId,
        String isin,
        LocalDate date,
        TradeType type,
        BigDecimal quantity,
        BigDecimal price,
        BigDecimal commission,
        BigDecimal amountEur,
        String motive,
        Instant motiveNotedAt) {

    static TradeView of(OperationEntity e) {
        return new TradeView(e.getId(), e.getPortfolioId(), e.getIsin(), e.getDate(), e.getType(), e.getQuantity(),
                e.getPrice(), e.getCommission(), e.getAmountEur(), e.getMotive(), e.getMotiveNotedAt());
    }
}
