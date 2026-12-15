package com.cfinance.backend.efectivo;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Formulario de un tramo de efectivo. Todo puede llegar vacío: el validador lo convierte en errores.
 *
 * @param name nombre de la cuenta; los tramos con el mismo nombre son la misma cuenta a lo largo del tiempo
 * @param since fecha desde la que rige este saldo
 * @param balance saldo en euros (hasta 2 decimales)
 * @param tae opcional: fracción, 0,03 = 3 %; sin ella el saldo no genera intereses
 */
public record CashRequest(Long portfolioId, String name, LocalDate since, BigDecimal balance, BigDecimal tae) {
}
