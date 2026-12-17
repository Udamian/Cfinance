package com.cfinance.backend.precios;

import com.cfinance.backend.analisis.PricePoint;
import com.cfinance.backend.analisis.PriceSeries;
import com.cfinance.backend.carteras.PortfolioRepository;
import com.cfinance.backend.instrumentos.InstrumentEntity;
import com.cfinance.backend.instrumentos.InstrumentRepository;
import com.cfinance.backend.operaciones.OperationEntity;
import com.cfinance.backend.operaciones.OperationRepository;
import com.cfinance.backend.validacion.RequestRejectedException;
import com.cfinance.backend.validacion.ValidationIssue;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Serie de precios de un instrumento con las marcas de las operaciones de una cartera. */
@Service
public class PriceHistoryService {

    private final InstrumentRepository instruments;
    private final PriceSeriesRepository prices;
    private final OperationRepository operations;
    private final PortfolioRepository portfolios;

    PriceHistoryService(
            InstrumentRepository instruments, PriceSeriesRepository prices, OperationRepository operations,
            PortfolioRepository portfolios) {
        this.instruments = instruments;
        this.prices = prices;
        this.operations = operations;
        this.portfolios = portfolios;
    }

    /**
     * @param portfolioId cartera cuyas operaciones se marcan; {@code null} para no marcar ninguna
     * @param from primera fecha de la serie; {@code null} para toda
     * @return vacío si el instrumento no existe
     */
    @Transactional(readOnly = true)
    public Optional<PriceHistoryView> history(String isin, Long portfolioId, LocalDate from) {
        Optional<InstrumentEntity> instrument = instruments.findById(isin.strip().toUpperCase(Locale.ROOT));
        if (instrument.isEmpty()) {
            return Optional.empty();
        }
        if (portfolioId != null && !portfolios.existsById(portfolioId)) {
            throw RequestRejectedException.unprocessable(List.of(new ValidationIssue("CARTERA_DESCONOCIDA",
                    "portfolioId", "La cartera " + portfolioId + " no existe.")));
        }
        String key = instrument.get().getIsin();
        PriceSeries series = prices.load(key);
        List<PriceHistoryView.Point> points = series.isEmpty()
                ? List.of()
                : series.between(from != null && from.isAfter(series.firstDate()) ? from : series.firstDate(), series.lastDate())
                        .stream()
                        .map((PricePoint p) -> new PriceHistoryView.Point(p.date(), p.close(), series.isBackup(p.date())))
                        .toList();
        List<PriceHistoryView.Mark> marks = portfolioId == null
                ? List.of()
                : operations.findByPortfolioIdAndIsin(portfolioId, key).stream()
                        .sorted(Comparator.comparing(OperationEntity::getDate).thenComparing(OperationEntity::getId))
                        .map(t -> new PriceHistoryView.Mark(t.getId(), t.getDate(), t.getType().name().toLowerCase(Locale.ROOT),
                                t.getQuantity(), t.getPrice()))
                        .toList();
        return Optional.of(new PriceHistoryView(key, instrument.get().getName(), points, marks));
    }
}
