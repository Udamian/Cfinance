package com.cfinance.backend.instrumentos;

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
 * Edición de instrumentos por la API (documento v2.0, sección 13): datos, respaldo y la regla de que un símbolo
 * con precios guardados no se cambia ni se quita.
 */
@Import(TestcontainersConfiguration.class)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class InstrumentEditApiTest {

    private static final String NAME_AND_BACKUP = "IE00INST0010";
    private static final String FREE_SYMBOL = "IE00INST0028";
    private static final String WITH_PRICES = "IE00INST0036";
    private static final String REMOVE_BACKUP = "IE00INST0044";
    private static final String OWNER = "IE00INST0051";
    private static final String CLAIMER = "IE00INST0069";
    private static final String INVALID = "IE00INST0077";
    private static final String SYMBOL_TAKER = "IE00INST0085";
    private static final String SAME_ISIN = "IE00INST0093";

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


    private static String body(String isin, String name, String reference, String backup, String launch) {
        return "{" + (isin == null ? "" : "\"isin\":\"" + isin + "\",") + "\"name\":\"" + name + "\",\"accumulating\":true,"
                + "\"launchDate\":" + (launch == null ? "null" : "\"" + launch + "\"") + ",\"referenceSymbol\":\"" + reference
                + "\",\"backupSymbol\":" + (backup == null ? "null" : "\"" + backup + "\"") + "}";
    }

    private static void assertRejected(int status, String code, HttpResponse<String> response) {
        assertEquals(status, response.statusCode(), response.body());
        assertTrue(response.body().contains(code), code + " en " + response.body());
    }

    @Test
    void theNameTheLaunchDateAndANewBackupCanBeEdited() throws Exception {
        newInstrument(NAME_AND_BACKUP, "EDT1.DE");

        HttpResponse<String> response = send("PUT", "/instruments/" + NAME_AND_BACKUP,
                body(null, "Nombre nuevo", "EDT1.DE", "EDT1.MI", "2020-01-02"));

        assertEquals(200, response.statusCode(), response.body());
        assertTrue(response.body().contains("\"name\":\"Nombre nuevo\""), response.body());
        assertTrue(response.body().contains("\"launchDate\":\"2020-01-02\""), response.body());
        assertTrue(response.body().contains("\"role\":\"respaldo\",\"market\":\"MILAN\",\"symbol\":\"EDT1.MI\""), response.body());
        assertTrue(send("GET", "/instruments/" + NAME_AND_BACKUP, null).body().contains("EDT1.MI"));
    }

    @Test
    void theIsinInTheBodyMayRepeatThePathOne() throws Exception {
        newInstrument(SAME_ISIN, "EDT8.DE");

        HttpResponse<String> response = send("PUT", "/instruments/" + SAME_ISIN,
                body(SAME_ISIN.toLowerCase(), "Mismo ISIN", "EDT8.DE", null, null));

        assertEquals(200, response.statusCode(), response.body());
        assertTrue(response.body().contains("\"name\":\"Mismo ISIN\""), response.body());
    }

    @Test
    void aSymbolWithoutPricesCanBeChangedAndTheOldOneIsFreed() throws Exception {
        newInstrument(FREE_SYMBOL, "EDT2.DE");

        HttpResponse<String> response = send("PUT", "/instruments/" + FREE_SYMBOL,
                body(FREE_SYMBOL, "ETF EDT2.DE", "EDT2X.DE", null, null));

        assertEquals(200, response.statusCode(), response.body());
        assertTrue(response.body().contains("\"symbol\":\"EDT2X.DE\""), response.body());
        assertTrue(!response.body().contains("\"symbol\":\"EDT2.DE\""), response.body());
        newInstrument(SYMBOL_TAKER, "EDT2.DE");                           // el símbolo antiguo ya está libre
    }

    @Test
    void aSymbolWithStoredPricesCannotBeChangedOrRemoved() throws Exception {
        newInstrument(WITH_PRICES, "EDT3.DE");
        assertEquals(200, send("PUT", "/instruments/" + WITH_PRICES, body(null, "ETF EDT3.DE", "EDT3.DE", "EDT3.MI", null)).statusCode());
        prices("EDT3.DE", "2025-01-02=100");
        prices("EDT3.MI", "2025-01-02=100");
        String path = "/instruments/" + WITH_PRICES;

        assertRejected(409, "SIMBOLO_CON_PRECIOS", send("PUT", path, body(null, "ETF EDT3.DE", "OTRO3.DE", "EDT3.MI", null)));
        assertRejected(409, "SIMBOLO_CON_PRECIOS", send("PUT", path, body(null, "ETF EDT3.DE", "EDT3.DE", "OTRO3.MI", null)));
        assertRejected(409, "SIMBOLO_CON_PRECIOS", send("PUT", path, body(null, "ETF EDT3.DE", "EDT3.DE", null, null)));
        // Lo que no cambia sí se puede editar, y el rechazo no tocó nada.
        HttpResponse<String> response = send("PUT", path, body(null, "Otro nombre", "EDT3.DE", "EDT3.MI", null));
        assertEquals(200, response.statusCode(), response.body());
        assertTrue(response.body().contains("EDT3.DE") && response.body().contains("EDT3.MI"), response.body());
    }

    @Test
    void aBackupWithoutPricesCanBeRemoved() throws Exception {
        newInstrument(REMOVE_BACKUP, "EDT4.DE");
        send("PUT", "/instruments/" + REMOVE_BACKUP, body(null, "ETF EDT4.DE", "EDT4.DE", "EDT4.MI", null));

        HttpResponse<String> response = send("PUT", "/instruments/" + REMOVE_BACKUP, body(null, "ETF EDT4.DE", "EDT4.DE", null, null));

        assertEquals(200, response.statusCode(), response.body());
        assertTrue(!response.body().contains("respaldo"), response.body());
        assertTrue(!send("GET", "/instruments/" + REMOVE_BACKUP, null).body().contains("EDT4.MI"));
    }

    @Test
    void aSymbolOfAnotherInstrumentIsAConflict() throws Exception {
        newInstrument(OWNER, "EDT5.DE");
        newInstrument(CLAIMER, "EDT6.DE");
        assertEquals(200, send("PUT", "/instruments/" + OWNER, body(null, "ETF EDT5.DE", "EDT5.DE", "EDT5.MI", null)).statusCode());

        assertRejected(409, "SIMBOLO_REFERENCIA_DUPLICADO",
                send("PUT", "/instruments/" + CLAIMER, body(null, "ETF", "EDT5.DE", null, null)));
        assertRejected(409, "SIMBOLO_RESPALDO_DUPLICADO",
                send("PUT", "/instruments/" + CLAIMER, body(null, "ETF", "EDT6.DE", "EDT5.MI", null)));
    }

    @Test
    void invalidEditsAreRejected() throws Exception {
        String path = "/instruments/" + INVALID;
        newInstrument(INVALID, "EDT7.DE");

        assertEquals(404, send("PUT", "/instruments/IE00INST9999", body(null, "ETF", "EDT7.DE", null, null)).statusCode());
        assertRejected(422, "ISIN_NO_CAMBIABLE", send("PUT", path, body(NAME_AND_BACKUP, "ETF", "EDT7.DE", null, null)));
        assertRejected(422, "NOMBRE_OBLIGATORIO", send("PUT", path, body(null, " ", "EDT7.DE", null, null)));
        assertRejected(422, "SIMBOLO_REFERENCIA_FORMATO", send("PUT", path, body(null, "ETF", "edt 7", null, null)));
        assertRejected(422, "LANZAMIENTO_FUTURO", send("PUT", path, body(null, "ETF", "EDT7.DE", null, "2999-01-01")));
        String distributing = body(null, "ETF", "EDT7.DE", null, null).replace("\"accumulating\":true", "\"accumulating\":false");
        assertRejected(422, "DISTRIBUCION_RECHAZADA", send("PUT", path, distributing));
    }
}
