package com.cfinance.backend.analisis;

import java.math.BigDecimal;
import java.time.LocalDate;

/** Cierre de una sesión. */
public record PricePoint(LocalDate date, BigDecimal close) {
}
