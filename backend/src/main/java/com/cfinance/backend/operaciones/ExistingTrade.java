package com.cfinance.backend.operaciones;

import java.math.BigDecimal;
import java.time.LocalDate;

/** Una operación ya registrada de la misma cartera y el mismo instrumento. */
public record ExistingTrade(Long id, LocalDate date, TradeType type, BigDecimal quantity, BigDecimal price) {
}
