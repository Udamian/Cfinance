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
import java.util.ArrayList;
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
    private final LotService lotService;
    private final Clock clock;

    TradeService(
            OperationRepository operations, PortfolioRepository portfolios, InstrumentRepository instruments,
            PriceSeriesRepository prices, LotService lotService, Clock clock) {
        this.operations = operations;
        this.portfolios = portfolios;
        this.instruments = instruments;
        this.prices = prices;
        this.lotService = lotService;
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
        lotService.rebuild(portfolio.getId(), saved.getIsin());
        return new TradeCreated(TradeView.of(saved), validation.warnings());
    }

    /**
     * Corrige una operación con las mismas reglas que un alta. Las demás operaciones del instrumento
     * deben seguir cubiertas (no se puede dejar sin compra una venta) y los lotes se recalculan. No se puede
     * mover una operación a otra cartera. Vacío si no existe.
     */
    @Transactional
    public Optional<TradeCreated> update(Long id, TradeRequest request) {
        Optional<OperationEntity> found = operations.findById(id);
        if (found.isEmpty()) {
            return Optional.empty();
        }
        OperationEntity operation = found.get();
        if (request.portfolioId() != null && !request.portfolioId().equals(operation.getPortfolioId())) {
            throw RequestRejectedException.unprocessable(List.of(new ValidationIssue("CARTERA_NO_CAMBIABLE",
                    "portfolioId", "Una operación no se puede mover a otra cartera.")));
        }
        PortfolioEntity portfolio = requirePortfolio(operation.getPortfolioId());
        String previousIsin = operation.getIsin();

        String isin = request.isin() == null ? "" : request.isin().strip().toUpperCase(Locale.ROOT);
        Optional<InstrumentEntity> instrument = isin.isEmpty() ? Optional.empty() : instruments.findById(isin);
        PriceSeries series = instrument.isPresent() ? prices.load(isin) : PriceSeries.of(Map.of());
        TradeContext context = new TradeContext(
                instrument.isPresent(),
                instrument.map(InstrumentEntity::getLaunchDate).orElse(null),
                series,
                othersOf(portfolio.getId(), isin, id),
                portfolio.getPriceDeviationPct(),
                portfolio.getStaleDays(),
                LocalDate.now(clock));

        TradeValidation validation = TradeValidator.validate(request, context);
        List<ValidationIssue> errors = new ArrayList<>(validation.errors());
        if (validation.valid() && !validation.draft().isin().equals(previousIsin)) {
            // Se saca de su instrumento anterior: lo que queda allí debe seguir cubierto.
            TradeValidator.validateRemoval(othersOf(portfolio.getId(), previousIsin, id)).ifPresent(errors::add);
        }
        if (!errors.isEmpty()) {
            throw RequestRejectedException.unprocessable(errors);
        }

        operation.apply(validation.draft(), Instant.now(clock));
        lotService.rebuild(portfolio.getId(), operation.getIsin());
        if (!operation.getIsin().equals(previousIsin)) {
            lotService.rebuild(portfolio.getId(), previousIsin);
        }
        return Optional.of(new TradeCreated(TradeView.of(operation), validation.warnings()));
    }

    /** Borra una operación si las que quedan siguen cubiertas. {@code false} si no existe. */
    @Transactional
    public boolean delete(Long id) {
        Optional<OperationEntity> found = operations.findById(id);
        if (found.isEmpty()) {
            return false;
        }
        OperationEntity operation = found.get();
        Optional<ValidationIssue> problem =
                TradeValidator.validateRemoval(othersOf(operation.getPortfolioId(), operation.getIsin(), id));
        if (problem.isPresent()) {
            throw RequestRejectedException.unprocessable(List.of(problem.get()));
        }
        operations.delete(operation);
        operations.flush();
        lotService.rebuild(operation.getPortfolioId(), operation.getIsin());
        return true;
    }

    /** Las operaciones de un instrumento en una cartera, sin la indicada. */
    private List<ExistingTrade> othersOf(Long portfolioId, String isin, Long excludedId) {
        if (isin.isEmpty()) {
            return List.of();
        }
        return operations.findByPortfolioIdAndIsin(portfolioId, isin).stream()
                .filter(e -> !e.getId().equals(excludedId))
                .map(e -> new ExistingTrade(e.getId(), e.getDate(), e.getType(), e.getQuantity(), e.getPrice()))
                .toList();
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
