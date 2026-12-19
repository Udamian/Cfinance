package com.cfinance.backend.escenarios;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Una compra con parte sin vender, situada en lo que pasó históricamente al mismo plazo transcurrido.
 *
 * @param elapsedMonths meses completos desde la compra hasta el último cierre del activo
 * @param returnFraction retorno desde la entrada hasta ese último cierre; {@code null} si no se pudo calcular
 * @param percentile porcentaje de ventanas históricas con un resultado igual o menor (0 a 100); {@code null} si
 *     no hay ventanas suficientes o aún no ha pasado un mes
 * @param windows ventanas históricas de ese plazo
 */
public record InProgressView(
        long purchaseId, String isin, String name, LocalDate date, int elapsedMonths, BigDecimal returnFraction,
        Integer percentile, int windows, boolean shortHistory, boolean available) {
}
