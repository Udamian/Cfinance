package com.cfinance.backend.analisis;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * La misma inversión a un plazo, en el activo comprado y en una alternativa (documento v2.0, sección 11.4).
 * Las rentabilidades y {@code differencePoints} son fracciones (0,05 = 5 puntos porcentuales); el dinero va en
 * euros con 6 decimales. La diferencia es <b>alternativa menos activo propio</b>: positiva si la alternativa
 * habría acabado más arriba. Todo es {@code null} si el plazo no está disponible en alguno de los dos.
 */
public record HorizonComparison(
        int months,
        LocalDate targetDate,
        boolean available,
        BigDecimal ownReturn,
        BigDecimal altReturn,
        BigDecimal ownValueEur,
        BigDecimal altValueEur,
        BigDecimal differenceEur,
        BigDecimal differencePoints) {
}
