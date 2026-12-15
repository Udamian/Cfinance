package com.cfinance.backend.efectivo;

import com.cfinance.backend.validacion.ValidationIssue;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/** Reglas de un tramo de efectivo (documento v2.0, sección 9: {@code activo_manual}). Función pura. */
final class CashValidator {

    static final int MAX_NAME_LENGTH = 100;
    /** {@code NUMERIC(18,2)}. */
    private static final int BALANCE_DECIMALS = 2;
    private static final int BALANCE_INTEGER_DIGITS = 16;
    /** {@code NUMERIC(8,6)}, entre 0 y 1. */
    private static final int TAE_DECIMALS = 6;

    /** Errores y, si no hay ninguno, el tramo normalizado. */
    record Result(List<ValidationIssue> errors, CashDraft draft) {
    }

    private CashValidator() {
    }

    static Result validate(CashRequest request, LocalDate today) {
        List<ValidationIssue> errors = new ArrayList<>();

        String name = request.name() == null ? "" : request.name().strip();
        if (name.isEmpty()) {
            errors.add(issue("NOMBRE_OBLIGATORIO", "name", "Indica el nombre de la cuenta."));
        } else if (name.codePointCount(0, name.length()) > MAX_NAME_LENGTH) {
            errors.add(issue("NOMBRE_LARGO", "name", "El nombre admite como máximo " + MAX_NAME_LENGTH + " caracteres."));
        }

        LocalDate since = request.since();
        if (since == null) {
            errors.add(issue("FECHA_OBLIGATORIA", "since", "Indica desde qué fecha rige este saldo."));
        } else if (since.isAfter(today)) {
            errors.add(issue("FECHA_FUTURA", "since", "La fecha no puede ser futura."));
        }

        BigDecimal balance = request.balance();
        if (balance == null) {
            errors.add(issue("SALDO_OBLIGATORIO", "balance", "Indica el saldo."));
        } else if (balance.signum() < 0) {
            errors.add(issue("SALDO_NEGATIVO", "balance", "El saldo no puede ser negativo."));
        } else {
            BigDecimal stripped = balance.stripTrailingZeros();
            if (stripped.scale() > BALANCE_DECIMALS || stripped.precision() - stripped.scale() > BALANCE_INTEGER_DIGITS) {
                errors.add(issue("SALDO_FORMATO", "balance", "El saldo admite hasta " + BALANCE_INTEGER_DIGITS
                        + " cifras enteras y " + BALANCE_DECIMALS + " decimales."));
            }
        }

        BigDecimal tae = request.tae();
        if (tae != null) {
            if (tae.signum() < 0 || tae.compareTo(BigDecimal.ONE) > 0) {
                errors.add(issue("TAE_FUERA_DE_RANGO", "tae",
                        "La TAE es una fracción entre 0 y 1 (0,03 es un 3 %)."));
            } else if (tae.stripTrailingZeros().scale() > TAE_DECIMALS) {
                errors.add(issue("TAE_FORMATO", "tae", "La TAE admite hasta " + TAE_DECIMALS + " decimales."));
            }
        }

        if (!errors.isEmpty()) {
            return new Result(List.copyOf(errors), null);
        }
        return new Result(List.of(), new CashDraft(name, since, balance, tae));
    }

    private static ValidationIssue issue(String code, String field, String message) {
        return new ValidationIssue(code, field, message);
    }
}
