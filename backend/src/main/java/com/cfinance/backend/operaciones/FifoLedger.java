package com.cfinance.backend.operaciones;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Lotes FIFO de un instrumento en una cartera (documento v2.0, sección 11.5): cada compra es un lote y
 * cada venta consume primero el lote más antiguo. La plusvalía es (precio de venta − precio del lote) por
 * cantidad consumida. No es un cálculo fiscal: no incluye comisiones ni otras reglas.
 *
 * <p>Los lotes se derivan de las operaciones: tras cualquier alta, edición o borrado se vuelven a calcular
 * desde cero con todas las operaciones del instrumento.
 */
final class FifoLedger {

    /** Estado final de un lote: lo que queda sin vender de una compra. */
    record LotState(
            long purchaseId, LocalDate date, BigDecimal price, BigDecimal initialQuantity, BigDecimal pendingQuantity) {
    }

    /** Parte de una venta que consume un lote. */
    record Consumption(
            long saleId, long purchaseId, LocalDate purchaseDate, BigDecimal quantity, BigDecimal buyPrice,
            BigDecimal sellPrice) {

        BigDecimal gain() {
            return sellPrice.subtract(buyPrice).multiply(quantity);
        }
    }

    record Result(List<LotState> lots, List<Consumption> consumptions) {

        List<Consumption> consumedBy(long saleId) {
            return consumptions.stream().filter(c -> c.saleId() == saleId).toList();
        }

        /** Plusvalía realizada por una venta, con 6 decimales. */
        BigDecimal realizedGain(long saleId) {
            return consumedBy(saleId).stream().map(Consumption::gain).reduce(BigDecimal.ZERO, BigDecimal::add)
                    .setScale(6, RoundingMode.HALF_EVEN);
        }
    }

    private static final class OpenLot {
        final ExistingTrade purchase;
        BigDecimal pending;

        OpenLot(ExistingTrade purchase) {
            this.purchase = purchase;
            this.pending = purchase.quantity();
        }
    }

    private FifoLedger() {
    }

    /**
     * @param trades todas las operaciones del instrumento en la cartera, en cualquier orden y todas con id
     * @throws IllegalStateException si una venta supera lo comprado hasta su fecha; no debería pasar, porque
     *     las validaciones lo impiden antes de guardar
     */
    static Result compute(List<ExistingTrade> trades) {
        List<OpenLot> lots = new ArrayList<>();
        List<Consumption> consumptions = new ArrayList<>();

        for (ExistingTrade trade : trades.stream().sorted(Holdings.ORDER).toList()) {
            long id = Objects.requireNonNull(trade.id(), "toda operación del libro necesita id");
            if (trade.type() == TradeType.BUY) {
                lots.add(new OpenLot(trade));
                continue;
            }
            BigDecimal toSell = trade.quantity();
            for (OpenLot lot : lots) {
                if (toSell.signum() == 0) {
                    break;
                }
                if (lot.pending.signum() == 0) {
                    continue;
                }
                BigDecimal taken = lot.pending.min(toSell);
                lot.pending = lot.pending.subtract(taken);
                toSell = toSell.subtract(taken);
                consumptions.add(new Consumption(
                        id, lot.purchase.id(), lot.purchase.date(), taken, lot.purchase.price(), trade.price()));
            }
            if (toSell.signum() > 0) {
                throw new IllegalStateException("La venta " + id + " supera lo comprado hasta " + trade.date());
            }
        }

        List<LotState> states = lots.stream()
                .map(l -> new LotState(l.purchase.id(), l.purchase.date(), l.purchase.price(),
                        l.purchase.quantity(), l.pending))
                .toList();
        return new Result(states, List.copyOf(consumptions));
    }
}
