package com.cfinance.backend.analisis;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.NavigableMap;
import java.util.Objects;
import java.util.Optional;
import java.util.TreeMap;

/**
 * Serie inmutable de cierres diarios de un instrumento, en euros.
 *
 * <p>Puede ser el resultado de empalmar un listado de respaldo con el de referencia
 * (documento v2.0, sección 7.5): el respaldo solo aporta fechas anteriores a la primera fecha de la
 * referencia y no se reescala. La frontera del empalme queda registrada para poder anotarla.
 */
public final class PriceSeries {

    private final NavigableMap<LocalDate, BigDecimal> closes;
    private final LocalDate backupBoundary;

    private PriceSeries(NavigableMap<LocalDate, BigDecimal> closes, LocalDate backupBoundary) {
        this.closes = closes;
        this.backupBoundary = backupBoundary;
    }

    /** Serie sin empalme. Todos los cierres deben ser mayores que cero. */
    public static PriceSeries of(Map<LocalDate, BigDecimal> closes) {
        Objects.requireNonNull(closes, "closes");
        NavigableMap<LocalDate, BigDecimal> copy = new TreeMap<>();
        closes.forEach((date, close) -> {
            Objects.requireNonNull(date, "date");
            if (close == null || close.signum() <= 0) {
                throw new IllegalArgumentException("El cierre de " + date + " debe ser mayor que cero");
            }
            copy.put(date, close);
        });
        return new PriceSeries(copy, null);
    }

    /**
     * Empalma el respaldo con la referencia: los cierres de la referencia y, antes de su primera fecha,
     * los del respaldo. Los cierres del respaldo desde esa fecha en adelante se descartan.
     */
    public static PriceSeries splice(PriceSeries reference, PriceSeries backup) {
        if (reference.isEmpty()) {
            throw new IllegalArgumentException("La serie de referencia no puede estar vacía");
        }
        LocalDate boundary = reference.firstDate();
        NavigableMap<LocalDate, BigDecimal> merged = new TreeMap<>(reference.closes);
        NavigableMap<LocalDate, BigDecimal> before = backup.closes.headMap(boundary, false);
        merged.putAll(before);
        return new PriceSeries(merged, before.isEmpty() ? null : boundary);
    }

    public boolean isEmpty() {
        return closes.isEmpty();
    }

    public LocalDate firstDate() {
        return closes.firstKey();
    }

    public LocalDate lastDate() {
        return closes.lastKey();
    }

    /** Cierre de esa fecha o, si ese día no cotizó, el más reciente anterior. */
    public Optional<PricePoint> closeOnOrBefore(LocalDate date) {
        Map.Entry<LocalDate, BigDecimal> entry = closes.floorEntry(date);
        return entry == null ? Optional.empty() : Optional.of(new PricePoint(entry.getKey(), entry.getValue()));
    }

    /** Cierres entre dos fechas, ambas incluidas, en orden cronológico. */
    public List<PricePoint> between(LocalDate from, LocalDate toInclusive) {
        if (toInclusive.isBefore(from)) {
            return List.of();
        }
        List<PricePoint> points = new ArrayList<>();
        closes.subMap(from, true, toInclusive, true).forEach((d, c) -> points.add(new PricePoint(d, c)));
        return List.copyOf(points);
    }

    /** La misma serie sin los cierres posteriores a {@code date}. */
    public PriceSeries upTo(LocalDate date) {
        NavigableMap<LocalDate, BigDecimal> head = new TreeMap<>(closes.headMap(date, true));
        boolean keepsBackup = backupBoundary != null && !head.isEmpty() && head.firstKey().isBefore(backupBoundary);
        return new PriceSeries(head, keepsBackup ? backupBoundary : null);
    }

    /** Primera fecha de la referencia, si la serie incluye datos de respaldo anteriores a ella. */
    public Optional<LocalDate> backupBoundary() {
        return Optional.ofNullable(backupBoundary);
    }

    /** Verdadero si el cierre de esa fecha procede del listado de respaldo. */
    public boolean isBackup(LocalDate date) {
        return backupBoundary != null && date.isBefore(backupBoundary);
    }
}
