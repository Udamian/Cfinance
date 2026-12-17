package com.cfinance.backend.precios;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.cfinance.backend.TestcontainersConfiguration;
import java.math.BigDecimal;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpResponse;
import java.net.http.HttpResponse.BodyHandlers;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * El estado de la descarga y el histórico con marcas de operaciones (documento v2.0, sección 13).
 */
@Import(TestcontainersConfiguration.class)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class PriceViewsApiTest {

    private static final String STATUS_ISIN = "IE00PRIC0018";
    private static final String HISTORY_ISIN = "IE00PRIC0026";
    private static final String EMPTY_ISIN = "IE00PRIC0034";

    private static boolean seeded;

    private static final Pattern ID = Pattern.compile("\"id\":(\\d+)");

    @Value("${local.server.port}")
    private int port;

    @Autowired
    private JdbcTemplate jdbc;

    private final HttpClient client = HttpClient.newHttpClient();

    private HttpResponse<String> send(String method, String path, String json) throws Exception {
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path))
                .header("Content-Type", "application/json");
        request.method(method, json == null ? BodyPublishers.noBody() : BodyPublishers.ofString(json));
        return client.send(request.build(), BodyHandlers.ofString());
    }

    private static long idOf(HttpResponse<String> response) {
        Matcher m = ID.matcher(response.body());
        assertTrue(m.find(), response.body());
        return Long.parseLong(m.group(1));
    }

    private long newPortfolio() throws Exception {
        HttpResponse<String> response = send("POST", "/carteras", "{\"name\":\"Valoración\",\"demo\":false}");
        assertEquals(201, response.statusCode(), response.body());
        return idOf(response);
    }

    /** Todos los valores numéricos de un campo, en el orden en que aparecen. Los {@code null} no cuentan. */
    private static List<BigDecimal> numbers(String body, String field) {
        Matcher m = Pattern.compile("\"" + field + "\":(-?[0-9][0-9.eE+-]*)").matcher(body);
        List<BigDecimal> values = new ArrayList<>();
        while (m.find()) {
            values.add(new BigDecimal(m.group(1)));
        }
        return values;
    }

    private static void assertNumbers(String body, String field, String... expected) {
        List<BigDecimal> actual = numbers(body, field);
        assertEquals(expected.length, actual.size(), field + " en " + body);
        for (int i = 0; i < expected.length; i++) {
            assertEquals(0, new BigDecimal(expected[i]).compareTo(actual.get(i)),
                    field + "[" + i + "]: esperado " + expected[i] + " pero fue " + actual.get(i));
        }
    }

    private void newInstrument(String isin, String symbol) throws Exception {
        String json = "{\"isin\":\"" + isin + "\",\"name\":\"ETF " + symbol + "\",\"accumulating\":true,\"referenceSymbol\":\"" + symbol + "\"}";
        assertEquals(201, send("POST", "/instruments", json).statusCode());
    }

    private void prices(String symbol, String... entries) {
        for (String entry : entries) {
            String[] parts = entry.split("=");
            jdbc.update("insert into precio_diario (cotizacion_id, fecha, cierre, fuente) "
                            + "select id, ?, ?, 'yfinance' from cotizacion where simbolo = ?",
                    java.sql.Date.valueOf(LocalDate.parse(parts[0])), new BigDecimal(parts[1]), symbol);
        }
    }

    /** {@code extra} son campos JSON ya escritos, por ejemplo {@code ,"commission":5}. */
    private void trade(long portfolio, String isin, String date, String type, String quantity, String price, String extra)
            throws Exception {
        String json = "{\"portfolioId\":" + portfolio + ",\"isin\":\"" + isin + "\",\"date\":\"" + date
                + "\",\"type\":\"" + type + "\",\"quantity\":" + quantity + ",\"price\":" + price + extra + "}";
        HttpResponse<String> response = send("POST", "/trades", json);
        assertEquals(201, response.statusCode(), response.body());
    }


    private void registerWithBackup(String isin, String reference, String backup) throws Exception {
        newInstrument(isin, reference);
        String json = "{\"name\":\"ETF " + reference + "\",\"accumulating\":true,\"referenceSymbol\":\"" + reference
                + "\",\"backupSymbol\":\"" + backup + "\"}";
        assertEquals(200, send("PUT", "/instruments/" + isin, json).statusCode());
    }

    /** Los instrumentos y sus precios se crean una vez: la base de datos es la misma para todas las pruebas. */
    private synchronized void seed() throws Exception {
        if (seeded) {
            return;
        }
        registerWithBackup(STATUS_ISIN, "PST1.DE", "PST1.MI");
        registerWithBackup(HISTORY_ISIN, "PHI1.DE", "PHI1.MI");
        newInstrument(EMPTY_ISIN, "PEM1.DE");
        // El recolector es quien escribe el estado; aquí se escribe a mano lo que dejaría.
        prices("PST1.DE", "2025-01-02=100", "2025-06-30=120");
        jdbc.update("update cotizacion set primera_fecha = date '2025-01-02', ultima_fecha = date '2025-06-30', "
                + "ultima_descarga_en = timestamptz '2025-07-01 08:00:00+00' where simbolo = 'PST1.DE'");
        jdbc.update("update cotizacion set ultimo_error = 'Yahoo no responde', desviacion_media = 0.00750000 "
                + "where simbolo = 'PST1.MI'");
        // El respaldo solo cuenta antes de la primera fecha de la referencia.
        prices("PHI1.MI", "2024-12-30=99", "2025-01-02=99.5");
        prices("PHI1.DE", "2025-01-02=100", "2025-01-03=101", "2025-01-06=102");
        seeded = true;
    }

    private static void assertRejected(int status, String code, HttpResponse<String> response) {
        assertEquals(status, response.statusCode(), response.body());
        assertTrue(response.body().contains(code), code + " en " + response.body());
    }

    private static void assertMatches(String regex, String body) {
        assertTrue(Pattern.compile(regex).matcher(body).find(), regex + " en " + body);
    }

    // ---------------------------------------------------------------------------------------------

    @Test
    void theStatusShowsDatesAgeAndErrorsOfEveryListing() throws Exception {
        seed();
        long age = ChronoUnit.DAYS.between(LocalDate.parse("2025-06-30"), LocalDate.now(ZoneId.of("Europe/Madrid")));

        HttpResponse<String> response = send("GET", "/prices/status", null);

        assertEquals(200, response.statusCode(), response.body());
        String body = response.body();
        assertTrue(body.contains("\"isin\":\"" + STATUS_ISIN + "\",\"name\":\"ETF PST1.DE\",\"role\":\"referencia\","
                + "\"market\":\"XETRA\",\"symbol\":\"PST1.DE\",\"firstDate\":\"2025-01-02\",\"lastDate\":\"2025-06-30\","
                + "\"ageDays\":" + age + ",\"lastDownloadAt\":\"2025-07-01T08:00:00Z\",\"lastError\":null,"
                + "\"backupDeviation\":null}"), body);
        assertTrue(body.contains("\"role\":\"respaldo\",\"market\":\"MILAN\",\"symbol\":\"PST1.MI\",\"firstDate\":null,"
                + "\"lastDate\":null,\"ageDays\":null,\"lastDownloadAt\":null,\"lastError\":\"Yahoo no responde\","), body);
        assertNumbers(body, "backupDeviation", "0.0075");
        // Un instrumento sin descargar aparece igualmente, sin fechas.
        assertTrue(body.contains("\"symbol\":\"PEM1.DE\",\"firstDate\":null,\"lastDate\":null,\"ageDays\":null"), body);
    }

    @Test
    void theHistoryHasTheSeriesAndTheTradesOfThePortfolio() throws Exception {
        seed();
        long portfolio = newPortfolio();
        trade(portfolio, HISTORY_ISIN, "2025-01-03", "buy", "10", "101", "");
        trade(portfolio, HISTORY_ISIN, "2025-01-06", "sell", "4", "102", "");

        HttpResponse<String> response = send("GET", "/instruments/" + HISTORY_ISIN + "/history?portfolioId=" + portfolio, null);

        assertEquals(200, response.statusCode(), response.body());
        String body = response.body();
        // El 2024-12-30 viene del respaldo; el 2025-01-02 del respaldo no entra: manda la referencia.
        assertMatches("\\{\"date\":\"2024-12-30\",\"close\":99(\\.0+)?,\"backup\":true\\}", body);
        assertMatches("\\{\"date\":\"2025-01-02\",\"close\":100(\\.0+)?,\"backup\":false\\}", body);
        assertNumbers(body, "close", "99", "100", "101", "102");
        assertMatches("\"date\":\"2025-01-03\",\"type\":\"buy\"", body);
        assertMatches("\"date\":\"2025-01-06\",\"type\":\"sell\"", body);
        assertNumbers(body, "quantity", "10", "4");
    }

    @Test
    void theHistoryCanStartAtADateAndNeedsNoPortfolio() throws Exception {
        seed();

        HttpResponse<String> response = send("GET", "/instruments/" + HISTORY_ISIN + "/history?from=2025-01-03", null);

        assertEquals(200, response.statusCode(), response.body());
        assertNumbers(response.body(), "close", "101", "102");
        assertTrue(response.body().contains("\"trades\":[]"), response.body());
    }

    @Test
    void anInstrumentWithoutPricesHasAnEmptySeries() throws Exception {
        seed();

        HttpResponse<String> response = send("GET", "/instruments/" + EMPTY_ISIN + "/history", null);

        assertEquals(200, response.statusCode(), response.body());
        assertTrue(response.body().contains("\"points\":[]"), response.body());
    }

    @Test
    void anUnknownInstrumentOrPortfolioIsRejected() throws Exception {
        seed();

        assertEquals(404, send("GET", "/instruments/IE00PRIC9999/history", null).statusCode());
        assertRejected(422, "CARTERA_DESCONOCIDA", send("GET", "/instruments/" + HISTORY_ISIN + "/history?portfolioId=999999", null));
    }
}
