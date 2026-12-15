package com.cfinance.backend.copia;

import com.cfinance.backend.efectivo.CashBackupItem;
import com.cfinance.backend.operaciones.TradeBackupItem;
import java.time.Instant;
import java.util.List;

/**
 * Copia de seguridad de una cartera propia (documento v2.0, secciones 13 y 17): operaciones, efectivo y ajustes.
 * No incluye precios (se vuelven a descargar) ni es una importación del bróker. Los instrumentos que usan las
 * operaciones tienen que estar dados de alta al restaurar.
 *
 * @param format siempre {@value #FORMAT}
 * @param version versión del formato; la actual es {@value #VERSION}
 */
public record BackupFile(
        String format,
        int version,
        Instant exportedAt,
        PortfolioData portfolio,
        SettingsData settings,
        List<TradeBackupItem> trades,
        List<CashBackupItem> cash) {

    public static final String FORMAT = "cfinance-backup";
    public static final int VERSION = 1;

    public record PortfolioData(String name, boolean demo) {
    }

    /** Los ajustes; {@code priceDeviationPct} está en puntos porcentuales (3 = 3 %). */
    public record SettingsData(String defaultAlternative, Integer staleDays, java.math.BigDecimal priceDeviationPct) {
    }
}
