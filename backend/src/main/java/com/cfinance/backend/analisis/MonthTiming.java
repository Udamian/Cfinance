package com.cfinance.backend.analisis;

import java.math.BigDecimal;

/**
 * Timing frente a azar de una compra (documento v2.0, sección 11, punto 7): qué tal fue el día elegido
 * frente a los demás días de su mes. Es una medida <b>posterior al hecho</b> (usa el mes completo), no un
 * contexto de entrada, y solo existe cuando el mes ya ha terminado en la fecha de valoración.
 *
 * <p>Un percentil no distingue habilidad de suerte, y con unos 20 días de cotización la medida es tosca: quien
 * la muestre debe decirlo. {@code tradingDays} permite mostrar con cuántos días se calculó.
 *
 * @param month el mes de la compra, como {@code 2025-06}
 * @param available falso si el mes aún no ha terminado o no hay ningún cierre en él; entonces lo demás es
 *     {@code null} (salvo {@code tradingDays})
 * @param tradingDays días con cierre en el mes
 * @param percentileHigher fracción de los días del mes con un cierre <b>más alto</b> que el de la entrada
 *     (0,8 = el 80 %): cuanto mayor, mejor entrada
 * @param meanClose media de los cierres del mes
 * @param differenceFromMean cierre de entrada frente a la media del mes, como fracción (-0,1 = un 10 % por debajo)
 */
public record MonthTiming(
        String month,
        boolean available,
        int tradingDays,
        BigDecimal percentileHigher,
        BigDecimal meanClose,
        BigDecimal differenceFromMean) {
}
