package com.cfinance.backend.copia;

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
 * La copia de seguridad de punta a punta: exportar y restaurar sin pérdidas (documento v2.0, sección 16).
 * Lo restaurado tiene que dar lo mismo que el original: operaciones (con el motivo y su fecha), efectivo,
 * ajustes, lotes, posiciones y evolución.
 */
@Import(TestcontainersConfiguration.class)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class BackupApiTest {

    private static final String A = "IE00VALU0137";
    private static final String B = "IE00VALU0145";
    private static final String NO_PRICES = "IE00VALU0152";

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

    private void cash(long portfolio, String name, String since, String balance, String tae) throws Exception {
        String json = "{\"portfolioId\":" + portfolio + ",\"name\":\"" + name + "\",\"since\":\"" + since
                + "\",\"balance\":" + balance + ",\"tae\":" + tae + "}";
        HttpResponse<String> response = send("POST", "/cash", json);
        assertEquals(201, response.statusCode(), response.body());
    }

    private synchronized void seed() throws Exception {
        if (seeded) {
            return;
        }
        newInstrument(A, "BKP1.DE");
        newInstrument(B, "BKP2.DE");
        newInstrument(NO_PRICES, "BKP3.DE");
        prices("BKP1.DE", "2025-01-02=100", "2025-03-03=110", "2025-06-30=120");
        prices("BKP2.DE", "2025-01-02=50", "2025-06-30=55");
        seeded = true;
    }

    /** Quita lo que cambia entre dos carteras con el mismo contenido: sus identificadores. */
    private static String withoutIds(String body) {
        return body.replaceAll("\"id\":\\d+,", "").replaceAll("\"portfolioId\":\\d+,?", "");
    }

    private int portfolioCount() throws Exception {
        Matcher m = ID.matcher(send("GET", "/carteras", null).body());
        int count = 0;
        while (m.find()) {
            count++;
        }
        return count;
    }

    private BigDecimal pendingUnits(long portfolio) {
        return jdbc.queryForObject("select coalesce(sum(l.cantidad_pendiente), 0) from lote l "
                + "join operacion o on o.id = l.operacion_compra_id where o.cartera_id = ?", BigDecimal.class, portfolio);
    }

    private void postTrade(long portfolio, String json) throws Exception {
        HttpResponse<String> response = send("POST", "/trades", "{\"portfolioId\":" + portfolio + "," + json + "}");
        assertEquals(201, response.statusCode(), response.body());
    }

    private static String file(String portfolio, String settings, String trades, String cash) {
        return "{\"format\":\"cfinance-backup\",\"version\":1,\"portfolio\":{\"name\":\"" + portfolio + "\",\"demo\":false},"
                + "\"settings\":" + settings + ",\"trades\":" + trades + ",\"cash\":" + cash + "}";
    }

    private static final String DEFAULT_SETTINGS = "{\"defaultAlternative\":null,\"staleDays\":5,\"priceDeviationPct\":3}";

    // ---------------------------------------------------------------------------------------------

    @Test
    void aRestoredPortfolioIsIdenticalToTheOriginal() throws Exception {
        seed();
        jdbc.update("update instrumento set en_catalogo = true where isin = ?", B);
        long original = newPortfolio();
        postTrade(original, "\"isin\":\"" + A + "\",\"date\":\"2025-01-02\",\"type\":\"buy\",\"quantity\":10,"
                + "\"price\":100,\"commission\":5,\"motive\":\"Entrada gradual\"");
        postTrade(original, "\"isin\":\"" + A + "\",\"date\":\"2025-03-03\",\"type\":\"sell\",\"quantity\":4,\"price\":110");
        postTrade(original, "\"isin\":\"" + B + "\",\"date\":\"2025-01-02\",\"type\":\"buy\",\"quantity\":20,"
                + "\"price\":50,\"amountEur\":1003");
        cash(original, "Cuenta", "2025-01-01", "1000", "0.03");
        cash(original, "Cuenta", "2025-04-01", "1500", "null");
        assertEquals(200, send("PUT", "/settings?portfolioId=" + original,
                "{\"defaultAlternative\":\"" + B + "\",\"staleDays\":9,\"priceDeviationPct\":2.5}").statusCode());

        HttpResponse<String> exported = send("GET", "/backup?portfolioId=" + original, null);

        assertEquals(200, exported.statusCode(), exported.body());
        assertTrue(exported.body().contains("\"format\":\"cfinance-backup\""), exported.body());
        assertTrue(exported.body().contains("\"version\":1"), exported.body());

        HttpResponse<String> restored = send("POST", "/backup/restore", exported.body());

        assertEquals(201, restored.statusCode(), restored.body());
        assertTrue(restored.body().contains("\"trades\":3,\"cash\":2"), restored.body());
        long copy = idOf(restored);
        assertTrue(copy != original);

        for (String path : new String[] {"/trades", "/cash", "/settings", "/positions", "/portfolio/evolution"}) {
            String before = withoutIds(send("GET", path + "?portfolioId=" + original, null).body());
            String after = withoutIds(send("GET", path + "?portfolioId=" + copy, null).body());
            assertEquals(before, after, path);
        }
        assertEquals(0, new BigDecimal("26").compareTo(pendingUnits(original)));
        assertEquals(0, new BigDecimal("26").compareTo(pendingUnits(copy)));
        String copied = send("GET", "/trades?portfolioId=" + copy, null).body();
        assertTrue(copied.contains("Entrada gradual"), copied);
        // El motivo conserva la fecha en que se anotó, no la de la restauración.
        String noted = Pattern.compile("\"motiveNotedAt\":\"([^\"]+)\"")
                .matcher(send("GET", "/trades?portfolioId=" + original, null).body()).results().findFirst().orElseThrow().group(1);
        assertTrue(copied.contains(noted), noted + " en " + copied);
    }

    @Test
    void aBackupCanBeRestoredBeforeThePricesAreDownloaded() throws Exception {
        seed();
        String trades = "[{\"isin\":\"" + NO_PRICES + "\",\"date\":\"2025-01-10\",\"type\":\"buy\",\"quantity\":3,\"price\":10}]";

        HttpResponse<String> response = send("POST", "/backup/restore", file("Nueva", DEFAULT_SETTINGS, trades, "[]"));

        assertEquals(201, response.statusCode(), response.body());
        assertTrue(response.body().contains("\"trades\":1"), response.body());
        assertEquals(0, new BigDecimal("3").compareTo(pendingUnits(idOf(response))));
    }

    @Test
    void anAlternativeMissingFromTheCatalogIsDroppedWithAWarning() throws Exception {
        seed();
        String settings = "{\"defaultAlternative\":\"" + A + "\",\"staleDays\":8,\"priceDeviationPct\":4}";

        HttpResponse<String> response = send("POST", "/backup/restore", file("Otra", settings, "[]", "[]"));

        assertEquals(201, response.statusCode(), response.body());
        assertTrue(response.body().contains("ALTERNATIVA_DESCARTADA"), response.body());
        HttpResponse<String> restoredSettings = send("GET", "/settings?portfolioId=" + idOf(response), null);
        assertTrue(restoredSettings.body().contains("\"defaultAlternative\":null"), restoredSettings.body());
        assertNumbers(restoredSettings.body(), "staleDays", "8");
    }

    @Test
    void aFileThatIsNotACompatibleBackupIsRejected() throws Exception {
        int before = portfolioCount();

        HttpResponse<String> notABackup = send("POST", "/backup/restore", "{\"format\":\"otra-cosa\",\"version\":1}");
        HttpResponse<String> newer = send("POST", "/backup/restore", "{\"format\":\"cfinance-backup\",\"version\":2}");

        assertEquals(422, notABackup.statusCode(), notABackup.body());
        assertTrue(notABackup.body().contains("FORMATO_DESCONOCIDO"), notABackup.body());
        assertEquals(422, newer.statusCode(), newer.body());
        assertTrue(newer.body().contains("VERSION_NO_SOPORTADA"), newer.body());
        assertEquals(before, portfolioCount());
    }

    @Test
    void aBrokenBackupReportsEveryProblemAndCreatesNothing() throws Exception {
        seed();
        int before = portfolioCount();
        String trades = "["
                + "{\"isin\":\"IE00VALU0111\",\"date\":\"2025-01-10\",\"type\":\"buy\",\"quantity\":1,\"price\":10},"
                + "{\"isin\":\"IE00VALU0111\",\"date\":\"2025-01-11\",\"type\":\"buy\",\"quantity\":1,\"price\":10},"
                + "{\"isin\":\"" + A + "\",\"date\":\"2025-01-10\",\"type\":\"sell\",\"quantity\":5,\"price\":100}]";

        HttpResponse<String> response = send("POST", "/backup/restore", file("Rota", DEFAULT_SETTINGS, trades, "[]"));

        assertEquals(422, response.statusCode(), response.body());
        assertTrue(response.body().contains("trades[0].isin"), response.body());
        assertTrue(!response.body().contains("trades[1].isin"), response.body());     // el desconocido se dice una vez
        assertTrue(response.body().contains("VENTA_SUPERA_LO_COMPRADO"), response.body());
        assertEquals(before, portfolioCount());
    }

    @Test
    void aBadCashSegmentRollsBackThePortfolioAlreadyCreated() throws Exception {
        int before = portfolioCount();
        String cash = "[{\"name\":\"Cuenta\",\"since\":\"2025-01-01\",\"balance\":-5}]";

        HttpResponse<String> response = send("POST", "/backup/restore", file("Rota", DEFAULT_SETTINGS, "[]", cash));

        assertEquals(422, response.statusCode(), response.body());
        assertTrue(response.body().contains("cash[0].balance"), response.body());
        assertEquals(before, portfolioCount());
    }

    @Test
    void exportingAnUnknownPortfolioIsRejected() throws Exception {
        assertEquals(422, send("GET", "/backup?portfolioId=999999", null).statusCode());
    }
}
