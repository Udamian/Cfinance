package com.cfinance.backend.precios;

import java.time.Clock;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Última fecha de precio y antigüedad de cada listado. */
@Service
public class PriceStatusService {

    private static final String SQL = """
            SELECT c.isin, i.nombre, c.rol, c.mercado, c.simbolo, c.primera_fecha, c.ultima_fecha,
                   c.ultima_descarga_en, c.ultimo_error, c.desviacion_media
              FROM cotizacion c
              JOIN instrumento i ON i.isin = c.isin
             ORDER BY i.nombre, i.isin, CASE c.rol WHEN 'referencia' THEN 0 ELSE 1 END
            """;

    private final JdbcTemplate jdbc;
    private final Clock clock;

    PriceStatusService(JdbcTemplate jdbc, Clock clock) {
        this.jdbc = jdbc;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public List<PriceStatusView> status() {
        LocalDate today = LocalDate.now(clock);
        return jdbc.query(SQL, (rs, row) -> {
            LocalDate lastDate = rs.getObject("ultima_fecha", LocalDate.class);
            OffsetDateTime downloaded = rs.getObject("ultima_descarga_en", OffsetDateTime.class);
            return new PriceStatusView(
                    rs.getString("isin"), rs.getString("nombre"), rs.getString("rol"), rs.getString("mercado"),
                    rs.getString("simbolo"), rs.getObject("primera_fecha", LocalDate.class), lastDate,
                    lastDate == null ? null : ChronoUnit.DAYS.between(lastDate, today),
                    downloaded == null ? null : downloaded.toInstant(), rs.getString("ultimo_error"),
                    rs.getBigDecimal("desviacion_media"));
        });
    }
}
