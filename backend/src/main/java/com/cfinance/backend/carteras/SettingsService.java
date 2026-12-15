package com.cfinance.backend.carteras;

import com.cfinance.backend.instrumentos.InstrumentEntity;
import com.cfinance.backend.instrumentos.InstrumentRepository;
import com.cfinance.backend.validacion.RequestRejectedException;
import com.cfinance.backend.validacion.ValidationIssue;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Consulta y cambio de los ajustes de una cartera. */
@Service
public class SettingsService {

    private final PortfolioRepository portfolios;
    private final InstrumentRepository instruments;

    SettingsService(PortfolioRepository portfolios, InstrumentRepository instruments) {
        this.portfolios = portfolios;
        this.instruments = instruments;
    }

    @Transactional(readOnly = true)
    public SettingsView get(Long portfolioId) {
        return SettingsView.of(require(portfolioId));
    }

    @Transactional
    public SettingsView update(Long portfolioId, SettingsRequest request) {
        PortfolioEntity portfolio = require(portfolioId);
        List<ValidationIssue> errors = new ArrayList<>(SettingsValidator.validate(request));

        String alternative = request.defaultAlternative() == null || request.defaultAlternative().isBlank()
                ? null
                : request.defaultAlternative().strip().toUpperCase(Locale.ROOT);
        if (alternative != null) {
            Optional<InstrumentEntity> found = instruments.findById(alternative);
            if (found.isEmpty()) {
                errors.add(new ValidationIssue("ALTERNATIVA_DESCONOCIDA", "defaultAlternative",
                        "El instrumento " + alternative + " no está dado de alta."));
            } else if (!found.get().isInCatalog()) {
                errors.add(new ValidationIssue("ALTERNATIVA_FUERA_DE_CATALOGO", "defaultAlternative",
                        "La alternativa por defecto debe ser un instrumento del catálogo."));
            }
        }
        if (!errors.isEmpty()) {
            throw RequestRejectedException.unprocessable(errors);
        }
        portfolio.updateSettings(alternative, request.staleDays(), request.priceDeviationPct());
        return SettingsView.of(portfolios.saveAndFlush(portfolio));
    }

    /**
     * Aplica los ajustes de una copia de seguridad. Los umbrales se validan igual que siempre; en cambio, una
     * alternativa que no esté en el catálogo de esta instalación no impide restaurar: se deja sin alternativa.
     *
     * @return {@code true} si hubo que descartar la alternativa
     */
    @Transactional
    public boolean restore(Long portfolioId, SettingsRequest request) {
        String alternative = request.defaultAlternative() == null ? null : request.defaultAlternative().strip().toUpperCase(Locale.ROOT);
        boolean usable = alternative != null && instruments.findById(alternative).map(InstrumentEntity::isInCatalog).orElse(false);
        update(portfolioId, new SettingsRequest(usable ? alternative : null, request.staleDays(), request.priceDeviationPct()));
        return alternative != null && !alternative.isEmpty() && !usable;
    }

    private PortfolioEntity require(Long portfolioId) {
        if (portfolioId == null) {
            throw RequestRejectedException.unprocessable(List.of(
                    new ValidationIssue("CARTERA_OBLIGATORIA", "portfolioId", "Indica la cartera.")));
        }
        return portfolios.findById(portfolioId).orElseThrow(() -> RequestRejectedException.unprocessable(List.of(
                new ValidationIssue("CARTERA_DESCONOCIDA", "portfolioId", "La cartera " + portfolioId + " no existe."))));
    }
}
