package com.cfinance.backend.valoracion;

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

/**
 * Valoración y evolución de una cartera de punta a punta (documento v2.0, sección 10), con cálculos a mano.
 *
 * <p>Posiciones (valoración el 2025-06-27, porque VAL2 solo llega hasta esa fecha):
 * <ul>
 *   <li>A: 10 unidades compradas a 100 con 5 de comisión, coste 1005. Último cierre hasta el 27: 100 (el del
 *       2025-01-10), valor 1000, ganancia -5, rentabilidad -5 / 1005 = -0,00497512.</li>
 *   <li>B: 5 unidades con importe indicado de 498 (manda sobre cantidad por precio), coste 498. Cierre 90,
 *       valor 450, ganancia -48, rentabilidad -48 / 498 = -0,09638554.</li>
 *   <li>Total: valor 1450, coste 1503, ganancia -53, rentabilidad -53 / 1503 = -0,03526281.</li>
 * </ul>
 */
@Import(TestcontainersConfiguration.class)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class ValuationApiTest {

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

    private void cash(long portfolio, String name, String since, String balance, String tae) throws Exception {
        String json = "{\"portfolioId\":" + portfolio + ",\"name\":\"" + name + "\",\"since\":\"" + since
                + "\",\"balance\":" + balance + ",\"tae\":" + tae + "}";
        HttpResponse<String> response = send("POST", "/cash", json);
        assertEquals(201, response.statusCode(), response.body());
    }

    // ---------------------------------------------------------------------------------------------

    @Test
    void positionsAreValuedAtTheEarliestLastPriceDateAndMatchTheHandCalculation() throws Exception {
        newInstrument("IE00VALU0012", "VAL1.DE");
        newInstrument("IE00VALU0020", "VAL2.DE");
        prices("VAL1.DE", "2025-01-10=100", "2025-06-30=120");
        prices("VAL2.DE", "2025-02-03=100", "2025-06-27=90");
        long portfolio = newPortfolio();
        trade(portfolio, "IE00VALU0012", "2025-01-10", "buy", "10", "100", ",\"commission\":5");
        trade(portfolio, "IE00VALU0020", "2025-02-03", "buy", "5", "100", ",\"amountEur\":498");

        HttpResponse<String> response = send("GET", "/positions?portfolioId=" + portfolio, null);

        assertEquals(200, response.statusCode(), response.body());
        String body = response.body();
        assertTrue(body.contains("\"valuationDate\":\"2025-06-27\""), body);
        assertTrue(body.contains("\"stale\":true"), body);
        assertTrue(body.contains("\"staleThresholdDays\":5"), body);
        assertNumbers(body, "quantity", "10", "5");
        assertNumbers(body, "close", "100", "90");
        assertNumbers(body, "value", "1000", "450", "1450");
        assertNumbers(body, "cost", "1005", "498", "1503");
        assertNumbers(body, "gain", "-5", "-48", "-53");
        assertNumbers(body, "returnFraction", "-0.00497512", "-0.09638554", "-0.03526281");
        assertTrue(body.indexOf("IE00VALU0012") < body.indexOf("IE00VALU0020"), body);   // la de más valor primero
        assertTrue(body.contains("\"previousCloseUsed\":true,\"limitsValuationDate\":false"), body);
        assertTrue(body.contains("\"previousCloseUsed\":false,\"limitsValuationDate\":true"), body);
        assertTrue(body.contains("\"tradesAfterValuationDate\":0"), body);
    }

    @Test
    void aPartiallySoldPositionKeepsOnlyTheCostOfWhatIsLeft() throws Exception {
        newInstrument("IE00VALU0038", "VAL3.DE");
        prices("VAL3.DE", "2025-01-10=100", "2025-06-30=120");
        long portfolio = newPortfolio();
        trade(portfolio, "IE00VALU0038", "2025-01-10", "buy", "10", "100", "");
        trade(portfolio, "IE00VALU0038", "2025-03-03", "sell", "4", "100", "");

        HttpResponse<String> response = send("GET", "/positions?portfolioId=" + portfolio, null);

        assertEquals(200, response.statusCode(), response.body());
        String body = response.body();
        assertNumbers(body, "quantity", "6");
        assertNumbers(body, "value", "720", "720");                  // 6 * 120
        assertNumbers(body, "cost", "600", "600");                   // 1000 * 6 / 10
        assertNumbers(body, "returnFraction", "0.2", "0.2");
        assertTrue(body.contains("\"valuationDate\":\"2025-06-30\""), body);
    }

    @Test
    void aPortfolioWithoutTradesHasNothingToValue() throws Exception {
        long portfolio = newPortfolio();

        HttpResponse<String> positions = send("GET", "/positions?portfolioId=" + portfolio, null);
        HttpResponse<String> evolution = send("GET", "/portfolio/evolution?portfolioId=" + portfolio, null);

        assertEquals(200, positions.statusCode(), positions.body());
        assertTrue(positions.body().contains("\"valuationDate\":null"), positions.body());
        assertTrue(positions.body().contains("\"positions\":[]"), positions.body());
        assertTrue(positions.body().contains("\"returnFraction\":null"), positions.body());
        assertEquals(200, evolution.statusCode(), evolution.body());
        assertTrue(evolution.body().contains("\"points\":[]"), evolution.body());
    }

    @Test
    void anUnknownPortfolioIsRejected() throws Exception {
        for (String path : new String[] {"/positions?portfolioId=999999", "/portfolio/evolution?portfolioId=999999"}) {
            HttpResponse<String> response = send("GET", path, null);

            assertEquals(422, response.statusCode(), response.body());
            assertTrue(response.body().contains("CARTERA_DESCONOCIDA"), response.body());
        }
    }

    @Test
    void theEvolutionHasOnePointPerDayWithValueCostCashAndPatrimony() throws Exception {
        newInstrument("IE00VALU0046", "VAL4.DE");
        prices("VAL4.DE", "2025-01-02=100", "2025-01-03=110", "2025-01-06=105");
        long portfolio = newPortfolio();
        trade(portfolio, "IE00VALU0046", "2025-01-02", "buy", "10", "100", "");
        cash(portfolio, "Cuenta", "2025-01-03", "200", "null");

        HttpResponse<String> response = send("GET", "/portfolio/evolution?portfolioId=" + portfolio, null);

        assertEquals(200, response.statusCode(), response.body());
        String body = response.body();
        assertTrue(body.contains("\"valuationDate\":\"2025-01-06\""), body);
        // 2, 3, 4, 5 y 6 de enero: el fin de semana repite el cierre del viernes.
        assertNumbers(body, "investments", "1000", "1100", "1100", "1100", "1050");
        assertNumbers(body, "cost", "1000", "1000", "1000", "1000", "1000");
        assertNumbers(body, "gain", "0", "100", "100", "100", "50");
        assertNumbers(body, "cash", "0", "200", "200", "200", "200");
        assertNumbers(body, "patrimony", "1000", "1300", "1300", "1300", "1250");
    }

    @Test
    void afterSellingEverythingTheEvolutionEndsAtTheLastTrade() throws Exception {
        newInstrument("IE00VALU0053", "VAL5.DE");
        prices("VAL5.DE", "2025-01-02=100", "2025-01-06=110");
        long portfolio = newPortfolio();
        trade(portfolio, "IE00VALU0053", "2025-01-02", "buy", "10", "100", "");
        trade(portfolio, "IE00VALU0053", "2025-01-06", "sell", "10", "110", "");

        HttpResponse<String> response = send("GET", "/portfolio/evolution?portfolioId=" + portfolio, null);

        assertEquals(200, response.statusCode(), response.body());
        String body = response.body();
        assertTrue(body.contains("\"valuationDate\":\"2025-01-06\""), body);
        assertNumbers(body, "investments", "1000", "1000", "1000", "1000", "0");
        assertNumbers(body, "cost", "1000", "1000", "1000", "1000", "0");
    }

    @Test
    void theEvolutionOfOneInstrumentLeavesOutTheRestAndTheCash() throws Exception {
        newInstrument("IE00VALU0160", "VAL6.DE");
        newInstrument("IE00VALU0178", "VAL7.DE");
        prices("VAL6.DE", "2025-01-02=100", "2025-01-03=110");
        prices("VAL7.DE", "2025-01-02=50", "2025-01-03=40");
        long portfolio = newPortfolio();
        trade(portfolio, "IE00VALU0160", "2025-01-02", "buy", "10", "100", "");
        trade(portfolio, "IE00VALU0178", "2025-01-02", "buy", "20", "50", "");
        cash(portfolio, "Cuenta", "2025-01-02", "200", "null");

        HttpResponse<String> response = send("GET", "/portfolio/evolution?portfolioId=" + portfolio + "&isin=IE00VALU0160", null);

        assertEquals(200, response.statusCode(), response.body());
        String body = response.body();
        assertTrue(body.contains("\"valuationDate\":\"2025-01-03\""), body);
        assertNumbers(body, "investments", "1000", "1100");
        assertNumbers(body, "cost", "1000", "1000");
        assertNumbers(body, "gain", "0", "100");
        assertNumbers(body, "cash", "0", "0");
        assertNumbers(body, "patrimony", "1000", "1100");
        // Sin el filtro, la cartera entera suma las dos posiciones: 1000 + 1000 y 1100 + 800.
        assertNumbers(send("GET", "/portfolio/evolution?portfolioId=" + portfolio, null).body(), "investments", "2000", "1900");
    }

    @Test
    void anInstrumentWithoutTradesInThePortfolioIsRejectedForTheEvolution() throws Exception {
        long portfolio = newPortfolio();

        HttpResponse<String> response = send("GET", "/portfolio/evolution?portfolioId=" + portfolio + "&isin=IE00VALU0160", null);

        assertEquals(422, response.statusCode(), response.body());
        assertTrue(response.body().contains("ISIN_SIN_OPERACIONES"), response.body());
    }
}
