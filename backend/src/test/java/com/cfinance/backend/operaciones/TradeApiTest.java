package com.cfinance.backend.operaciones;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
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
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Carteras y operaciones contra un PostgreSQL real, con precios insertados a mano.
 *
 * <p>Comparte base de datos con las demás pruebas de la API (mismo contexto en caché): cada prueba usa
 * su propia cartera y su propio ISIN. Los ISIN {@code IE00TRADE0x} son ficticios pero con dígito de
 * control válido. Los precios son de 2025 y «hoy» es el real, así que casi todas las respuestas llevan
 * también el aviso {@code DATO_ANTIGUO}; las pruebas no dependen de él.
 */
@Import(TestcontainersConfiguration.class)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class TradeApiTest {

    private static final Pattern ID = Pattern.compile("\"id\":(\\d+)");

    @Value("${local.server.port}")
    private int port;

    @Autowired
    private JdbcTemplate jdbc;

    private final HttpClient client = HttpClient.newHttpClient();

    // ---- ayudas ----------------------------------------------------------------------------------

    private HttpResponse<String> send(String method, String path, String json) throws Exception {
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path))
                .header("Content-Type", "application/json");
        request.method(method, json == null ? BodyPublishers.noBody() : BodyPublishers.ofString(json));
        return client.send(request.build(), BodyHandlers.ofString());
    }

    private long idOf(HttpResponse<String> response) {
        Matcher m = ID.matcher(response.body());
        assertTrue(m.find(), response.body());
        return Long.parseLong(m.group(1));
    }

    private long newPortfolio() throws Exception {
        HttpResponse<String> response = send("POST", "/carteras", "{\"name\":\"Cartera de prueba\",\"demo\":false}");
        assertEquals(201, response.statusCode(), response.body());
        return idOf(response);
    }

    private void newInstrument(String isin, String symbol, String backup) throws Exception {
        String json = """
                {"isin":"%s","name":"ETF de prueba","accumulating":true,"referenceSymbol":"%s","backupSymbol":%s}
                """.formatted(isin, symbol, backup == null ? "null" : "\"" + backup + "\"");
        assertEquals(201, send("POST", "/instruments", json).statusCode());
    }

    private void price(String symbol, String date, String close) {
        jdbc.update("insert into precio_diario (cotizacion_id, fecha, cierre, fuente) "
                        + "select id, ?, ?, 'yfinance' from cotizacion where simbolo = ?",
                java.sql.Date.valueOf(LocalDate.parse(date)), new BigDecimal(close), symbol);
    }

    private static String trade(long portfolio, String isin, String date, String type, String qty, String price, String motive) {
        return """
                {"portfolioId":%d,"isin":"%s","date":"%s","type":"%s","quantity":%s,"price":%s,"motive":%s}
                """.formatted(portfolio, isin, date, type, qty, price, motive == null ? "null" : "\"" + motive + "\"");
    }

    private int storedTrades(long portfolio) {
        return jdbc.queryForObject("select count(*) from operacion where cartera_id = ?", Integer.class, portfolio);
    }

    // ---- carteras --------------------------------------------------------------------------------

    @Test
    void aPortfolioNeedsAName() throws Exception {
        HttpResponse<String> response = send("POST", "/carteras", "{\"name\":\"  \"}");

        assertEquals(422, response.statusCode(), response.body());
        assertTrue(response.body().contains("NOMBRE_OBLIGATORIO"), response.body());
    }

    @Test
    void aCreatedPortfolioIsListed() throws Exception {
        long id = newPortfolio();

        HttpResponse<String> list = send("GET", "/carteras", null);

        assertEquals(200, list.statusCode());
        assertTrue(list.body().contains("\"id\":" + id), list.body());
    }

    // ---- altas -----------------------------------------------------------------------------------

    @Test
    void aPurchaseIsSavedWithItsMotiveAndTheMomentItWasNoted() throws Exception {
        String isin = "IE00TRADE016";
        newInstrument(isin, "TRD1.DE", null);
        price("TRD1.DE", "2025-06-30", "110");
        long portfolio = newPortfolio();

        HttpResponse<String> response = send("POST", "/trades", trade(portfolio, isin, "2025-06-30", "buy", "10", "110", "Aportación mensual"));

        assertEquals(201, response.statusCode(), response.body());
        assertTrue(response.body().contains("\"type\":\"BUY\""), response.body());
        assertFalse(response.body().contains("PRECIO_DISTINTO_DEL_CIERRE"), response.body());
        assertEquals("compra", jdbc.queryForObject("select tipo from operacion where cartera_id = ?", String.class, portfolio));
        assertEquals("Aportación mensual", jdbc.queryForObject("select motivo from operacion where cartera_id = ?", String.class, portfolio));
        assertEquals(Boolean.TRUE, jdbc.queryForObject(
                "select motivo_anotado_en is not null from operacion where cartera_id = ?", Boolean.class, portfolio));
    }

    @Test
    void aTradeWithoutMotiveHasNoMotiveTimestamp() throws Exception {
        String isin = "IE00TRADE024";
        newInstrument(isin, "TRD2.DE", null);
        price("TRD2.DE", "2025-06-30", "110");
        long portfolio = newPortfolio();

        assertEquals(201, send("POST", "/trades", trade(portfolio, isin, "2025-06-30", "buy", "1", "110", null)).statusCode());

        assertEquals(Boolean.TRUE, jdbc.queryForObject(
                "select motivo is null and motivo_anotado_en is null from operacion where cartera_id = ?", Boolean.class, portfolio));
    }

    @Test
    void aSaleLargerThanThePurchaseIsRejectedAndNotStored() throws Exception {
        String isin = "IE00TRADE032";
        newInstrument(isin, "TRD3.DE", null);
        price("TRD3.DE", "2025-06-30", "110");
        price("TRD3.DE", "2025-07-01", "111");
        long portfolio = newPortfolio();
        assertEquals(201, send("POST", "/trades", trade(portfolio, isin, "2025-06-30", "buy", "10", "110", null)).statusCode());

        HttpResponse<String> tooMuch = send("POST", "/trades", trade(portfolio, isin, "2025-07-01", "sell", "10.5", "111", null));
        HttpResponse<String> exact = send("POST", "/trades", trade(portfolio, isin, "2025-07-01", "sell", "10", "111", null));

        assertEquals(422, tooMuch.statusCode(), tooMuch.body());
        assertTrue(tooMuch.body().contains("VENTA_SUPERA_LO_COMPRADO"), tooMuch.body());
        assertEquals(201, exact.statusCode(), exact.body());
        assertEquals(2, storedTrades(portfolio));
    }

    @Test
    void aPriceFarFromTheCloseIsSavedWithAWarning() throws Exception {
        String isin = "IE00TRADE040";
        newInstrument(isin, "TRD4.DE", null);
        price("TRD4.DE", "2025-06-30", "110");
        long portfolio = newPortfolio();

        HttpResponse<String> response = send("POST", "/trades", trade(portfolio, isin, "2025-06-30", "buy", "1", "55", null));

        assertEquals(201, response.statusCode(), response.body());
        assertTrue(response.body().contains("PRECIO_DISTINTO_DEL_CIERRE"), response.body());
        assertEquals(1, storedTrades(portfolio));
    }

    @Test
    void anInstrumentWithoutPricesIsRejectedAndNothingIsStored() throws Exception {
        String isin = "IE00TRADE057";
        newInstrument(isin, "TRD5.DE", null);
        long portfolio = newPortfolio();

        HttpResponse<String> response = send("POST", "/trades", trade(portfolio, isin, "2025-06-30", "buy", "1", "110", null));

        assertEquals(422, response.statusCode(), response.body());
        assertTrue(response.body().contains("SIN_PRECIOS"), response.body());
        assertEquals(0, storedTrades(portfolio));
    }

    @Test
    void aDateBeforeTheFirstPriceIsRejected() throws Exception {
        String isin = "IE00TRADE065";
        newInstrument(isin, "TRD6.DE", null);
        price("TRD6.DE", "2025-06-30", "110");
        long portfolio = newPortfolio();

        HttpResponse<String> response = send("POST", "/trades", trade(portfolio, isin, "2025-06-27", "buy", "1", "110", null));

        assertEquals(422, response.statusCode(), response.body());
        assertTrue(response.body().contains("FECHA_ANTERIOR_A_PRIMER_PRECIO"), response.body());
        assertEquals(0, storedTrades(portfolio));
    }

    @Test
    void theBackupListingCoversDatesBeforeTheReferenceStarts() throws Exception {
        String isin = "IE00TRADE073";
        newInstrument(isin, "TRD7.DE", "TRD7.MI");
        price("TRD7.DE", "2025-06-30", "110");
        price("TRD7.MI", "2025-01-02", "90");
        price("TRD7.MI", "2025-03-03", "95");
        long portfolio = newPortfolio();

        HttpResponse<String> response = send("POST", "/trades", trade(portfolio, isin, "2025-03-03", "buy", "1", "95", null));

        assertEquals(201, response.statusCode(), response.body());
        assertFalse(response.body().contains("FECHA_ANTERIOR_A_PRIMER_PRECIO"), response.body());
    }

    @Test
    void aWeekendDateWarnsThatThereWasNoQuote() throws Exception {
        String isin = "IE00TRADE081";
        newInstrument(isin, "TRD8.DE", null);
        price("TRD8.DE", "2025-07-04", "114");
        price("TRD8.DE", "2025-07-07", "115");   // el sábado 05 queda dentro del rango de precios
        long portfolio = newPortfolio();

        HttpResponse<String> response = send("POST", "/trades", trade(portfolio, isin, "2025-07-05", "buy", "1", "114", null));

        assertEquals(201, response.statusCode(), response.body());
        assertTrue(response.body().contains("FECHA_SIN_COTIZACION"), response.body());
    }

    @Test
    void anIdenticalTradeIsSavedWithADuplicateWarning() throws Exception {
        String isin = "IE00TRADE099";
        newInstrument(isin, "TRD9.DE", null);
        price("TRD9.DE", "2025-06-30", "110");
        long portfolio = newPortfolio();
        String body = trade(portfolio, isin, "2025-06-30", "buy", "5", "110", null);

        assertEquals(201, send("POST", "/trades", body).statusCode());
        HttpResponse<String> again = send("POST", "/trades", body);

        assertEquals(201, again.statusCode(), again.body());
        assertTrue(again.body().contains("OPERACION_DUPLICADA"), again.body());
        assertEquals(2, storedTrades(portfolio));
    }

    @Test
    void anUnknownInstrumentIsRejected() throws Exception {
        long portfolio = newPortfolio();

        HttpResponse<String> response = send("POST", "/trades", trade(portfolio, "IE00BF4RFH31", "2025-06-30", "buy", "1", "110", null));

        assertEquals(422, response.statusCode(), response.body());
        assertTrue(response.body().contains("ISIN_DESCONOCIDO"), response.body());
    }

    @Test
    void anUnknownPortfolioIsRejected() throws Exception {
        HttpResponse<String> response = send("POST", "/trades", trade(999_999_999L, "IE00BF4RFH31", "2025-06-30", "buy", "1", "110", null));

        assertEquals(422, response.statusCode(), response.body());
        assertTrue(response.body().contains("CARTERA_DESCONOCIDA"), response.body());
    }

    // ---- lectura ---------------------------------------------------------------------------------

    @Test
    void tradesAreListedNewestFirstAndCanBeReadOneByOne() throws Exception {
        String isin = "IE00TRADE107";
        newInstrument(isin, "TRD10.DE", null);
        price("TRD10.DE", "2025-06-30", "100");
        price("TRD10.DE", "2025-07-01", "100");
        long portfolio = newPortfolio();
        HttpResponse<String> first = send("POST", "/trades", trade(portfolio, isin, "2025-06-30", "buy", "1", "100", null));
        HttpResponse<String> second = send("POST", "/trades", trade(portfolio, isin, "2025-07-01", "buy", "2", "100", null));
        assertEquals(201, first.statusCode(), first.body());
        assertEquals(201, second.statusCode(), second.body());

        HttpResponse<String> list = send("GET", "/trades?portfolioId=" + portfolio, null);
        HttpResponse<String> one = send("GET", "/trades/" + idOf(first), null);
        HttpResponse<String> missing = send("GET", "/trades/999999999", null);

        assertEquals(200, list.statusCode(), list.body());
        assertTrue(list.body().indexOf("2025-07-01") < list.body().indexOf("2025-06-30"), list.body());
        assertEquals(200, one.statusCode(), one.body());
        assertTrue(one.body().contains("\"date\":\"2025-06-30\""), one.body());
        assertEquals(404, missing.statusCode());
    }
}
