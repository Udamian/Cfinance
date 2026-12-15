package com.cfinance.backend.copia;

import com.cfinance.backend.carteras.PortfolioView;
import com.cfinance.backend.validacion.ValidationIssue;
import java.util.List;

/** La cartera creada al restaurar, cuánto se importó y los avisos (por ejemplo, una alternativa descartada). */
public record RestoreResult(PortfolioView portfolio, int trades, int cash, List<ValidationIssue> warnings) {
}
