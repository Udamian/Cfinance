package com.cfinance.backend.validacion;

/**
 * Un error o aviso de validación.
 *
 * @param code identificador estable que usa el front para decidir qué mostrar (no cambia con el texto)
 * @param field campo del formulario al que se refiere
 * @param message texto para la persona usuaria
 */
public record ValidationIssue(String code, String field, String message) {
}
