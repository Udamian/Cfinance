package com.cfinance.backend.operaciones;

import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * Fecha de valoración (documento v2.0, sección 10): la última fecha de precio común a todos los
 * instrumentos con posición abierta, es decir, la menor de sus últimas fechas. Así una revisión nunca
 * mezcla precios de días distintos. No es «hoy».
 *
 * <p>El instrumento que se revisa cuenta siempre, aunque su posición esté cerrada: de otro modo la fecha
 * podría quedar más allá de sus datos y los rendimientos usarían un cierre viejo como si fuera reciente.
 * Un instrumento sin ningún precio no puede valorarse y se ignora.
 */
final class ValuationDate {

    private ValuationDate() {
    }

    /**
     * @param reviewedIsin instrumento de la operación que se revisa
     * @param tradesByIsin operaciones de la cartera, agrupadas por instrumento
     * @param lastPriceDate última fecha de precio de cada instrumento que tiene precios
     * @return la fecha, o vacío si ninguno de los instrumentos implicados tiene precios
     */
    static Optional<LocalDate> compute(
            String reviewedIsin, Map<String, List<ExistingTrade>> tradesByIsin, Map<String, LocalDate> lastPriceDate) {
        Set<String> involved = new HashSet<>();
        involved.add(reviewedIsin);
        tradesByIsin.forEach((isin, trades) -> {
            if (Holdings.heldOn(trades, LocalDate.MAX).signum() > 0) {
                involved.add(isin);
            }
        });
        return involved.stream()
                .map(lastPriceDate::get)
                .filter(Objects::nonNull)
                .min(LocalDate::compareTo);
    }
}
