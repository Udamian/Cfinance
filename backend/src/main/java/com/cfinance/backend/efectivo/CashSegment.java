package com.cfinance.backend.efectivo;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Un tramo de efectivo: desde {@code since} el saldo es {@code balance} y rinde {@code tae} (fracción, 0,03 =
 * 3 %; {@code null} si no genera intereses). Un cambio de saldo o de TAE es un tramo nuevo con el mismo nombre.
 */
public record CashSegment(String name, LocalDate since, BigDecimal balance, BigDecimal tae) {
}
