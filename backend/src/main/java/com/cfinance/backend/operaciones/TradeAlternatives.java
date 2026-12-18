package com.cfinance.backend.operaciones;

import java.math.BigDecimal;
import java.util.List;

/**
 * La misma compra frente a todos los instrumentos del catálogo (documento v2.0, secciones 11.4 y 15.2).
 *
 * @param capitalEur lo pagado, igual para todas las alternativas
 * @param defaultAlternative ISIN de la alternativa elegida en los ajustes (o la siguiente del catálogo si coincide
 *     con el activo de la compra); {@code null} si no hay ninguna con datos
 * @param alternatives una comparación por instrumento del catálogo con precios, ordenadas por ISIN
 * @param skipped los instrumentos del catálogo sin precios el día de la compra
 */
public record TradeAlternatives(
        TradeView trade,
        BigDecimal capitalEur,
        String defaultAlternative,
        List<TradeComparison> alternatives,
        List<Skipped> skipped) {

    /** Un instrumento del catálogo que no se pudo comparar. */
    public record Skipped(String isin, String name, String reason) {
    }
}
