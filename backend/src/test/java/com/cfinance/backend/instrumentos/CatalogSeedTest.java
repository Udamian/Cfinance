package com.cfinance.backend.instrumentos;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.cfinance.backend.TestcontainersConfiguration;
import java.util.List;
import javax.sql.DataSource;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.transaction.support.TransactionTemplate;

/** El catálogo de ETF (documento v2.0, sección 8) tal como lo carga Flyway en una base de datos nueva. */
@Import(TestcontainersConfiguration.class)
@SpringBootTest(properties = "spring.flyway.locations=classpath:db/migration,classpath:db/catalog")
class CatalogSeedTest {

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private DataSource dataSource;

    @Autowired
    private TransactionTemplate transaction;

    private int count(String sql) {
        return jdbc.queryForObject(sql, Integer.class);
    }

    @Test
    void loadsFourteenAccumulatingEtfsWithTheirListings() {
        assertEquals(14, count("select count(*) from instrumento where en_catalogo and acumula"));
        assertEquals(14, count("select count(*) from cotizacion where rol = 'referencia' and mercado = 'XETRA'"));
        // Solo VUAA necesita serie de respaldo (Milán).
        assertEquals(List.of("VUAA.MI"), jdbc.queryForList(
                "select simbolo from cotizacion where rol = 'respaldo' and mercado = 'MILAN'", String.class));

        for (String isin : jdbc.queryForList("select isin from instrumento", String.class)) {
            assertTrue(Isin.hasValidCheckDigit(isin), isin);
        }
    }

    @Test
    void loadingAgainAddsNothingAndKeepsWhatTheUserChanged() {
        jdbc.update("update instrumento set nombre = 'Mi nombre', en_catalogo = false where isin = 'IE00B4L5Y983'");
        ResourceDatabasePopulator script = new ResourceDatabasePopulator(new ClassPathResource("db/catalog/R__catalogo.sql"));
        script.setSqlScriptEncoding("UTF-8");

        // El script usa una tabla temporal que vive lo que dura la transacción, como cuando lo aplica Flyway.
        transaction.executeWithoutResult(status -> script.execute(dataSource));

        assertEquals(14, count("select count(*) from instrumento where en_catalogo"));
        assertEquals(15, count("select count(*) from cotizacion"));
        assertEquals("Mi nombre", jdbc.queryForObject(
                "select nombre from instrumento where isin = 'IE00B4L5Y983'", String.class));
    }
}
