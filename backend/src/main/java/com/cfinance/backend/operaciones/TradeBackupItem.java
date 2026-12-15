package com.cfinance.backend.operaciones;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

/**
 * Una operación en la copia de seguridad. {@code type} es {@code buy} o {@code sell}; {@code motiveNotedAt}
 * conserva cuándo se anotó el motivo (es lo que permite ver si se reescribió después).
 */
public record TradeBackupItem(
        String isin,
        LocalDate date,
        String type,
        BigDecimal quantity,
        BigDecimal price,
        BigDecimal commission,
        BigDecimal amountEur,
        String motive,
        Instant motiveNotedAt) {
}
