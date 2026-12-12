package com.cfinance.backend.operaciones;

import com.cfinance.backend.validacion.ValidationIssue;
import java.util.List;

/** Errores (impiden guardar) y avisos (permiten guardar). {@code draft} solo existe si no hay errores. */
public record TradeValidation(TradeDraft draft, List<ValidationIssue> errors, List<ValidationIssue> warnings) {

    public boolean valid() {
        return errors.isEmpty();
    }
}
