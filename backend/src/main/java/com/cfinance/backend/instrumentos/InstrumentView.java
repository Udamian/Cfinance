package com.cfinance.backend.instrumentos;

import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;

/** Instrumento tal como lo devuelve la API. */
public record InstrumentView(
        String isin, String name, LocalDate launchDate, boolean inCatalog, List<ListingView> listings) {

    /** Un listado: {@code role} es {@code referencia} o {@code respaldo}; {@code market}, {@code XETRA} o {@code MILAN}. */
    public record ListingView(String role, String market, String symbol) {
    }

    static InstrumentView of(InstrumentEntity instrument, List<ListingEntity> listings) {
        List<ListingView> views = listings.stream()
                // La referencia primero, el respaldo después.
                .sorted(Comparator.comparingInt(l -> ListingEntity.ROLE_REFERENCE.equals(l.getRole()) ? 0 : 1))
                .map(l -> new ListingView(l.getRole(), l.getMarket(), l.getSymbol()))
                .toList();
        return new InstrumentView(
                instrument.getIsin(), instrument.getName(), instrument.getLaunchDate(), instrument.isInCatalog(), views);
    }
}
