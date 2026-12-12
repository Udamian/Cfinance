package com.cfinance.backend.precios;

import com.cfinance.backend.analisis.PriceSeries;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * Lee de {@code precio_diario} la serie de cierres de un instrumento: la del listado de referencia
 * y, si existe, la del respaldo empalmada antes de la primera fecha de la referencia (documento v2.0,
 * sección 7.5). Usa {@code cierre}, el precio que se vio ese día, no el ajustado.
 */
@Repository
public class PriceSeriesRepository {

    private record Row(String role, LocalDate date, BigDecimal close) {
    }

    private final JdbcTemplate jdbc;

    PriceSeriesRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public PriceSeries load(String isin) {
        List<Row> rows = jdbc.query("""
                select c.rol, p.fecha, p.cierre
                from precio_diario p
                join cotizacion c on c.id = p.cotizacion_id
                where c.isin = ?
                order by p.fecha
                """,
                (rs, i) -> new Row(rs.getString("rol"), rs.getObject("fecha", LocalDate.class), rs.getBigDecimal("cierre")),
                isin);

        Map<LocalDate, BigDecimal> reference = new HashMap<>();
        Map<LocalDate, BigDecimal> backup = new HashMap<>();
        for (Row row : rows) {
            ("respaldo".equals(row.role()) ? backup : reference).put(row.date(), row.close());
        }

        PriceSeries referenceSeries = PriceSeries.of(reference);
        if (referenceSeries.isEmpty() || backup.isEmpty()) {
            return referenceSeries;
        }
        return PriceSeries.splice(referenceSeries, PriceSeries.of(backup));
    }
}
