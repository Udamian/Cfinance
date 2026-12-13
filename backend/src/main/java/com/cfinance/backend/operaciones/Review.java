package com.cfinance.backend.operaciones;

/** Revisión de una operación: de una compra ({@link TradeReview}) o de una venta ({@link SaleReview}). */
public sealed interface Review permits TradeReview, SaleReview {
}
