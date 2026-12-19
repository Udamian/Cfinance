package com.cfinance.backend.escenarios;

import com.cfinance.backend.analisis.PriceSeries;
import com.cfinance.backend.instrumentos.InstrumentEntity;
import com.cfinance.backend.instrumentos.InstrumentRepository;
import com.cfinance.backend.operaciones.OpenLotsService;
import com.cfinance.backend.precios.PriceSeriesRepository;
import com.cfinance.backend.validacion.RequestRejectedException;
import com.cfinance.backend.validacion.ValidationIssue;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ScenarioService {

    /** Horizontes que se ofrecen, en meses. */
    static final List<Integer> HORIZONS = List.of(1, 3, 6, 12, 24, 36, 60);

    private final InstrumentRepository instruments;
    private final PriceSeriesRepository prices;
    private final OpenLotsService openLots;

    ScenarioService(InstrumentRepository instruments, PriceSeriesRepository prices, OpenLotsService openLots) {
        this.instruments = instruments;
        this.prices = prices;
        this.openLots = openLots;
    }

    /** @return vacío si el instrumento no existe o no tiene precios */
    @Transactional(readOnly = true)
    public Optional<ScenarioView> scenarios(String isin, int horizonMonths) {
        if (!HORIZONS.contains(horizonMonths)) {
            throw RequestRejectedException.unprocessable(List.of(new ValidationIssue(
                    "HORIZONTE_NO_VALIDO", "horizon", "El horizonte debe ser uno de " + HORIZONS + " meses.")));
        }
        Optional<InstrumentEntity> instrument = instruments.findById(isin.strip().toUpperCase(java.util.Locale.ROOT));
        if (instrument.isEmpty()) {
            return Optional.empty();
        }
        PriceSeries series = prices.load(instrument.get().getIsin());
        if (series.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(new ScenarioView(
                instrument.get().getIsin(), instrument.get().getName(), series.lastDate(),
                ScenarioCalculator.compute(series, horizonMonths)));
    }

    /** Las compras abiertas de la cartera frente a la historia del mismo activo al mismo plazo transcurrido. */
    @Transactional(readOnly = true)
    public List<InProgressView> inProgress(Long portfolioId) {
        List<InProgressView> rows = new ArrayList<>();
        for (OpenLotsService.OpenLot lot : openLots.open(portfolioId)) {
            PriceSeries series = prices.load(lot.isin());
            String name = instruments.findById(lot.isin()).map(InstrumentEntity::getName).orElse(lot.isin());
            Optional<com.cfinance.backend.analisis.PricePoint> entry = series.closeOnOrBefore(lot.date());
            if (series.isEmpty() || entry.isEmpty()) {
                rows.add(new InProgressView(lot.purchaseId(), lot.isin(), name, lot.date(), 0, null, null, 0, true, false));
                continue;
            }
            int elapsed = (int) ChronoUnit.MONTHS.between(lot.date(), series.lastDate());
            BigDecimal result = series.closeOnOrBefore(series.lastDate()).orElseThrow().close()
                    .divide(entry.get().close(), 12, RoundingMode.HALF_EVEN).subtract(BigDecimal.ONE).setScale(8, RoundingMode.HALF_EVEN);
            if (elapsed < 1) {
                rows.add(new InProgressView(lot.purchaseId(), lot.isin(), name, lot.date(), 0, result, null, 0, true, false));
                continue;
            }
            double[] windows = ScenarioCalculator.windowResults(series, elapsed);
            ScenarioStats stats = ScenarioCalculator.compute(series, elapsed);
            Integer percentile = stats.enough() ? ScenarioCalculator.percentileOf(windows, result.doubleValue()) : null;
            rows.add(new InProgressView(lot.purchaseId(), lot.isin(), name, lot.date(), elapsed, result, percentile,
                    stats.windows(), stats.shortHistory(), stats.enough()));
        }
        return List.copyOf(rows);
    }
}
