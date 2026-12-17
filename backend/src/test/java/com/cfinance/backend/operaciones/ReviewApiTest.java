package com.cfinance.backend.operaciones;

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
 * La revisión de una compra de punta a punta: precios en la base de datos, operación por la API y
 * análisis devuelto en JSON. Es el criterio de la fase 1: el resultado coincide con un cálculo a mano.
 *
 * <p>Cálculo a mano (compra el 2025-06-30 a 110, serie {@link #SERIES}):
 * <ul>
 *   <li>Ventana de 12 meses (2024-06-30 a 2025-06-30): 100, 120, 80, 110. Media 102,5; mínimo 80; máximo 120.</li>
 *   <li>Posición frente a la media: 110 / 102,5 - 1 = 0,07317073. En el rango: (110 - 80) / (120 - 80) = 0,75.
 *       Distancia al máximo: 110 / 120 - 1 = -0,08333333.</li>
 *   <li>1 mes (2025-07-30): 121 / 110 - 1 = 0,1. 3 meses (2025-09-30): 99 / 110 - 1 = -0,1.
 *       12 meses (2026-06-30): 132 / 110 - 1 = 0,2.</li>
 *   <li>Peor caída: el mínimo posterior es 77 (2025-08-15): 77 / 110 - 1 = -0,3.</li>
 * </ul>
 */
@Import(TestcontainersConfiguration.class)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class ReviewApiTest {

    private static final String[] SERIES = {
        "2024-06-30=100", "2024-12-31=120", "2025-03-31=80", "2025-06-30=110",
        "2025-07-30=121", "2025-08-15=77", "2025-09-30=99", "2026-06-30=132"};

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
        HttpResponse<String> response = send("POST", "/carteras", "{\"name\":\"Revisión\",\"demo\":false}");
        assertEquals(201, response.statusCode(), response.body());
        return idOf(response);
    }

    private void newInstrument(String isin, String symbol) throws Exception {
        String json = "{\"isin\":\"" + isin + "\",\"name\":\"ETF\",\"accumulating\":true,\"referenceSymbol\":\"" + symbol + "\"}";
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

    private long trade(long portfolio, String isin, String date, String type, String quantity, String price) throws Exception {
        String json = "{\"portfolioId\":" + portfolio + ",\"isin\":\"" + isin + "\",\"date\":\"" + date
                + "\",\"type\":\"" + type + "\",\"quantity\":" + quantity + ",\"price\":" + price + "}";
        HttpResponse<String> response = send("POST", "/trades", json);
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

    // ---------------------------------------------------------------------------------------------

    @Test
    void aReviewedPurchaseMatchesTheHandCalculation() throws Exception {
        String isin = "IE00TRADE115";
        newInstrument(isin, "REV1.DE");
        prices("REV1.DE", SERIES);
        long portfolio = newPortfolio();
        long id = trade(portfolio, isin, "2025-06-30", "buy", "10", "110");

        HttpResponse<String> response = send("GET", "/trades/" + id + "/review", null);

        assertEquals(200, response.statusCode(), response.body());
        String body = response.body();
        assertTrue(body.contains("\"valuationDate\":\"2026-06-30\""), body);
        assertTrue(body.contains("\"entryCloseDate\":\"2025-06-30\""), body);
        assertNumbers(body, "entryClose", "110");
        assertNumbers(body, "positionVsMean", "0.07317073");
        assertNumbers(body, "positionInRange", "0.75");
        assertNumbers(body, "distanceToMax", "-0.08333333");
        assertTrue(body.contains("\"months\":12,\"complete\":true"), body);
        assertNumbers(body, "returnFraction", "0.1", "-0.1", "0.2");
        assertTrue(body.contains("\"targetDate\":\"2025-07-30\""), body);
        assertTrue(body.contains("\"targetDate\":\"2025-09-30\""), body);
        assertTrue(body.contains("\"targetDate\":\"2026-06-30\""), body);
        assertNumbers(body, "fraction", "-0.3");
        assertTrue(body.contains("\"worstDrawdown\":{\"fraction\":-0.3"), body);
        // Junio de 2025 solo tiene un cierre en la serie (el de la compra): ningún día por encima y entrada igual a la media.
        assertTrue(body.contains("\"complete\":true},\"timing\":{\"month\":\"2025-06\",\"available\":true,\"tradingDays\":1"), body);
        assertNumbers(body, "percentileHigher", "0");
        assertNumbers(body, "meanClose", "110");
        assertNumbers(body, "differenceFromMean", "0");
        assertTrue(body.contains("\"notes\":[]"), body);
    }

    @Test
    void theValuationDateIsTheEarliestLastDateOfTheOpenPositions() throws Exception {
        String lagging = "IE00TRADE123";
        String reviewed = "IE00TRADE131";
        newInstrument(reviewed, "REV2.DE");
        newInstrument(lagging, "REV3.DE");
        prices("REV2.DE", SERIES);
        prices("REV3.DE", "2025-06-30=50", "2026-03-31=55");
        long portfolio = newPortfolio();
        long id = trade(portfolio, reviewed, "2025-06-30", "buy", "10", "110");
        trade(portfolio, lagging, "2025-06-30", "buy", "1", "50");

        HttpResponse<String> response = send("GET", "/trades/" + id + "/review", null);

        assertEquals(200, response.statusCode(), response.body());
        String body = response.body();
        assertTrue(body.contains("\"valuationDate\":\"2026-03-31\""), body);
        // 1 y 3 meses ya cumplidos; 12 meses (2026-06-30) todavía no.
        assertNumbers(body, "returnFraction", "0.1", "-0.1");
        assertTrue(body.contains("\"months\":12,\"targetDate\":\"2026-06-30\",\"available\":false"), body);
        assertTrue(body.contains("\"worstDrawdown\":{\"fraction\":null"), body);
        assertTrue(body.contains("\"complete\":false},\"timing\":{"), body);
    }

    @Test
    void aReviewedSaleMatchesTheHandCalculation() throws Exception {
        // Compra de 10 a 110 (2025-06-30) y venta de 10 a 121 (2025-07-30), serie SERIES.
        //  - Contexto de salida (ventana 2024-07-30 a 2025-07-30: 120, 80, 110, 121): media 107,75;
        //    121 / 107,75 - 1 = 0,12296984; rango (121 - 80) / (121 - 80) = 1; distancia al máximo 0.
        //  - Tras vender: 1 mes (2025-08-30, sin cotización) usa el 08-15 = 77: 77 / 121 - 1 = -0,36363636;
        //    3 meses (2025-10-30) usa el 09-30 = 99: 99 / 121 - 1 = -0,18181818; 12 meses aún no ha terminado.
        //  - Plusvalía FIFO: (121 - 110) x 10 = 110. Cobrado: 10 x 121 = 1.210.
        //  - Si se hubieran mantenido: 10 x 132 (cierre del 2026-06-30) = 1.320; diferencia 1.320 - 1.210 = 110.
        String isin = "IE00TRADE164";
        newInstrument(isin, "REV4.DE");
        prices("REV4.DE", SERIES);
        long portfolio = newPortfolio();
        long purchase = trade(portfolio, isin, "2025-06-30", "buy", "10", "110");
        long sale = trade(portfolio, isin, "2025-07-30", "sell", "10", "121");

        HttpResponse<String> response = send("GET", "/trades/" + sale + "/review", null);

        assertEquals(200, response.statusCode(), response.body());
        String body = response.body();
        assertTrue(body.contains("\"valuationDate\":\"2026-06-30\""), body);
        assertNumbers(body, "exitClose", "121");
        assertNumbers(body, "positionVsMean", "0.12296984");
        assertNumbers(body, "positionInRange", "1");
        assertNumbers(body, "distanceToMax", "0");
        assertNumbers(body, "returnFraction", "-0.36363636", "-0.18181818");
        assertTrue(body.contains("\"months\":12,\"targetDate\":\"2026-07-30\",\"available\":false"), body);
        assertNumbers(body, "realizedGainEur", "110");
        assertNumbers(body, "proceedsEur", "1210");
        assertNumbers(body, "valueIfHeldEur", "1320");
        assertNumbers(body, "differenceEur", "110");
        assertTrue(body.contains("\"purchaseTradeId\":" + purchase), body);
        assertNumbers(body, "buyPrice", "110");
    }

    @Test
    void aPurchaseWhosePricesDisappearedCannotBeReviewed() throws Exception {
        // Sin precios no se puede registrar una compra; esto cubre que desaparezcan después.
        String isin = "IE00TRADE156";
        newInstrument(isin, "REV5.DE");
        prices("REV5.DE", "2025-06-30=110");
        long portfolio = newPortfolio();
        long id = trade(portfolio, isin, "2025-06-30", "buy", "10", "110");
        jdbc.update("delete from precio_diario where cotizacion_id in (select id from cotizacion where isin = ?)", isin);

        HttpResponse<String> response = send("GET", "/trades/" + id + "/review", null);

        assertEquals(409, response.statusCode(), response.body());
        assertTrue(response.body().contains("REVISION_SIN_PRECIOS"), response.body());
    }

    @Test
    void anUnknownTradeIsNotFound() throws Exception {
        assertEquals(404, send("GET", "/trades/999999999/review", null).statusCode());
    }
}
