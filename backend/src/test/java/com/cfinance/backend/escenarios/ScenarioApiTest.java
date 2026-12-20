package com.cfinance.backend.escenarios;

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
 * Escenarios hacia atrás y compras en marcha (documento v2.0, sección 11, punto 6).
 */
@Import(TestcontainersConfiguration.class)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class ScenarioApiTest {

    /** 2022-01-01 a 2024-12-31 (1.096 días), cierre = 100 + 0,1 por día transcurrido. */
    private static final String SHORT = "IE00SCEN0013";
    /** 2015-01-01 a 2024-12-31 (3.652 días), cierre = 50 + 0,05 por día transcurrido. */
    private static final String LONG = "IE00SCEN0021";

    private static final Pattern ID = Pattern.compile("\"id\":(\\d+)");

    private static boolean seeded;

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
        HttpResponse<String> response = send("POST", "/carteras", "{\"name\":\"Escenarios\",\"demo\":false}");
        assertEquals(201, response.statusCode(), response.body());
        return idOf(response);
    }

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

    /** Un cierre por día natural entre dos fechas: {@code base + step × días desde start}. */
    private void dailyPrices(String symbol, String start, String end, String base, String step) {
        jdbc.update("insert into precio_diario (cotizacion_id, fecha, cierre, fuente) "
                        + "select c.id, d::date, ? + ? * (d::date - date '" + start + "'), 'yfinance' "
                        + "from cotizacion c, generate_series(date '" + start + "', date '" + end + "', interval '1 day') d "
                        + "where c.simbolo = ?",
                new BigDecimal(base), new BigDecimal(step), symbol);
    }

    private void trade(long portfolio, String isin, String date, String type, String quantity, String price) throws Exception {
        String json = "{\"portfolioId\":" + portfolio + ",\"isin\":\"" + isin + "\",\"date\":\"" + date
                + "\",\"type\":\"" + type + "\",\"quantity\":" + quantity + ",\"price\":" + price + "}";
        HttpResponse<String> response = send("POST", "/trades", json);
        assertEquals(201, response.statusCode(), response.body());
    }

    private synchronized void seed() throws Exception {
        if (seeded) {
            return;
        }
        newInstrument(SHORT, "SCS1.DE");
        newInstrument(LONG, "SCL1.DE");
        dailyPrices("SCS1.DE", "2022-01-01", "2024-12-31", "100", "0.1");
        dailyPrices("SCL1.DE", "2015-01-01", "2024-12-31", "50", "0.05");
        seeded = true;
    }

    private static void assertRejected(int status, String code, HttpResponse<String> response) {
        assertEquals(status, response.statusCode(), response.body());
        assertTrue(response.body().contains(code), code + " en " + response.body());
    }

    @Test
    void theScenariosOfAnInstrumentCountTheWindowsAndReportTheSampleQuality() throws Exception {
        seed();

        HttpResponse<String> response = send("GET", "/scenarios?isin=" + SHORT + "&horizon=12", null);

        assertEquals(200, response.statusCode(), response.body());
        String body = response.body();
        // Entradas desde el 2022-01-01 hasta el 2023-12-31, los dos incluidos: 730 días con los 12 meses completos.
        assertNumbers(body, "windows", "730");
        assertNumbers(body, "independentWindows", "2");
        assertNumbers(body, "yearsOfHistory", "3.0");
        assertTrue(body.contains("\"shortHistory\":true"), body);
        assertTrue(body.contains("\"enough\":true"), body);
        // Con una serie que solo sube no hay ventanas negativas ni caída.
        assertNumbers(body, "negativeShare", "0");
        assertNumbers(body, "worstDrawdown", "0");
        assertTrue(numbers(body, "min").get(0).signum() > 0, body);
        assertTrue(body.contains("\"lastPriceDate\":\"2024-12-31\""), body);
    }

    @Test
    void aHorizonLongerThanTheHistoryHasNoDistribution() throws Exception {
        seed();

        HttpResponse<String> response = send("GET", "/scenarios?isin=" + SHORT + "&horizon=36", null);

        assertEquals(200, response.statusCode(), response.body());
        assertNumbers(response.body(), "windows", "0");
        assertTrue(response.body().contains("\"enough\":false"), response.body());
        assertTrue(response.body().contains("\"distribution\":null"), response.body());
    }

    @Test
    void anInvalidHorizonIsRejectedAndAnUnknownInstrumentIsNotFound() throws Exception {
        seed();

        assertRejected(422, "HORIZONTE_NO_VALIDO", send("GET", "/scenarios?isin=" + SHORT + "&horizon=5", null));
        assertEquals(404, send("GET", "/scenarios?isin=IE00NOEXISTE0&horizon=12", null).statusCode());
    }

    @Test
    void anOpenPurchaseIsPlacedWithinTheHistoryOfTheSameElapsedTime() throws Exception {
        seed();
        long portfolio = newPortfolio();
        // Un lote que se vende entero (FIFO) no aparece; el de diciembre de 2023 sigue abierto.
        trade(portfolio, LONG, "2022-03-01", "buy", "5", "70");
        trade(portfolio, LONG, "2022-06-01", "sell", "5", "75");
        trade(portfolio, LONG, "2023-12-01", "buy", "10", "70");

        HttpResponse<String> response = send("GET", "/scenarios/in-progress?portfolioId=" + portfolio, null);

        assertEquals(200, response.statusCode(), response.body());
        String body = response.body();
        assertEquals(1, numbers(body, "purchaseId").size(), body);
        assertTrue(body.contains("\"date\":\"2023-12-01\""), body);
        // Del 2023-12-01 al último cierre (2024-12-31): 12 meses completos.
        assertNumbers(body, "elapsedMonths", "12");
        // 50 + 0,05 × días: 70,0 el 2023-12-01 -> el retorno hasta 2024-12-31 es 396 × 0,05 entre ese cierre.
        assertNumbers(body, "returnFraction", "0.09304511");
        // 3.287 ventanas de 12 meses; el 11 % de ellas dio igual o menos (las entradas más baratas rindieron más).
        assertNumbers(body, "windows", "3287");
        assertNumbers(body, "percentile", "11");
        assertTrue(body.contains("\"available\":true"), body);
        assertTrue(body.contains("\"shortHistory\":false"), body);
    }

    @Test
    void aPurchaseWithTooFewWindowsGetsNoPercentile() throws Exception {
        seed();
        long portfolio = newPortfolio();
        // Del 2022-02-01 al 2024-12-31: 34 meses completos; solo 59 entradas (hasta el 2022-02-28) tienen ventana de 34 meses.
        trade(portfolio, SHORT, "2022-02-01", "buy", "10", "103.1");

        HttpResponse<String> response = send("GET", "/scenarios/in-progress?portfolioId=" + portfolio, null);

        assertEquals(200, response.statusCode(), response.body());
        assertNumbers(response.body(), "elapsedMonths", "34");
        assertNumbers(response.body(), "returnFraction", "1.03200776");
        assertNumbers(response.body(), "windows", "59");
        assertTrue(response.body().contains("\"percentile\":null"), response.body());
        assertTrue(response.body().contains("\"available\":false"), response.body());
    }

    @Test
    void theInProgressListRejectsAnUnknownPortfolio() throws Exception {
        assertRejected(422, "CARTERA_DESCONOCIDA", send("GET", "/scenarios/in-progress?portfolioId=999999", null));
    }
}
