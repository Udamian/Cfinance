package com.cfinance.backend.operaciones;

import com.cfinance.backend.analisis.PriceSeries;
import com.cfinance.backend.carteras.PortfolioEntity;
import com.cfinance.backend.carteras.PortfolioRepository;
import com.cfinance.backend.instrumentos.InstrumentEntity;
import com.cfinance.backend.instrumentos.InstrumentRepository;
import com.cfinance.backend.precios.PriceSeriesRepository;
import com.cfinance.backend.validacion.RequestRejectedException;
import com.cfinance.backend.validacion.ValidationIssue;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class TradeService {

    private final OperationRepository operations;
    private final PortfolioRepository portfolios;
    private final InstrumentRepository instruments;
    private final PriceSeriesRepository prices;
    private final Clock clock;

    TradeService(
            OperationRepository operations, PortfolioRepository portfolios, InstrumentRepository instruments,
            PriceSeriesRepository prices, Clock clock) {
        this.operations = operations;
        this.portfolios = portfolios;
        this.instruments = instruments;
        this.prices = prices;
        this.clock = clock;
    }

    /** Valida y guarda una operación. Errores: 422 con la lista; avisos: se devuelven junto a la operación. */
    @Transactional
    public TradeCreated create(TradeRequest request) {
        PortfolioEntity portfolio = requirePortfolio(request.portfolioId());

        String isin = request.isin() == null ? "" : request.isin().strip().toUpperCase(Locale.ROOT);
        Optional<InstrumentEntity> instrument = isin.isEmpty() ? Optional.empty() : instruments.findById(isin);
        PriceSeries series = instrument.isPresent() ? prices.load(isin) : PriceSeries.of(Map.of());
        List<ExistingTrade> existing = isin.isEmpty() ? List.of()
                : operations.findByPortfolioIdAndIsin(portfolio.getId(), isin).stream()
                        .map(e -> new ExistingTrade(e.getId(), e.getDate(), e.getType(), e.getQuantity(), e.getPrice()))
                        .toList();

        TradeContext context = new TradeContext(
                instrument.isPresent(),
                instrument.map(InstrumentEntity::getLaunchDate).orElse(null),
                series,
                existing,
                portfolio.getPriceDeviationPct(),
                portfolio.getStaleDays(),
                LocalDate.now(clock));

        TradeValidation validation = TradeValidator.validate(request, context);
        if (!validation.valid()) {
            throw RequestRejectedException.unprocessable(validation.errors());
        }

        OperationEntity saved = operations.save(new OperationEntity(portfolio.getId(), validation.draft(), Instant.now(clock)));
        return new TradeCreated(TradeView.of(saved), validation.warnings());
    }

    @Transactional(readOnly = true)
    public List<TradeView> list(Long portfolioId) {
        requirePortfolio(portfolioId);
        return operations.findByPortfolioIdOrderByDateDescIdDesc(portfolioId).stream().map(TradeView::of).toList();
    }

    @Transactional(readOnly = true)
    public Optional<TradeView> find(Long id) {
        return operations.findById(id).map(TradeView::of);
    }

    private PortfolioEntity requirePortfolio(Long portfolioId) {
        if (portfolioId == null) {
            throw RequestRejectedException.unprocessable(List.of(
                    new ValidationIssue("CARTERA_OBLIGATORIA", "portfolioId", "Indica la cartera.")));
        }
        return portfolios.findById(portfolioId).orElseThrow(() -> RequestRejectedException.unprocessable(List.of(
                new ValidationIssue("CARTERA_DESCONOCIDA", "portfolioId", "La cartera " + portfolioId + " no existe."))));
    }
}
