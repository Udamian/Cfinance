package com.cfinance.backend.valoracion;

import com.cfinance.backend.analisis.PriceSeries;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Ayudas para las pruebas de valoración. */
final class ValuationTestData {

    private ValuationTestData() {
    }

    static PriceSeries prices(String... entries) {
        Map<LocalDate, BigDecimal> closes = new LinkedHashMap<>();
        for (String entry : entries) {
            String[] parts = entry.split("=");
            closes.put(LocalDate.parse(parts[0]), new BigDecimal(parts[1]));
        }
        return PriceSeries.of(closes);
    }

    static Movement buy(long id, String date, String quantity, String cost) {
        return new Movement(id, LocalDate.parse(date), true, new BigDecimal(quantity), new BigDecimal(cost));
    }

    static Movement sell(long id, String date, String quantity) {
        return new Movement(id, LocalDate.parse(date), false, new BigDecimal(quantity), null);
    }

    static Holding holding(String isin, PriceSeries prices, Movement... movements) {
        return new Holding(isin, "Fondo " + isin, List.of(movements), prices);
    }
}
