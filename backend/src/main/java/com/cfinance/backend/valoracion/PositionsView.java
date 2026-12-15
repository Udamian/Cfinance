package com.cfinance.backend.valoracion;

import com.cfinance.backend.carteras.PortfolioEntity;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;

/**
 * Respuesta de {@code GET /positions}: la valoración más el aviso de dato antiguo (días naturales entre la
 * fecha de valoración y hoy, frente al umbral de la cartera; sin calendario de festivos).
 *
 * @param daysSincePrice {@code null} si no hay fecha de valoración
 */
public record PositionsView(
        Long portfolioId,
        LocalDate valuationDate,
        Long daysSincePrice,
        boolean stale,
        int staleThresholdDays,
        List<Valuation.Position> positions,
        BigDecimal value,
        BigDecimal cost,
        BigDecimal gain,
        BigDecimal returnFraction,
        List<String> withoutPrices,
        int tradesAfterValuationDate) {

    static PositionsView of(PortfolioEntity portfolio, Valuation valuation, LocalDate today) {
        Long days = valuation.valuationDate() == null ? null : ChronoUnit.DAYS.between(valuation.valuationDate(), today);
        boolean stale = days != null && days > portfolio.getStaleDays();
        return new PositionsView(portfolio.getId(), valuation.valuationDate(), days, stale, portfolio.getStaleDays(),
                valuation.positions(), valuation.value(), valuation.cost(), valuation.gain(), valuation.returnFraction(),
                valuation.withoutPrices(), valuation.tradesAfterValuationDate());
    }
}
