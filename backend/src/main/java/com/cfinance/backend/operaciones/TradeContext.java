package com.cfinance.backend.operaciones;

import com.cfinance.backend.analisis.PriceSeries;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Lo que el validador necesita saber de fuera del formulario. Lo reúne el servicio; así el validador
 * no toca la base de datos ni el reloj y se prueba con datos escritos a mano.
 *
 * @param instrumentKnown el ISIN está dado de alta
 * @param launchDate fecha de lanzamiento del fondo; {@code null} si no se conoce
 * @param series cierres del instrumento (referencia y respaldo ya empalmados); vacía si aún no hay precios
 *     (sin precios no se admiten operaciones)
 * @param existing operaciones de esa cartera y ese ISIN, sin la que se está editando
 * @param priceDeviationPct umbral de aviso por precio distinto del cierre, en puntos porcentuales (3 = 3 %)
 * @param staleDays días naturales desde el último precio a partir de los cuales se avisa
 * @param today fecha de hoy para la persona usuaria
 */
public record TradeContext(
        boolean instrumentKnown,
        LocalDate launchDate,
        PriceSeries series,
        List<ExistingTrade> existing,
        BigDecimal priceDeviationPct,
        int staleDays,
        LocalDate today) {
}
