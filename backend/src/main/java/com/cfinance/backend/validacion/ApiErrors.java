package com.cfinance.backend.validacion;

import java.util.List;

/** Cuerpo de las respuestas de error: {@code {"errors":[{"code":…,"field":…,"message":…}]}}. */
public record ApiErrors(List<ValidationIssue> errors) {
}
