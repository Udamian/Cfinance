package com.cfinance.backend.instrumentos;

import java.time.LocalDate;
import java.util.Optional;

/** Instrumento ya validado y normalizado, listo para guardar. */
public record InstrumentDraft(
        String isin,
        String name,
        LocalDate launchDate,
        Listing reference,
        Optional<Listing> backup) {

    public record Listing(Market market, String symbol) {
    }
}
