package com.cfinance.backend.operaciones;

import com.cfinance.backend.analisis.MonthTiming;
import com.cfinance.backend.analisis.MonthTimingCalculator;
import com.cfinance.backend.analisis.PriceSeries;
import com.cfinance.backend.analisis.PurchaseAnalysis;
import com.cfinance.backend.analisis.PurchaseAnalyzer;
import com.cfinance.backend.analisis.SaleAnalysis;
import com.cfinance.backend.analisis.SaleAnalyzer;
import com.cfinance.backend.precios.PriceSeriesRepository;
import com.cfinance.backend.validacion.RequestRejectedException;
import com.cfinance.backend.validacion.ValidationIssue;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Revisa una compra o una venta con los precios guardados. */
@Service
public class ReviewService {

    private final OperationRepository operations;
    private final PriceSeriesRepository prices;

    ReviewService(OperationRepository operations, PriceSeriesRepository prices) {
        this.operations = operations;
        this.prices = prices;
    }

    /** Vacío si la operación no existe. */
    @Transactional(readOnly = true)
    public Optional<Review> review(Long tradeId) {
        Optional<OperationEntity> found = operations.findById(tradeId);
        if (found.isEmpty()) {
            return Optional.empty();
        }
        OperationEntity trade = found.get();

        PriceSeries series = prices.load(trade.getIsin());
        if (series.upTo(trade.getDate()).isEmpty()) {
            throw RequestRejectedException.conflict(List.of(new ValidationIssue(
                    "REVISION_SIN_PRECIOS", "id", "No hay precios de este instrumento en o antes del " + trade.getDate()
                            + ". Lanza el recolector o revisa la fecha de la operación.")));
        }

        LocalDate valuation = valuationDateOf(trade);

        if (trade.getType() == TradeType.BUY) {
            PurchaseAnalysis analysis = PurchaseAnalyzer.analyze(series, trade.getDate(), valuation);
            MonthTiming timing = MonthTimingCalculator.compute(series, trade.getDate(), analysis.entryClose(), valuation);
            return Optional.of(TradeReview.of(TradeView.of(trade), analysis, timing));
        }
        return Optional.of(reviewSale(trade, series, valuation));
    }

    private Review reviewSale(OperationEntity sale, PriceSeries series, LocalDate valuation) {
        FifoLedger.Result ledger = FifoLedger.compute(
                operations.findByPortfolioIdAndIsin(sale.getPortfolioId(), sale.getIsin()).stream()
                        .map(e -> new ExistingTrade(e.getId(), e.getDate(), e.getType(), e.getQuantity(), e.getPrice()))
                        .toList());
        BigDecimal proceeds = Proceeds.of(sale.getQuantity(), sale.getPrice(), sale.getCommission(), sale.getAmountEur());
        SaleAnalysis analysis = SaleAnalyzer.analyze(series, sale.getDate(), valuation, sale.getQuantity(), proceeds);
        return SaleReview.of(TradeView.of(sale), analysis, ledger.realizedGain(sale.getId()), ledger.consumedBy(sale.getId()));
    }

    /**
     * Fecha de valoración de la revisión de una operación. Si otro instrumento va muy por detrás, la fecha
     * común puede quedar antes de la operación: entonces no hay ningún plazo cumplido que mostrar y se usa la
     * fecha de la propia operación.
     */
    public LocalDate valuationDateOf(OperationEntity trade) {
        LocalDate valuation = valuationDate(trade).orElse(trade.getDate());
        return valuation.isBefore(trade.getDate()) ? trade.getDate() : valuation;
    }

    private Optional<LocalDate> valuationDate(OperationEntity reviewed) {
        Map<String, List<ExistingTrade>> byIsin = operations.findByPortfolioId(reviewed.getPortfolioId()).stream()
                .collect(Collectors.groupingBy(OperationEntity::getIsin, Collectors.mapping(
                        e -> new ExistingTrade(e.getId(), e.getDate(), e.getType(), e.getQuantity(), e.getPrice()),
                        Collectors.toList())));
        Map<String, LocalDate> lastDates = new HashMap<>();
        for (String isin : byIsin.keySet()) {
            PriceSeries series = prices.load(isin);
            if (!series.isEmpty()) {
                lastDates.put(isin, series.lastDate());
            }
        }
        return ValuationDate.compute(reviewed.getIsin(), byIsin, lastDates);
    }
}
