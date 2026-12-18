package com.cfinance.backend.valoracion;

import com.cfinance.backend.analisis.PriceSeries;
import com.cfinance.backend.carteras.PortfolioEntity;
import com.cfinance.backend.carteras.PortfolioRepository;
import com.cfinance.backend.efectivo.CashCalculator;
import com.cfinance.backend.efectivo.CashEntity;
import com.cfinance.backend.efectivo.CashRepository;
import com.cfinance.backend.efectivo.CashSegment;
import com.cfinance.backend.instrumentos.InstrumentEntity;
import com.cfinance.backend.instrumentos.InstrumentRepository;
import com.cfinance.backend.operaciones.OperationEntity;
import com.cfinance.backend.operaciones.OperationRepository;
import com.cfinance.backend.operaciones.PurchaseCost;
import com.cfinance.backend.operaciones.TradeType;
import com.cfinance.backend.precios.PriceSeriesRepository;
import com.cfinance.backend.validacion.RequestRejectedException;
import com.cfinance.backend.validacion.ValidationIssue;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Valoración y evolución de una cartera con las operaciones, los precios y el efectivo guardados. */
@Service
public class PortfolioValuationService {

    private final PortfolioRepository portfolios;
    private final OperationRepository operations;
    private final InstrumentRepository instruments;
    private final PriceSeriesRepository prices;
    private final CashRepository cash;
    private final Clock clock;

    PortfolioValuationService(
            PortfolioRepository portfolios, OperationRepository operations, InstrumentRepository instruments,
            PriceSeriesRepository prices, CashRepository cash, Clock clock) {
        this.portfolios = portfolios;
        this.operations = operations;
        this.instruments = instruments;
        this.prices = prices;
        this.cash = cash;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public PositionsView positions(Long portfolioId) {
        PortfolioEntity portfolio = requirePortfolio(portfolioId);
        Valuation valuation = PositionsCalculator.compute(holdings(portfolioId));
        return PositionsView.of(portfolio, valuation, LocalDate.now(clock));
    }

    /** Evolución de toda la cartera: inversiones, coste, efectivo y patrimonio. */
    @Transactional(readOnly = true)
    public EvolutionView evolution(Long portfolioId) {
        return evolution(portfolioId, null);
    }

    /**
     * Evolución de la cartera o, con {@code isin}, solo de ese instrumento (sin efectivo, así que su patrimonio es
     * su valor). La serie acaba en la misma fecha que la de la cartera para que todas las líneas se puedan
     * dibujar juntas.
     */
    @Transactional(readOnly = true)
    public EvolutionView evolution(Long portfolioId, String isin) {
        requirePortfolio(portfolioId);
        List<Holding> all = holdings(portfolioId);
        List<Holding> holdings = all;
        if (isin != null && !isin.isBlank()) {
            String wanted = isin.strip().toUpperCase(java.util.Locale.ROOT);
            holdings = all.stream().filter(h -> h.isin().equals(wanted)).toList();
            if (holdings.isEmpty()) {
                throw RequestRejectedException.unprocessable(List.of(new ValidationIssue(
                        "ISIN_SIN_OPERACIONES", "isin", "La cartera no tiene operaciones de " + wanted + ".")));
            }
        }
        boolean single = holdings != all;
        LocalDate end = PositionsCalculator.compute(all).valuationDate();
        if (end == null) {
            // Sin posiciones abiertas (todo vendido): la serie llega hasta la última operación.
            end = all.stream().flatMap(h -> h.movements().stream()).map(Movement::date)
                    .max(Comparator.naturalOrder()).orElse(null);
        }
        if (end == null) {
            return new EvolutionView(portfolioId, null, List.of());
        }
        List<CashSegment> segments = cash.findByPortfolioIdOrderByNameAscSinceAsc(portfolioId).stream()
                .map(CashEntity::toSegment).toList();
        Function<LocalDate, BigDecimal> cashOn = single
                ? day -> BigDecimal.ZERO.setScale(6)
                : day -> CashCalculator.balanceOn(segments, day);
        return new EvolutionView(portfolioId, end, EvolutionCalculator.compute(holdings, cashOn, end));
    }

    private List<Holding> holdings(Long portfolioId) {
        Map<String, List<OperationEntity>> byIsin = operations.findByPortfolioId(portfolioId).stream()
                .collect(Collectors.groupingBy(OperationEntity::getIsin, LinkedHashMap::new, Collectors.toList()));
        Map<String, String> names = instruments.findAllById(byIsin.keySet()).stream()
                .collect(Collectors.toMap(InstrumentEntity::getIsin, InstrumentEntity::getName));
        List<Holding> holdings = new ArrayList<>();
        byIsin.forEach((isin, trades) -> {
            PriceSeries series = prices.load(isin);
            List<Movement> movements = trades.stream().map(PortfolioValuationService::movementOf).toList();
            holdings.add(new Holding(isin, names.getOrDefault(isin, isin), movements, series));
        });
        return holdings;
    }

    private static Movement movementOf(OperationEntity trade) {
        boolean buy = trade.getType() == TradeType.BUY;
        return new Movement(trade.getId(), trade.getDate(), buy, trade.getQuantity(),
                buy ? PurchaseCost.of(trade.getQuantity(), trade.getPrice(), trade.getCommission(), trade.getAmountEur()) : null);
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
