package com.cfinance.backend.carteras;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.cfinance.backend.validacion.ValidationIssue;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Reglas numéricas de los ajustes. */
class SettingsValidatorTest {

    private static List<String> codes(Integer days, String pct) {
        return SettingsValidator.validate(new SettingsRequest(null, days, pct == null ? null : new BigDecimal(pct)))
                .stream().map(ValidationIssue::code).toList();
    }

    @Test
    void validValuesPassIncludingTheLimits() {
        assertTrue(codes(5, "3").isEmpty());
        assertTrue(codes(1, "0.01").isEmpty());
        assertTrue(codes(365, "100").isEmpty());
        assertTrue(codes(5, "2.500").isEmpty());
    }

    @Test
    void bothValuesAreRequired() {
        assertEquals(List.of("UMBRAL_DATO_ANTIGUO_OBLIGATORIO", "UMBRAL_PRECIO_OBLIGATORIO"), codes(null, null));
    }

    @Test
    void daysMustBeBetweenOneAndAYear() {
        assertEquals(List.of("UMBRAL_DATO_ANTIGUO_FUERA_DE_RANGO"), codes(0, "3"));
        assertEquals(List.of("UMBRAL_DATO_ANTIGUO_FUERA_DE_RANGO"), codes(-1, "3"));
        assertEquals(List.of("UMBRAL_DATO_ANTIGUO_FUERA_DE_RANGO"), codes(366, "3"));
    }

    @Test
    void theDeviationMustBePositiveAtMostOneHundredAndHaveTwoDecimals() {
        assertEquals(List.of("UMBRAL_PRECIO_FUERA_DE_RANGO"), codes(5, "0"));
        assertEquals(List.of("UMBRAL_PRECIO_FUERA_DE_RANGO"), codes(5, "-1"));
        assertEquals(List.of("UMBRAL_PRECIO_FUERA_DE_RANGO"), codes(5, "100.01"));
        assertEquals(List.of("UMBRAL_PRECIO_FORMATO"), codes(5, "3.001"));
    }
}
