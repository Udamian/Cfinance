package com.cfinance.backend.precios;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

/**
 * Estado de la descarga de un listado (documento v2.0, sección 13, {@code GET /prices/status}). Lo escribe el
 * recolector; el backend solo lo lee.
 *
 * @param role {@code referencia} o {@code respaldo}
 * @param lastDate último cierre guardado; {@code null} si aún no se ha descargado nada
 * @param ageDays días naturales entre {@code lastDate} y hoy; {@code null} si no hay precios
 * @param lastError error de la última descarga, o {@code null} si salió bien
 * @param backupDeviation solo en respaldos: desviación media frente a la referencia, como fracción (0,0075 = 0,75 %)
 */
public record PriceStatusView(
        String isin,
        String name,
        String role,
        String market,
        String symbol,
        LocalDate firstDate,
        LocalDate lastDate,
        Long ageDays,
        Instant lastDownloadAt,
        String lastError,
        BigDecimal backupDeviation) {
}
