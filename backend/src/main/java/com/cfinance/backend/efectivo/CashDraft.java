package com.cfinance.backend.efectivo;

import java.math.BigDecimal;
import java.time.LocalDate;

/** Un tramo ya validado y normalizado (nombre sin espacios sobrantes), listo para guardar. */
record CashDraft(String name, LocalDate since, BigDecimal balance, BigDecimal tae) {
}
