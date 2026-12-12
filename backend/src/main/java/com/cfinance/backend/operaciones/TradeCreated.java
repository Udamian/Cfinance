package com.cfinance.backend.operaciones;

import com.cfinance.backend.validacion.ValidationIssue;
import java.util.List;

/** Respuesta de un alta correcta: la operación guardada y los avisos que no impidieron guardarla. */
public record TradeCreated(TradeView trade, List<ValidationIssue> warnings) {
}
