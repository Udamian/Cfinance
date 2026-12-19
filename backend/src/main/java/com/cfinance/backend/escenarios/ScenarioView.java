package com.cfinance.backend.escenarios;

import java.time.LocalDate;

/** Escenarios de un activo y un horizonte (documento v2.0, sección 11, punto 6). */
public record ScenarioView(
        String isin, String name, LocalDate lastPriceDate, ScenarioStats scenarios) {
}
