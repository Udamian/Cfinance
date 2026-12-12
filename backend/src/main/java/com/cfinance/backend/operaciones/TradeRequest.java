package com.cfinance.backend.operaciones;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Formulario de una operación (documento v2.0, sección 12). Todo puede llegar vacío: el validador lo
 * convierte en errores. {@code price} y {@code amountEur} están en euros.
 *
 * @param type {@code buy} o {@code sell} (también {@code compra} o {@code venta})
 * @param commission opcional
 * @param amountEur opcional: importe pagado o recibido, comisión incluida
 * @param motive opcional: por qué se hizo, hasta 2.000 caracteres
 */
public record TradeRequest(
        Long portfolioId,
        String isin,
        LocalDate date,
        String type,
        BigDecimal quantity,
        BigDecimal price,
        BigDecimal commission,
        BigDecimal amountEur,
        String motive) {
}
