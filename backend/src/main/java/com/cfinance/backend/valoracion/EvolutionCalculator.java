package com.cfinance.backend.valoracion;

import com.cfinance.backend.analisis.PricePoint;
import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;

/**
 * Evolución diaria (documento v2.0, sección 10): para cada día natural entre la primera operación y la fecha
 * de valoración, valor de las inversiones (unidades por el cierre de ese día o el anterior), coste de los
 * lotes abiertos ese día y efectivo. La ganancia es valor menos coste, así que una aportación nueva no se
 * confunde con rentabilidad. El patrimonio es inversiones más efectivo.
 *
 * <p>Si un día un instrumento aún no tiene ningún cierre, cuenta por su coste (no aporta ganancia ni pérdida).
 */
public final class EvolutionCalculator {

    /** Un día de la evolución. Todo en euros con 6 decimales. */
    // Con su nombre corto («Point») chocaría en OpenAPI con el punto de la serie de precios y uno pisaría al otro.
    @Schema(name = "EvolutionPoint")
    public record Point(
            LocalDate date, BigDecimal investments, BigDecimal cost, BigDecimal gain, BigDecimal cash,
            BigDecimal patrimony) {
    }

    private record Track(Holding holding, List<CostBasis.State> steps) {
    }

    private EvolutionCalculator() {
    }

    /**
     * @param cashOn efectivo al final de una fecha
     * @return la serie; vacía si no hay operaciones o la primera es posterior a {@code valuationDate}
     */
    public static List<Point> compute(List<Holding> holdings, Function<LocalDate, BigDecimal> cashOn, LocalDate valuationDate) {
        Optional<LocalDate> first = holdings.stream()
                .flatMap(h -> h.movements().stream())
                .map(Movement::date)
                .min(Comparator.naturalOrder());
        if (first.isEmpty() || first.get().isAfter(valuationDate)) {
            return List.of();
        }
        List<Track> tracks = holdings.stream().map(h -> new Track(h, CostBasis.steps(h.movements()))).toList();
        List<Point> points = new ArrayList<>();
        for (LocalDate day = first.get(); !day.isAfter(valuationDate); day = day.plusDays(1)) {
            BigDecimal investments = BigDecimal.ZERO;
            BigDecimal cost = BigDecimal.ZERO;
            for (Track track : tracks) {
                CostBasis.State state = CostBasis.at(track.steps(), day);
                if (state.quantity().signum() == 0) {
                    continue;
                }
                Optional<PricePoint> close = track.holding().prices().closeOnOrBefore(day);
                investments = investments.add(close.isPresent()
                        ? state.quantity().multiply(close.get().close())
                        : state.cost());
                cost = cost.add(state.cost());
            }
            BigDecimal cash = cashOn.apply(day);
            investments = investments.setScale(6, RoundingMode.HALF_EVEN);
            points.add(new Point(day, investments, cost, investments.subtract(cost), cash, investments.add(cash)));
        }
        return List.copyOf(points);
    }
}
