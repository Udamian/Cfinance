package com.cfinance.backend.valoracion;

import com.cfinance.backend.analisis.PricePoint;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

/**
 * Calcula las posiciones y su valoración a la fecha de valoración: unidades pendientes por el cierre de esa
 * fecha, frente al coste de los lotes abiertos (documento v2.0, sección 10).
 */
public final class PositionsCalculator {

    private PositionsCalculator() {
    }

    public static Valuation compute(List<Holding> holdings) {
        List<Holding> open = holdings.stream().filter(PositionsCalculator::isOpen).toList();
        List<String> withoutPrices = open.stream().filter(h -> h.prices().isEmpty()).map(Holding::isin).sorted().toList();
        List<Holding> priced = open.stream().filter(h -> !h.prices().isEmpty()).toList();
        if (priced.isEmpty()) {
            return new Valuation(null, List.of(), zero(), zero(), zero(), null, withoutPrices, 0);
        }

        LocalDate valuationDate = priced.stream().map(h -> h.prices().lastDate()).min(Comparator.naturalOrder()).orElseThrow();
        LocalDate latest = priced.stream().map(h -> h.prices().lastDate()).max(Comparator.naturalOrder()).orElseThrow();

        List<Valuation.Position> positions = new ArrayList<>();
        BigDecimal totalValue = zero();
        BigDecimal totalCost = zero();
        int after = 0;
        for (Holding holding : priced) {
            after += (int) holding.movements().stream().filter(m -> m.date().isAfter(valuationDate)).count();
            CostBasis.State state = CostBasis.at(CostBasis.steps(holding.movements()), valuationDate);
            if (state.quantity().signum() == 0) {
                continue;
            }
            PricePoint close = holding.prices().closeOnOrBefore(valuationDate).orElseThrow();
            BigDecimal value = state.quantity().multiply(close.close()).setScale(6, RoundingMode.HALF_EVEN);
            BigDecimal gain = value.subtract(state.cost());
            LocalDate lastDate = holding.prices().lastDate();
            positions.add(new Valuation.Position(
                    holding.isin(), holding.name(), state.quantity(), close.close(), close.date(), lastDate,
                    value, state.cost(), gain, ratio(gain, state.cost()),
                    !close.date().equals(valuationDate),
                    lastDate.equals(valuationDate) && latest.isAfter(valuationDate)));
            totalValue = totalValue.add(value);
            totalCost = totalCost.add(state.cost());
        }
        positions.sort(Comparator.comparing(Valuation.Position::value).reversed().thenComparing(Valuation.Position::isin));
        BigDecimal totalGain = totalValue.subtract(totalCost);
        return new Valuation(valuationDate, List.copyOf(positions), totalValue, totalCost, totalGain,
                ratio(totalGain, totalCost), withoutPrices, after);
    }

    /** Posición abierta al final de todas las operaciones (la que decide qué instrumentos se valoran). */
    private static boolean isOpen(Holding holding) {
        BigDecimal balance = BigDecimal.ZERO;
        for (Movement movement : holding.movements()) {
            balance = movement.buy() ? balance.add(movement.quantity()) : balance.subtract(movement.quantity());
        }
        return balance.signum() > 0;
    }

    static BigDecimal ratio(BigDecimal gain, BigDecimal cost) {
        Objects.requireNonNull(gain);
        if (cost.signum() == 0) {
            return null;
        }
        return gain.divide(cost, 8, RoundingMode.HALF_EVEN);
    }

    private static BigDecimal zero() {
        return BigDecimal.ZERO.setScale(6);
    }
}
