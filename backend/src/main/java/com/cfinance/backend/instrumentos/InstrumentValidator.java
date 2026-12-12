package com.cfinance.backend.instrumentos;

import com.cfinance.backend.validacion.ValidationIssue;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * Reglas del alta de un instrumento (documento v2.0, secciones 3 y 12): solo ETF de acumulación,
 * con un listado de referencia en Xetra y, opcionalmente, uno de respaldo en Milán, ambos en euros.
 *
 * <p>Que el listado cotice de verdad en euros lo comprueba el recolector al descargar (rechaza otra
 * divisa y anota el error en {@code cotizacion.ultimo_error}); aquí solo se admiten bolsas en euros.
 *
 * <p>Que el ISIN o el símbolo ya existan es una consulta a la base de datos y la hace el servicio.
 */
public final class InstrumentValidator {

    static final int MAX_NAME_LENGTH = 200;
    private static final Pattern SYMBOL = Pattern.compile("^[A-Z0-9][A-Z0-9-]{0,9}\\.(DE|MI)$");

    private InstrumentValidator() {
    }

    public static InstrumentValidation validate(InstrumentRequest request, LocalDate today) {
        List<ValidationIssue> errors = new ArrayList<>();

        String isin = normalize(request.isin());
        if (isin.isEmpty()) {
            errors.add(issue("ISIN_OBLIGATORIO", "isin", "Indica el ISIN."));
        } else if (!Isin.hasValidFormat(isin)) {
            errors.add(issue("ISIN_FORMATO", "isin",
                    "Un ISIN tiene 12 caracteres: 2 letras de país, 9 letras o cifras y 1 cifra de control."));
        } else if (!Isin.hasValidCheckDigit(isin)) {
            errors.add(issue("ISIN_DIGITO_CONTROL", "isin",
                    "El dígito de control del ISIN no cuadra: revisa si hay un error de tecleo."));
        }

        String name = request.name() == null ? "" : request.name().strip();
        if (name.isEmpty()) {
            errors.add(issue("NOMBRE_OBLIGATORIO", "name", "Indica el nombre del instrumento."));
        } else if (name.length() > MAX_NAME_LENGTH) {
            errors.add(issue("NOMBRE_LARGO", "name", "El nombre admite como máximo " + MAX_NAME_LENGTH + " caracteres."));
        }

        if (!Boolean.TRUE.equals(request.accumulating())) {
            errors.add(issue("DISTRIBUCION_RECHAZADA", "accumulating",
                    "CFinance solo admite ETF de acumulación: un ETF de distribución reparte dividendos "
                            + "que el análisis no cubre."));
        }

        if (request.launchDate() != null && request.launchDate().isAfter(today)) {
            errors.add(issue("LANZAMIENTO_FUTURO", "launchDate", "La fecha de lanzamiento no puede ser futura."));
        }

        InstrumentDraft.Listing reference = listing(request.referenceSymbol(), Market.XETRA,
                "referenceSymbol", "SIMBOLO_REFERENCIA", "de referencia", errors, true);
        InstrumentDraft.Listing backup = listing(request.backupSymbol(), Market.MILAN,
                "backupSymbol", "SIMBOLO_RESPALDO", "de respaldo", errors, false);

        if (!errors.isEmpty()) {
            return new InstrumentValidation(null, List.copyOf(errors));
        }
        return new InstrumentValidation(
                new InstrumentDraft(isin, name, request.launchDate(), reference, Optional.ofNullable(backup)),
                List.of());
    }

    /** Valida un símbolo; devuelve {@code null} si falta (y no es obligatorio) o si hay error. */
    private static InstrumentDraft.Listing listing(
            String raw, Market expected, String field, String codePrefix, String label,
            List<ValidationIssue> errors, boolean required) {
        String symbol = normalize(raw);
        if (symbol.isEmpty()) {
            if (required) {
                errors.add(issue(codePrefix + "_OBLIGATORIO", field, "Indica el símbolo del listado " + label + "."));
            }
            return null;
        }
        if (!SYMBOL.matcher(symbol).matches()) {
            errors.add(issue(codePrefix + "_FORMATO", field,
                    "El símbolo del listado " + label + " debe ser como VUAA" + expected.suffix()
                            + " (tal como aparece en Yahoo Finance)."));
            return null;
        }
        Market market = Market.ofSymbol(symbol).orElseThrow();
        if (market != expected) {
            errors.add(issue(codePrefix + "_MERCADO", field,
                    "El listado " + label + " debe cotizar en " + expected.displayName() + " (terminar en "
                            + expected.suffix() + "), que cotiza en euros."));
            return null;
        }
        return new InstrumentDraft.Listing(market, symbol);
    }

    private static String normalize(String value) {
        return value == null ? "" : value.strip().toUpperCase(Locale.ROOT);
    }

    private static ValidationIssue issue(String code, String field, String message) {
        return new ValidationIssue(code, field, message);
    }
}
