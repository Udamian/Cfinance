package com.cfinance.backend.copia;

import com.cfinance.backend.carteras.PortfolioEntity;
import com.cfinance.backend.carteras.PortfolioRepository;
import com.cfinance.backend.carteras.PortfolioRequest;
import com.cfinance.backend.carteras.PortfolioService;
import com.cfinance.backend.carteras.PortfolioView;
import com.cfinance.backend.carteras.SettingsRequest;
import com.cfinance.backend.carteras.SettingsService;
import com.cfinance.backend.carteras.SettingsView;
import com.cfinance.backend.efectivo.CashBackupItem;
import com.cfinance.backend.efectivo.CashService;
import com.cfinance.backend.operaciones.TradeBackupItem;
import com.cfinance.backend.operaciones.TradeBackupService;
import com.cfinance.backend.validacion.RequestRejectedException;
import com.cfinance.backend.validacion.ValidationIssue;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Exporta una cartera a un fichero JSON y la restaura. Restaurar crea siempre una cartera <b>nueva</b>: nunca
 * sobrescribe ni mezcla con una existente. Si algo falla, no queda nada creado.
 */
@Service
public class BackupService {

    private final PortfolioRepository portfolios;
    private final PortfolioService portfolioService;
    private final SettingsService settings;
    private final TradeBackupService trades;
    private final CashService cash;
    private final Clock clock;

    BackupService(
            PortfolioRepository portfolios, PortfolioService portfolioService, SettingsService settings,
            TradeBackupService trades, CashService cash, Clock clock) {
        this.portfolios = portfolios;
        this.portfolioService = portfolioService;
        this.settings = settings;
        this.trades = trades;
        this.cash = cash;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public BackupFile export(Long portfolioId) {
        PortfolioEntity portfolio = portfolioId == null ? null : portfolios.findById(portfolioId).orElse(null);
        if (portfolio == null) {
            throw RequestRejectedException.unprocessable(List.of(new ValidationIssue(
                    "CARTERA_DESCONOCIDA", "portfolioId", "La cartera " + portfolioId + " no existe.")));
        }
        SettingsView current = settings.get(portfolioId);
        return new BackupFile(BackupFile.FORMAT, BackupFile.VERSION, Instant.now(clock),
                new BackupFile.PortfolioData(portfolio.getName(), portfolio.isDemo()),
                new BackupFile.SettingsData(current.defaultAlternative(), current.staleDays(), current.priceDeviationPct()),
                trades.export(portfolioId), cash.export(portfolioId));
    }

    @Transactional
    public RestoreResult restore(BackupFile file) {
        if (file == null || !BackupFile.FORMAT.equals(file.format())) {
            throw rejected("FORMATO_DESCONOCIDO", "format", "El fichero no es una copia de seguridad de CFinance.");
        }
        if (file.version() != BackupFile.VERSION) {
            throw rejected("VERSION_NO_SOPORTADA", "version", "La versión " + file.version()
                    + " de la copia no se puede restaurar; esta instalación entiende la " + BackupFile.VERSION + ".");
        }
        if (file.portfolio() == null || file.settings() == null) {
            throw rejected("COPIA_INCOMPLETA", "portfolio", "Faltan la cartera o los ajustes.");
        }
        List<TradeBackupItem> tradeItems = file.trades() == null ? List.of() : file.trades();
        List<CashBackupItem> cashItems = file.cash() == null ? List.of() : file.cash();

        PortfolioView portfolio = portfolioService.create(new PortfolioRequest(file.portfolio().name(), file.portfolio().demo()));
        List<ValidationIssue> warnings = new ArrayList<>();
        boolean droppedAlternative = settings.restore(portfolio.id(), new SettingsRequest(
                file.settings().defaultAlternative(), file.settings().staleDays(), file.settings().priceDeviationPct()));
        if (droppedAlternative) {
            warnings.add(new ValidationIssue("ALTERNATIVA_DESCARTADA", "settings.defaultAlternative",
                    "La alternativa por defecto de la copia no está en el catálogo de esta instalación; se deja sin alternativa."));
        }
        int restoredTrades = trades.restore(portfolio.id(), tradeItems);
        int restoredCash = cash.restore(portfolio.id(), cashItems);
        return new RestoreResult(portfolio, restoredTrades, restoredCash, List.copyOf(warnings));
    }

    private static RequestRejectedException rejected(String code, String field, String message) {
        return RequestRejectedException.unprocessable(List.of(new ValidationIssue(code, field, message)));
    }
}
