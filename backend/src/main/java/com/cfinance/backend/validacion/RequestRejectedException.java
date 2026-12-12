package com.cfinance.backend.validacion;

import java.util.List;

/** Una petición que el servidor rechaza con una lista de problemas (422 por reglas, 409 por conflictos). */
@SuppressWarnings("serial") // nunca se serializa
public class RequestRejectedException extends RuntimeException {

    private final int status;
    private final List<ValidationIssue> issues;

    private RequestRejectedException(int status, List<ValidationIssue> issues) {
        super("Petición rechazada (" + status + "): " + issues.stream().map(ValidationIssue::code).toList());
        this.status = status;
        this.issues = List.copyOf(issues);
    }

    /** Incumple una regla de negocio. */
    public static RequestRejectedException unprocessable(List<ValidationIssue> issues) {
        return new RequestRejectedException(422, issues);
    }

    /** Choca con algo que ya existe. */
    public static RequestRejectedException conflict(List<ValidationIssue> issues) {
        return new RequestRejectedException(409, issues);
    }

    public int status() {
        return status;
    }

    public List<ValidationIssue> issues() {
        return issues;
    }
}
