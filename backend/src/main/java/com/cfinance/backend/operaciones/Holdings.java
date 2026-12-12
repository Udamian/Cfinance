package com.cfinance.backend.operaciones;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/**
 * Posición de un instrumento a lo largo del tiempo, solo para comprobar que ninguna venta supera lo
 * comprado hasta su fecha. No calcula lotes ni plusvalías.
 */
final class Holdings {

    /** La primera fecha en que la posición queda por debajo de cero. */
    record Shortfall(LocalDate date, BigDecimal balance) {
    }

    private Holdings() {
    }

    /**
     * Orden de las operaciones: por fecha; el mismo día, primero las compras (se puede comprar y vender
     * el mismo día); y a igualdad, por id, con las que aún no tienen id (la nueva) al final.
     */
    private static final Comparator<ExistingTrade> ORDER = Comparator
            .comparing(ExistingTrade::date)
            .thenComparing(t -> t.type() == TradeType.BUY ? 0 : 1)
            .thenComparing(ExistingTrade::id, Comparator.nullsLast(Comparator.naturalOrder()));

    static Optional<Shortfall> firstShortfall(List<ExistingTrade> trades) {
        BigDecimal balance = BigDecimal.ZERO;
        for (ExistingTrade trade : trades.stream().sorted(ORDER).toList()) {
            balance = trade.type() == TradeType.BUY ? balance.add(trade.quantity()) : balance.subtract(trade.quantity());
            if (balance.signum() < 0) {
                return Optional.of(new Shortfall(trade.date(), balance));
            }
        }
        return Optional.empty();
    }

    /** Unidades que se tienen al final de {@code date}, contando las compras y ventas de ese día. */
    static BigDecimal heldOn(List<ExistingTrade> trades, LocalDate date) {
        BigDecimal balance = BigDecimal.ZERO;
        for (ExistingTrade trade : trades) {
            if (!trade.date().isAfter(date)) {
                balance = trade.type() == TradeType.BUY ? balance.add(trade.quantity()) : balance.subtract(trade.quantity());
            }
        }
        return balance;
    }
}
