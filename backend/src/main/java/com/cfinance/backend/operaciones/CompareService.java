package com.cfinance.backend.operaciones;

import com.cfinance.backend.analisis.AlternativeComparator;
import com.cfinance.backend.analisis.AnalysisNote;
import com.cfinance.backend.analisis.PriceSeries;
import com.cfinance.backend.analisis.PurchaseAnalysis;
import com.cfinance.backend.analisis.PurchaseAnalyzer;
import com.cfinance.backend.carteras.PortfolioEntity;
import com.cfinance.backend.carteras.PortfolioRepository;
import com.cfinance.backend.instrumentos.InstrumentEntity;
import com.cfinance.backend.instrumentos.InstrumentRepository;
import com.cfinance.backend.precios.PriceSeriesRepository;
import com.cfinance.backend.validacion.RequestRejectedException;
import com.cfinance.backend.validacion.ValidationIssue;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Compara una compra con la misma inversión en otro ETF del catálogo. */
@Service
public class CompareService {

    private final OperationRepository operations;
    private final PortfolioRepository portfolios;
    private final InstrumentRepository instruments;
    private final PriceSeriesRepository prices;
    private final ReviewService reviews;

    CompareService(
            OperationRepository operations, PortfolioRepository portfolios, InstrumentRepository instruments,
            PriceSeriesRepository prices, ReviewService reviews) {
        this.operations = operations;
        this.portfolios = portfolios;
        this.instruments = instruments;
        this.prices = prices;
        this.reviews = reviews;
    }

    /**
     * @param alt ISIN de la alternativa; si es {@code null}, la de los ajustes de la cartera (o la siguiente del
     *     catálogo si coincide con el activo de la compra)
     * @return vacío si la operación no existe
     */
    @Transactional(readOnly = true)
    public Optional<TradeComparison> compare(Long tradeId, String alt) {
        Optional<OperationEntity> found = operations.findById(tradeId);
        if (found.isEmpty()) {
            return Optional.empty();
        }
        OperationEntity trade = found.get();
        if (trade.getType() != TradeType.BUY) {
            throw rejected(422, "COMPARAR_SOLO_COMPRAS", "id", "Solo se comparan las compras.");
        }
        PriceSeries own = ownSeries(trade);
        return Optional.of(compareWith(trade, own, resolveAlternative(trade, alt)));
    }

    /**
     * La compra frente a todos los instrumentos del catálogo (documento v2.0, sección 15.2: la demo estática la
     * sirve como un único fichero por operación). Los que no tenían precios ese día van aparte, con su motivo.
     *
     * @return vacío si la operación no existe
     */
    @Transactional(readOnly = true)
    public Optional<TradeAlternatives> compareAll(Long tradeId) {
        Optional<OperationEntity> found = operations.findById(tradeId);
        if (found.isEmpty()) {
            return Optional.empty();
        }
        OperationEntity trade = found.get();
        if (trade.getType() != TradeType.BUY) {
            throw rejected(422, "COMPARAR_SOLO_COMPRAS", "id", "Solo se comparan las compras.");
        }
        PriceSeries own = ownSeries(trade);

        List<InstrumentEntity> catalog = instruments.findAll().stream()
                .filter(InstrumentEntity::isInCatalog)
                .sorted(Comparator.comparing(InstrumentEntity::getIsin))
                .toList();
        List<TradeComparison> comparisons = new java.util.ArrayList<>();
        List<TradeAlternatives.Skipped> skipped = new java.util.ArrayList<>();
        for (InstrumentEntity candidate : catalog) {
            if (candidate.getIsin().equals(trade.getIsin())) {
                continue;
            }
            if (prices.load(candidate.getIsin()).upTo(trade.getDate()).isEmpty()) {
                skipped.add(new TradeAlternatives.Skipped(candidate.getIsin(), candidate.getName(),
                        "No tenía precios en o antes del " + trade.getDate() + "."));
                continue;
            }
            comparisons.add(compareWith(trade, own, candidate));
        }
        PortfolioEntity portfolio = portfolios.findById(trade.getPortfolioId()).orElseThrow();
        String preferred = AlternativeChoice.defaultFor(
                trade.getIsin(), portfolio.getDefaultAlternative(), catalog.stream().map(InstrumentEntity::getIsin).toList())
                .filter(isin -> comparisons.stream().anyMatch(c -> c.alternativeIsin().equals(isin)))
                .orElse(null);
        BigDecimal capital = PurchaseCost.of(trade.getQuantity(), trade.getPrice(), trade.getCommission(), trade.getAmountEur());
        return Optional.of(new TradeAlternatives(TradeView.of(trade), capital, preferred, comparisons, skipped));
    }

    private PriceSeries ownSeries(OperationEntity trade) {
        PriceSeries own = prices.load(trade.getIsin());
        if (own.upTo(trade.getDate()).isEmpty()) {
            throw rejected(409, "REVISION_SIN_PRECIOS", "id", "No hay precios de este instrumento en o antes del "
                    + trade.getDate() + ". Lanza el recolector o revisa la fecha de la operación.");
        }
        return own;
    }

    private TradeComparison compareWith(OperationEntity trade, PriceSeries own, InstrumentEntity alternative) {
        PriceSeries altSeries = prices.load(alternative.getIsin());
        if (altSeries.upTo(trade.getDate()).isEmpty()) {
            throw rejected(409, "ALTERNATIVA_SIN_PRECIOS", "alt", alternative.getName()
                    + " no tenía precios en o antes del " + trade.getDate() + ".");
        }

        // La comparación solo llega hasta donde hay datos de las dos series.
        LocalDate valuation = reviews.valuationDateOf(trade);
        if (altSeries.lastDate().isBefore(valuation)) {
            valuation = altSeries.lastDate().isBefore(trade.getDate()) ? trade.getDate() : altSeries.lastDate();
        }
        PurchaseAnalysis ownAnalysis = PurchaseAnalyzer.analyze(own, trade.getDate(), valuation);
        PurchaseAnalysis altAnalysis = PurchaseAnalyzer.analyze(altSeries, trade.getDate(), valuation);
        BigDecimal capital = PurchaseCost.of(trade.getQuantity(), trade.getPrice(), trade.getCommission(), trade.getAmountEur());

        List<TradeReview.NoteView> notes = altAnalysis.notes().stream()
                .filter(n -> n.code() == AnalysisNote.Code.CIERRE_ANTERIOR_USADO || n.code() == AnalysisNote.Code.SERIE_RESPALDO)
                .map(n -> new TradeReview.NoteView(n.code().name(), "alternativa: " + n.detail()))
                .toList();
        return new TradeComparison(
                TradeView.of(trade), alternative.getIsin(), alternative.getName(), capital, valuation,
                altAnalysis.entryClose(), altAnalysis.entryCloseDate(),
                AlternativeComparator.compare(capital, ownAnalysis.horizons(), altAnalysis.horizons()), notes);
    }

    private InstrumentEntity resolveAlternative(OperationEntity trade, String alt) {
        if (alt != null && !alt.isBlank()) {
            String isin = alt.strip().toUpperCase(java.util.Locale.ROOT);
            InstrumentEntity chosen = instruments.findById(isin).orElseThrow(() ->
                    rejected(422, "ALTERNATIVA_DESCONOCIDA", "alt", "El instrumento " + isin + " no está dado de alta."));
            if (!chosen.isInCatalog()) {
                throw rejected(422, "ALTERNATIVA_FUERA_DE_CATALOGO", "alt", "Solo se compara con instrumentos del catálogo.");
            }
            if (chosen.getIsin().equals(trade.getIsin())) {
                throw rejected(422, "ALTERNATIVA_IGUAL_AL_ACTIVO", "alt", "La alternativa es el propio activo de la compra.");
            }
            return chosen;
        }
        List<InstrumentEntity> catalog = instruments.findAll().stream()
                .filter(InstrumentEntity::isInCatalog)
                .sorted(Comparator.comparing(InstrumentEntity::getIsin))
                .toList();
        PortfolioEntity portfolio = portfolios.findById(trade.getPortfolioId()).orElseThrow();
        String chosen = AlternativeChoice.defaultFor(
                trade.getIsin(), portfolio.getDefaultAlternative(), catalog.stream().map(InstrumentEntity::getIsin).toList())
                .orElseThrow(() -> rejected(409, "SIN_ALTERNATIVA", "alt",
                        "No hay otro instrumento en el catálogo con el que comparar."));
        return catalog.stream().filter(i -> i.getIsin().equals(chosen)).findFirst().orElseThrow();
    }

    private static RequestRejectedException rejected(int status, String code, String field, String message) {
        List<ValidationIssue> issues = List.of(new ValidationIssue(code, field, message));
        return status == 409 ? RequestRejectedException.conflict(issues) : RequestRejectedException.unprocessable(issues);
    }
}
