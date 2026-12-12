package com.cfinance.backend.operaciones;

import java.math.BigDecimal;
import java.time.LocalDate;

/** Operación validada y normalizada, lista para guardar. {@code motive} es {@code null} si estaba en blanco. */
public record TradeDraft(
        String isin,
        LocalDate date,
        TradeType type,
        BigDecimal quantity,
        BigDecimal price,
        BigDecimal commission,
        BigDecimal amountEur,
        String motive) {
}
