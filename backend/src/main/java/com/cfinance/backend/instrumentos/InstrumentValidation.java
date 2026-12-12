package com.cfinance.backend.instrumentos;

import com.cfinance.backend.validacion.ValidationIssue;
import java.util.List;

/** Resultado de validar un alta: el instrumento normalizado o la lista de errores, nunca ambos. */
public record InstrumentValidation(InstrumentDraft draft, List<ValidationIssue> errors) {

    public boolean valid() {
        return errors.isEmpty();
    }
}
