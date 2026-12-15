package com.cfinance.backend.carteras;

import java.math.BigDecimal;

/**
 * Ajustes de una cartera (documento v2.0, sección 9). Se sustituyen los tres a la vez.
 *
 * @param defaultAlternative ISIN de la alternativa por defecto del comparador; vacío o {@code null} para ninguna
 * @param staleDays días naturales desde el último precio tras los que se avisa de dato antiguo (1 a 365)
 * @param priceDeviationPct desviación, en porcentaje (3 = 3 %), que dispara el aviso de precio distinto del
 *     cierre; mayor que 0 y hasta 100, con 2 decimales como máximo
 */
public record SettingsRequest(String defaultAlternative, Integer staleDays, BigDecimal priceDeviationPct) {
}
