package com.cfinance.backend.valoracion;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Una operación vista por la valoración.
 *
 * @param id identificador; solo sirve para desempatar el orden de operaciones del mismo día
 * @param buy verdadero si es una compra
 * @param quantity unidades
 * @param cost coste total en euros de una compra (comisión incluida); se ignora en las ventas
 */
public record Movement(Long id, LocalDate date, boolean buy, BigDecimal quantity, BigDecimal cost) {
}
