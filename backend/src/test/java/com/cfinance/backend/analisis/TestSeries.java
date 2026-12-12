package com.cfinance.backend.analisis;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.Map;

/** Ayudas para las pruebas del análisis. */
final class TestSeries {

    private TestSeries() {
    }

    /** {@code of("2025-06-30=110", "2025-07-30=121")}. */
    static PriceSeries of(String... entries) {
        Map<LocalDate, BigDecimal> closes = new LinkedHashMap<>();
        for (String entry : entries) {
            String[] parts = entry.split("=");
            closes.put(LocalDate.parse(parts[0]), new BigDecimal(parts[1]));
        }
        return PriceSeries.of(closes);
    }

    static LocalDate date(String iso) {
        return LocalDate.parse(iso);
    }

    /** Compara por valor (no por escala) y exige la escala de 8 decimales de la base de datos. */
    static void assertFraction(String expected, BigDecimal actual) {
        assertEquals(0, new BigDecimal(expected).compareTo(actual), "esperado " + expected + " pero fue " + actual);
        assertEquals(Fractions.SCALE, actual.scale(), "escala de " + actual);
    }
}
