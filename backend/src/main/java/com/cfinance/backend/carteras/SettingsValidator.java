package com.cfinance.backend.carteras;

import com.cfinance.backend.validacion.ValidationIssue;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/** Reglas numéricas de los ajustes. La alternativa se comprueba en el servicio, que conoce el catálogo. */
final class SettingsValidator {

    static final int MAX_STALE_DAYS = 365;
    private static final BigDecimal MAX_PRICE_DEVIATION_PCT = new BigDecimal("100");
    private static final int PRICE_DEVIATION_DECIMALS = 2;

    private SettingsValidator() {
    }

    static List<ValidationIssue> validate(SettingsRequest request) {
        List<ValidationIssue> errors = new ArrayList<>();

        Integer days = request.staleDays();
        if (days == null) {
            errors.add(issue("UMBRAL_DATO_ANTIGUO_OBLIGATORIO", "staleDays", "Indica los días tras los que un dato es antiguo."));
        } else if (days < 1 || days > MAX_STALE_DAYS) {
            errors.add(issue("UMBRAL_DATO_ANTIGUO_FUERA_DE_RANGO", "staleDays",
                    "Los días deben estar entre 1 y " + MAX_STALE_DAYS + "."));
        }

        BigDecimal pct = request.priceDeviationPct();
        if (pct == null) {
            errors.add(issue("UMBRAL_PRECIO_OBLIGATORIO", "priceDeviationPct", "Indica la desviación que dispara el aviso de precio."));
        } else if (pct.signum() <= 0 || pct.compareTo(MAX_PRICE_DEVIATION_PCT) > 0) {
            errors.add(issue("UMBRAL_PRECIO_FUERA_DE_RANGO", "priceDeviationPct",
                    "La desviación debe ser mayor que 0 y como máximo 100 (3 es un 3 %)."));
        } else if (pct.stripTrailingZeros().scale() > PRICE_DEVIATION_DECIMALS) {
            errors.add(issue("UMBRAL_PRECIO_FORMATO", "priceDeviationPct",
                    "La desviación admite hasta " + PRICE_DEVIATION_DECIMALS + " decimales."));
        }
        return List.copyOf(errors);
    }

    private static ValidationIssue issue(String code, String field, String message) {
        return new ValidationIssue(code, field, message);
    }
}
