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
 * El comparador de punta a punta (documento v2.0, sección 11.4), con cálculo a mano. Compra de 10 unidades a
 * 100 el 2025-06-30 (capital 1000) en CMP1, frente a CMP2:
 * <ul>
 *   <li>CMP1: 100, 110, 90 y 130 a 0, 1, 3 y 12 meses: +0,10, -0,10 y +0,30; valdría 1100, 900 y 1300.</li>
 *   <li>CMP2: 50, 52, 51 y 60: +0,04, +0,02 y +0,20; valdría 1040, 1020 y 1200.</li>
 *   <li>Diferencia (alternativa menos activo): -60, +120 y -100 euros; -0,06, +0,12 y -0,10 en puntos.</li>
 * </ul>
 */
@Import(TestcontainersConfiguration.class)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class CompareApiTest {

    private static final String OWN = "IE00VALU0061";
    private static final String ALT = "IE00VALU0079";
    private static final String SHORT = "IE00VALU0087";
    private static final String LATE = "IE00VALU0095";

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

    /** Los instrumentos y sus precios se crean una vez: la base de datos es la misma para todas las pruebas. */
    private synchronized void seed() throws Exception {
        if (seeded) {
            return;
        }
        newInstrument(OWN, "CMP1.DE");
        newInstrument(ALT, "CMP2.DE");
        newInstrument(SHORT, "CMP3.DE");
        newInstrument(LATE, "CMP4.DE");
        prices("CMP1.DE", "2025-06-30=100", "2025-07-30=110", "2025-09-30=90", "2026-06-30=130");
        prices("CMP2.DE", "2025-06-30=50", "2025-07-30=52", "2025-09-30=51", "2026-06-30=60");
        prices("CMP3.DE", "2025-06-30=20", "2025-07-30=21", "2025-09-30=22");
        prices("CMP4.DE", "2025-08-01=10", "2026-06-30=12");
        seeded = true;
    }

    /** Deja en el catálogo solo estos instrumentos, para que la elección por defecto no dependa de otras pruebas. */
    private void catalogOnly(String... isins) {
        jdbc.update("update instrumento set en_catalogo = false");
        for (String isin : isins) {
            jdbc.update("update instrumento set en_catalogo = true where isin = ?", isin);
        }
    }

    private long buy(long portfolio) throws Exception {
        String json = "{\"portfolioId\":" + portfolio + ",\"isin\":\"" + OWN + "\",\"date\":\"2025-06-30\","
                + "\"type\":\"buy\",\"quantity\":10,\"price\":100}";
        HttpResponse<String> response = send("POST", "/trades", json);
        assertEquals(201, response.statusCode(), response.body());
        return idOf(response);
    }

    private HttpResponse<String> compare(long trade, String alt) throws Exception {
        return send("GET", "/trades/" + trade + "/compare" + (alt == null ? "" : "?alt=" + alt), null);
    }

    // ---------------------------------------------------------------------------------------------

    @Test
    void theSameMoneyInTheAlternativeMatchesTheHandCalculation() throws Exception {
        seed();
        catalogOnly(OWN, ALT, SHORT);
        long trade = buy(newPortfolio());

        HttpResponse<String> response = compare(trade, ALT);

        assertEquals(200, response.statusCode(), response.body());
        String body = response.body();
        assertTrue(body.contains("\"alternativeIsin\":\"" + ALT + "\""), body);
        assertTrue(body.contains("\"valuationDate\":\"2026-06-30\""), body);
        assertNumbers(body, "capitalEur", "1000");
        assertNumbers(body, "alternativeEntryClose", "50");
        assertNumbers(body, "ownReturn", "0.1", "-0.1", "0.3");
        assertNumbers(body, "altReturn", "0.04", "0.02", "0.2");
        assertNumbers(body, "ownValueEur", "1100", "900", "1300");
        assertNumbers(body, "altValueEur", "1040", "1020", "1200");
        assertNumbers(body, "differenceEur", "-60", "120", "-100");
        assertNumbers(body, "differencePoints", "-0.06", "0.12", "-0.1");
    }

    @Test
    void withoutAnAlternativeTheDefaultOfThePortfolioSettingsIsUsed() throws Exception {
        seed();
        catalogOnly(OWN, ALT, SHORT);
        long portfolio = newPortfolio();
        long trade = buy(portfolio);
        jdbc.update("update cartera set alternativa_defecto = ? where id = ?", SHORT, portfolio);

        HttpResponse<String> response = compare(trade, null);

        assertEquals(200, response.statusCode(), response.body());
        assertTrue(response.body().contains("\"alternativeIsin\":\"" + SHORT + "\""), response.body());
    }

    @Test
    void ifTheDefaultIsTheAssetItselfTheNextOfTheCatalogIsUsed() throws Exception {
        seed();
        catalogOnly(OWN, ALT, SHORT);
        long portfolio = newPortfolio();
        long trade = buy(portfolio);
        jdbc.update("update cartera set alternativa_defecto = ? where id = ?", OWN, portfolio);

        HttpResponse<String> response = compare(trade, null);

        assertEquals(200, response.statusCode(), response.body());
        assertTrue(response.body().contains("\"alternativeIsin\":\"" + ALT + "\""), response.body());
    }

    @Test
    void theComparisonStopsWhereTheAlternativeRunsOutOfData() throws Exception {
        seed();
        catalogOnly(OWN, ALT, SHORT);
        long trade = buy(newPortfolio());

        HttpResponse<String> response = compare(trade, SHORT);   // CMP3 llega hasta 2025-09-30: 20, 21, 22

        assertEquals(200, response.statusCode(), response.body());
        String body = response.body();
        assertTrue(body.contains("\"valuationDate\":\"2025-09-30\""), body);
        assertNumbers(body, "altReturn", "0.05", "0.1");          // 21 / 20 - 1 y 22 / 20 - 1
        assertNumbers(body, "differencePoints", "-0.05", "0.2");
        assertTrue(body.contains("\"months\":12,\"targetDate\":\"2026-06-30\",\"available\":false"), body);
    }

    @Test
    void invalidAlternativesAndSalesAreRejected() throws Exception {
        seed();
        catalogOnly(OWN, ALT);
        long portfolio = newPortfolio();
        long trade = buy(portfolio);
        String sale = "{\"portfolioId\":" + portfolio + ",\"isin\":\"" + OWN + "\",\"date\":\"2025-07-30\","
                + "\"type\":\"sell\",\"quantity\":5,\"price\":110}";
        long sold = idOf(send("POST", "/trades", sale));

        assertEquals(404, compare(999999, ALT).statusCode());
        assertRejected(422, "COMPARAR_SOLO_COMPRAS", compare(sold, ALT));
        assertRejected(422, "ALTERNATIVA_DESCONOCIDA", compare(trade, "IE00VALU0004"));
        assertRejected(422, "ALTERNATIVA_FUERA_DE_CATALOGO", compare(trade, SHORT));
        assertRejected(422, "ALTERNATIVA_IGUAL_AL_ACTIVO", compare(trade, OWN));
    }

    @Test
    void anAlternativeThatDidNotExistYetOrThatHasNoOtherCatalogEntryGivesAConflict() throws Exception {
        seed();
        catalogOnly(OWN, LATE);
        long trade = buy(newPortfolio());

        // CMP4 empieza el 2025-08-01, después de la compra.
        assertRejected(409, "ALTERNATIVA_SIN_PRECIOS", compare(trade, LATE));

        catalogOnly(OWN);
        assertRejected(409, "SIN_ALTERNATIVA", compare(trade, null));
    }

    private HttpResponse<String> alternatives(long trade) throws Exception {
        return send("GET", "/trades/" + trade + "/alternatives", null);
    }

    @Test
    void theComparisonWithAllTheCatalogListsEveryAlternativeWithDataAndSetsAsideTheRest() throws Exception {
        seed();
        catalogOnly(OWN, ALT, SHORT, LATE);
        long trade = buy(newPortfolio());

        HttpResponse<String> response = alternatives(trade);

        assertEquals(200, response.statusCode(), response.body());
        String body = response.body();
        assertTrue(body.contains("\"defaultAlternative\":\"" + ALT + "\""), body);
        // Una comparación por alternativa con datos, ordenadas por ISIN: CMP2 y CMP3. CMP4 empieza después de la compra.
        assertTrue(body.indexOf("\"alternativeIsin\":\"" + ALT + "\"") < body.indexOf("\"alternativeIsin\":\"" + SHORT + "\""), body);
        assertEquals(2, numbers(body, "alternativeEntryClose").size(), body);
        assertNumbers(body, "altReturn", "0.04", "0.02", "0.2", "0.05", "0.1");
        assertNumbers(body, "ownReturn", "0.1", "-0.1", "0.3", "0.1", "-0.1");
        assertTrue(body.contains("\"skipped\":[{\"isin\":\"" + LATE + "\""), body);
        assertTrue(body.contains("No tenía precios en o antes del 2025-06-30."), body);
        assertTrue(!body.contains("\"alternativeIsin\":\"" + OWN + "\""), "el propio activo no es alternativa: " + body);
    }

    @Test
    void theComparisonWithAllTheCatalogIsEmptyWhenNoOtherInstrumentHasData() throws Exception {
        seed();
        catalogOnly(OWN, LATE);
        long trade = buy(newPortfolio());

        HttpResponse<String> response = alternatives(trade);

        assertEquals(200, response.statusCode(), response.body());
        assertTrue(response.body().contains("\"defaultAlternative\":null"), response.body());
        assertTrue(response.body().contains("\"alternatives\":[]"), response.body());
    }

    @Test
    void theComparisonWithAllTheCatalogRejectsSalesAndUnknownTrades() throws Exception {
        seed();
        catalogOnly(OWN, ALT);
        long portfolio = newPortfolio();
        buy(portfolio);
        String sale = "{\"portfolioId\":" + portfolio + ",\"isin\":\"" + OWN + "\",\"date\":\"2025-07-30\","
                + "\"type\":\"sell\",\"quantity\":5,\"price\":110}";
        long sold = idOf(send("POST", "/trades", sale));

        assertEquals(404, alternatives(999999).statusCode());
        assertRejected(422, "COMPARAR_SOLO_COMPRAS", alternatives(sold));
    }

    private static void assertRejected(int status, String code, HttpResponse<String> response) {
        assertEquals(status, response.statusCode(), response.body());
        assertTrue(response.body().contains(code), code + " en " + response.body());
    }
}
