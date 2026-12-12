package com.cfinance.backend.operaciones;

import com.cfinance.backend.analisis.PriceSeries;
import com.cfinance.backend.analisis.PurchaseAnalysis;
import com.cfinance.backend.analisis.PurchaseAnalyzer;
import com.cfinance.backend.precios.PriceSeriesRepository;
import com.cfinance.backend.validacion.RequestRejectedException;
import com.cfinance.backend.validacion.ValidationIssue;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Revisa una compra con los precios guardados. Por ahora solo compras; las ventas llegan en la fase 2. */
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
    public Optional<TradeReview> review(Long tradeId) {
        Optional<OperationEntity> found = operations.findById(tradeId);
        if (found.isEmpty()) {
            return Optional.empty();
        }
        OperationEntity trade = found.get();
        if (trade.getType() == TradeType.SELL) {
            throw RequestRejectedException.unprocessable(List.of(new ValidationIssue(
                    "REVISION_DE_VENTA_NO_DISPONIBLE", "id", "La revisión de ventas todavía no está disponible.")));
        }

        PriceSeries series = prices.load(trade.getIsin());
        if (series.upTo(trade.getDate()).isEmpty()) {
            throw RequestRejectedException.conflict(List.of(new ValidationIssue(
                    "REVISION_SIN_PRECIOS", "id", "No hay precios de este instrumento en o antes del " + trade.getDate()
                            + ". Lanza el recolector o revisa la fecha de la operación.")));
        }

        LocalDate valuation = valuationDate(trade).orElse(trade.getDate());
        // Si otro instrumento va muy por detrás, la fecha común puede quedar antes de esta compra: entonces
        // no hay ningún plazo cumplido que mostrar.
        if (valuation.isBefore(trade.getDate())) {
            valuation = trade.getDate();
        }

        PurchaseAnalysis analysis = PurchaseAnalyzer.analyze(series, trade.getDate(), valuation);
        return Optional.of(TradeReview.of(TradeView.of(trade), analysis));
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
