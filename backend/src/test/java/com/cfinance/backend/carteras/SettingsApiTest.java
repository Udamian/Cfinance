package com.cfinance.backend.carteras;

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

/** Los ajustes de la cartera por la API, y su efecto en las validaciones de operaciones. */
@Import(TestcontainersConfiguration.class)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class SettingsApiTest {

    private static final String CATALOG_ETF = "IE00VALU0103";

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


    private static String settings(String alt, String days, String pct) {
        return "{\"defaultAlternative\":" + alt + ",\"staleDays\":" + days + ",\"priceDeviationPct\":" + pct + "}";
    }

    @Test
    void aNewPortfolioHasTheDefaultSettings() throws Exception {
        long portfolio = newPortfolio();

        HttpResponse<String> response = send("GET", "/settings?portfolioId=" + portfolio, null);

        assertEquals(200, response.statusCode(), response.body());
        assertTrue(response.body().contains("\"defaultAlternative\":null"), response.body());
        assertNumbers(response.body(), "staleDays", "5");
        assertNumbers(response.body(), "priceDeviationPct", "3");
    }

    @Test
    void theSettingsAreReplacedAndReadBack() throws Exception {
        newInstrument(CATALOG_ETF, "SET1.DE");
        jdbc.update("update instrumento set en_catalogo = true where isin = ?", CATALOG_ETF);
        long portfolio = newPortfolio();

        HttpResponse<String> put = send("PUT", "/settings?portfolioId=" + portfolio,
                settings("\"" + CATALOG_ETF.toLowerCase() + "\"", "7", "1.5"));

        assertEquals(200, put.statusCode(), put.body());
        HttpResponse<String> get = send("GET", "/settings?portfolioId=" + portfolio, null);
        assertTrue(get.body().contains("\"defaultAlternative\":\"" + CATALOG_ETF + "\""), get.body());
        assertNumbers(get.body(), "staleDays", "7");
        assertNumbers(get.body(), "priceDeviationPct", "1.5");

        HttpResponse<String> cleared = send("PUT", "/settings?portfolioId=" + portfolio, settings("null", "7", "1.5"));
        assertEquals(200, cleared.statusCode(), cleared.body());
        assertTrue(cleared.body().contains("\"defaultAlternative\":null"), cleared.body());
    }

    @Test
    void invalidSettingsAreRejectedAndNothingChanges() throws Exception {
        long portfolio = newPortfolio();
        String[][] cases = {
            {settings("null", "0", "3"), "UMBRAL_DATO_ANTIGUO_FUERA_DE_RANGO"},
            {settings("null", "5", "0"), "UMBRAL_PRECIO_FUERA_DE_RANGO"},
            {settings("null", "5", "3.001"), "UMBRAL_PRECIO_FORMATO"},
            {"{\"defaultAlternative\":null}", "UMBRAL_DATO_ANTIGUO_OBLIGATORIO"},
            {settings("\"IE00VALU0111\"", "5", "3"), "ALTERNATIVA_DESCONOCIDA"},
        };
        for (String[] c : cases) {
            HttpResponse<String> response = send("PUT", "/settings?portfolioId=" + portfolio, c[0]);

            assertEquals(422, response.statusCode(), c[1] + ": " + response.body());
            assertTrue(response.body().contains(c[1]), c[1] + " en " + response.body());
        }
        assertNumbers(send("GET", "/settings?portfolioId=" + portfolio, null).body(), "staleDays", "5");
    }

    @Test
    void anInstrumentOutsideTheCatalogCannotBeTheDefault() throws Exception {
        newInstrument("IE00VALU0129", "SET2.DE");
        long portfolio = newPortfolio();

        HttpResponse<String> response = send("PUT", "/settings?portfolioId=" + portfolio,
                settings("\"IE00VALU0129\"", "5", "3"));

        assertEquals(422, response.statusCode(), response.body());
        assertTrue(response.body().contains("ALTERNATIVA_FUERA_DE_CATALOGO"), response.body());
    }

    @Test
    void anUnknownPortfolioIsRejected() throws Exception {
        assertEquals(422, send("GET", "/settings?portfolioId=999999", null).statusCode());
        assertEquals(422, send("PUT", "/settings?portfolioId=999999", settings("null", "5", "3")).statusCode());
    }
}
