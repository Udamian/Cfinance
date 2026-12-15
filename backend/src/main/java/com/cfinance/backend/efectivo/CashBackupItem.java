package com.cfinance.backend.efectivo;

import java.math.BigDecimal;
import java.time.LocalDate;

/** Un tramo de efectivo en la copia de seguridad. */
public record CashBackupItem(String name, LocalDate since, BigDecimal balance, BigDecimal tae) {
}
