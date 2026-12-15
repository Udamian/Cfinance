package com.cfinance.backend.valoracion;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.List;

/**
 * Unidades y coste de lo que se tiene a lo largo del tiempo, con lotes FIFO (documento v2.0, sección 10):
 * una venta consume primero el lote más antiguo y el coste de un lote parcialmente vendido es el coste de la
 * compra por la fracción que queda. Es la base de la valoración y de la evolución: el coste de cada día es el
 * de los lotes abiertos ese día.
 */
public final class CostBasis {

    /** Lo que se tiene al final de {@code date}. */
    public record State(LocalDate date, BigDecimal quantity, BigDecimal cost) {
    }

    private static final Comparator<Movement> ORDER = Comparator
            .comparing(Movement::date)
            .thenComparing(m -> m.buy() ? 0 : 1)
            .thenComparing(Movement::id, Comparator.nullsLast(Comparator.naturalOrder()));

    private static final State NOTHING = new State(LocalDate.MIN, BigDecimal.ZERO, BigDecimal.ZERO);

    private static final class Lot {
        final BigDecimal totalCost;
        final BigDecimal initial;
        BigDecimal pending;

        Lot(Movement purchase) {
            this.totalCost = purchase.cost();
            this.initial = purchase.quantity();
            this.pending = purchase.quantity();
        }

        BigDecimal cost() {
            return totalCost.multiply(pending).divide(initial, 10, RoundingMode.HALF_EVEN);
        }
    }

    private CostBasis() {
    }

    /**
     * El estado tras el último movimiento de cada fecha, en orden cronológico.
     *
     * @throws IllegalStateException si una venta supera lo comprado hasta su fecha (las validaciones lo impiden)
     */
    public static List<State> steps(List<Movement> movements) {
        Deque<Lot> lots = new ArrayDeque<>();
        List<State> steps = new ArrayList<>();
        for (Movement movement : movements.stream().sorted(ORDER).toList()) {
            if (movement.buy()) {
                lots.addLast(new Lot(movement));
            } else {
                BigDecimal toSell = movement.quantity();
                for (Lot lot : lots) {
                    if (toSell.signum() == 0) {
                        break;
                    }
                    BigDecimal taken = lot.pending.min(toSell);
                    lot.pending = lot.pending.subtract(taken);
                    toSell = toSell.subtract(taken);
                }
                if (toSell.signum() > 0) {
                    throw new IllegalStateException("La venta del " + movement.date() + " supera lo comprado");
                }
                while (!lots.isEmpty() && lots.peekFirst().pending.signum() == 0) {
                    lots.removeFirst();
                }
            }
            BigDecimal quantity = BigDecimal.ZERO;
            BigDecimal cost = BigDecimal.ZERO;
            for (Lot lot : lots) {
                quantity = quantity.add(lot.pending);
                cost = cost.add(lot.cost());
            }
            State state = new State(movement.date(), quantity, cost.setScale(6, RoundingMode.HALF_EVEN));
            if (!steps.isEmpty() && steps.get(steps.size() - 1).date().equals(movement.date())) {
                steps.set(steps.size() - 1, state);
            } else {
                steps.add(state);
            }
        }
        return List.copyOf(steps);
    }

    /** Lo que se tiene al final de {@code date}: nada si aún no hay operaciones ese día. */
    public static State at(List<State> steps, LocalDate date) {
        int low = 0;
        int high = steps.size() - 1;
        State found = NOTHING;
        while (low <= high) {
            int mid = (low + high) >>> 1;
            if (steps.get(mid).date().isAfter(date)) {
                high = mid - 1;
            } else {
                found = steps.get(mid);
                low = mid + 1;
            }
        }
        return found;
    }
}
