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
import java.sql.Timestamp;
import java.time.LocalDate;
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
 * Lotes FIFO persistidos, edición y borrado de operaciones, contra un PostgreSQL real. Cada prueba usa su
 * propia cartera y su propio ISIN ficticio ({@code IE00TRADE3x}, con dígito de control válido); la base de
 * datos se comparte con las demás pruebas de la API.
 */
@Import(TestcontainersConfiguration.class)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class LotsAndEditApiTest {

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

    private static long idOf(HttpResponse<String> response) {
        Matcher m = ID.matcher(response.body());
        assertTrue(m.find(), response.body());
        return Long.parseLong(m.group(1));
    }

    private long newPortfolio() throws Exception {
        HttpResponse<String> response = send("POST", "/carteras", "{\"name\":\"Lotes\",\"demo\":false}");
        assertEquals(201, response.statusCode(), response.body());
        return idOf(response);
    }

    /** Un instrumento con precio 100 los días 2025-06-30, 07-01 y 07-02. */
    private void instrument(String isin, String symbol) throws Exception {
        String json = "{\"isin\":\"" + isin + "\",\"name\":\"ETF\",\"accumulating\":true,\"referenceSymbol\":\"" + symbol + "\"}";
        assertEquals(201, send("POST", "/instruments", json).statusCode());
        for (String date : new String[] {"2025-06-30", "2025-07-01", "2025-07-02"}) {
            jdbc.update("insert into precio_diario (cotizacion_id, fecha, cierre, fuente) "
                            + "select id, ?, ?, 'yfinance' from cotizacion where simbolo = ?",
                    java.sql.Date.valueOf(LocalDate.parse(date)), new BigDecimal("100"), symbol);
        }
    }

    private static String body(long portfolio, String isin, String date, String type, String qty, String price, String motive) {
        return "{\"portfolioId\":" + portfolio + ",\"isin\":\"" + isin + "\",\"date\":\"" + date
                + "\",\"type\":\"" + type + "\",\"quantity\":" + qty + ",\"price\":" + price
                + ",\"motive\":" + (motive == null ? "null" : "\"" + motive + "\"") + "}";
    }

    private long create(long portfolio, String isin, String date, String type, String qty, String price) throws Exception {
        HttpResponse<String> response = send("POST", "/trades", body(portfolio, isin, date, type, qty, price, null));
        assertEquals(201, response.statusCode(), response.body());
        return idOf(response);
    }

    /** Cantidades pendientes de los lotes de una cartera, de la compra más antigua a la más reciente. */
    private List<BigDecimal> pending(long portfolio) {
        return jdbc.queryForList("select l.cantidad_pendiente from lote l join operacion o on o.id = l.operacion_compra_id "
                + "where o.cartera_id = ? order by o.fecha, o.id", BigDecimal.class, portfolio);
    }

    private static void assertQuantities(List<BigDecimal> actual, String... expected) {
        assertEquals(expected.length, actual.size(), actual.toString());
        for (int i = 0; i < expected.length; i++) {
            assertEquals(0, new BigDecimal(expected[i]).compareTo(actual.get(i)), "lote " + i + ": " + actual);
        }
    }

    private int stored(long id) {
        return jdbc.queryForObject("select count(*) from operacion where id = ?", Integer.class, id);
    }

    private Timestamp noted(long id) {
        return jdbc.queryForObject("select motivo_anotado_en from operacion where id = ?", Timestamp.class, id);
    }

    // ---- lotes -----------------------------------------------------------------------------------

    @Test
    void lotsFollowFifoAsTradesAreAdded() throws Exception {
        String isin = "IE00TRADE305";
        instrument(isin, "LOT1.DE");
        long portfolio = newPortfolio();

        create(portfolio, isin, "2025-06-30", "buy", "10", "100");
        create(portfolio, isin, "2025-07-01", "buy", "5", "100");
        assertQuantities(pending(portfolio), "10", "5");

        create(portfolio, isin, "2025-07-02", "sell", "12", "100");
        assertQuantities(pending(portfolio), "0", "3");     // 10 del primer lote y 2 del segundo
    }

    // ---- editar ----------------------------------------------------------------------------------

    @Test
    void editingAPurchaseBelowWhatWasSoldIsRejectedAndNothingChanges() throws Exception {
        String isin = "IE00TRADE313";
        instrument(isin, "LOT2.DE");
        long portfolio = newPortfolio();
        long purchase = create(portfolio, isin, "2025-06-30", "buy", "10", "100");
        create(portfolio, isin, "2025-07-01", "sell", "4", "100");

        HttpResponse<String> response = send("PUT", "/trades/" + purchase, body(portfolio, isin, "2025-06-30", "buy", "3", "100", null));

        assertEquals(422, response.statusCode(), response.body());
        assertTrue(response.body().contains("VENTA_SUPERA_LO_COMPRADO"), response.body());
        assertEquals(0, new BigDecimal("10").compareTo(jdbc.queryForObject(
                "select cantidad from operacion where id = ?", BigDecimal.class, purchase)));
        assertQuantities(pending(portfolio), "6");
    }

    @Test
    void editingAPurchaseRecalculatesTheLots() throws Exception {
        String isin = "IE00TRADE321";
        instrument(isin, "LOT3.DE");
        long portfolio = newPortfolio();
        long purchase = create(portfolio, isin, "2025-06-30", "buy", "10", "100");
        create(portfolio, isin, "2025-07-01", "sell", "4", "100");

        HttpResponse<String> response = send("PUT", "/trades/" + purchase, body(portfolio, isin, "2025-06-30", "buy", "7", "100", null));

        assertEquals(200, response.statusCode(), response.body());
        assertQuantities(pending(portfolio), "3");           // 7 comprados - 4 vendidos
        assertEquals(0, new BigDecimal("7").compareTo(jdbc.queryForObject(
                "select cantidad_inicial from lote where operacion_compra_id = ?", BigDecimal.class, purchase)));
    }

    @Test
    void theMotiveDateChangesOnlyWhenTheTextChanges() throws Exception {
        String isin = "IE00TRADE339";
        instrument(isin, "LOT4.DE");
        long portfolio = newPortfolio();
        long id = idOf(send("POST", "/trades", body(portfolio, isin, "2025-06-30", "buy", "1", "100", "primero")));
        Timestamp first = noted(id);

        Thread.sleep(20);
        assertEquals(200, send("PUT", "/trades/" + id, body(portfolio, isin, "2025-06-30", "buy", "2", "100", "primero")).statusCode());
        assertEquals(first, noted(id));                      // mismo texto: misma fecha

        Thread.sleep(20);
        assertEquals(200, send("PUT", "/trades/" + id, body(portfolio, isin, "2025-06-30", "buy", "2", "100", "segundo")).statusCode());
        assertTrue(noted(id).after(first));                  // texto nuevo: fecha nueva

        assertEquals(200, send("PUT", "/trades/" + id, body(portfolio, isin, "2025-06-30", "buy", "2", "100", null)).statusCode());
        assertEquals(Boolean.TRUE, jdbc.queryForObject(
                "select motivo is null and motivo_anotado_en is null from operacion where id = ?", Boolean.class, id));
    }

    @Test
    void anOperationCannotBeMovedToAnotherPortfolio() throws Exception {
        String isin = "IE00TRADE347";
        instrument(isin, "LOT5.DE");
        long portfolio = newPortfolio();
        long other = newPortfolio();
        long id = create(portfolio, isin, "2025-06-30", "buy", "1", "100");

        HttpResponse<String> response = send("PUT", "/trades/" + id, body(other, isin, "2025-06-30", "buy", "1", "100", null));

        assertEquals(422, response.statusCode(), response.body());
        assertTrue(response.body().contains("CARTERA_NO_CAMBIABLE"), response.body());
    }

    @Test
    void editingAnUnknownOperationIsNotFound() throws Exception {
        assertEquals(404, send("PUT", "/trades/999999999", body(1, "IE00BF4RFH31", "2025-06-30", "buy", "1", "100", null)).statusCode());
    }

    @Test
    void movingAPurchaseToAnotherInstrumentRecalculatesBothAndKeepsTheSalesCovered() throws Exception {
        String from = "IE00TRADE354";
        String to = "IE00TRADE362";
        instrument(from, "LOT6.DE");
        instrument(to, "LOT7.DE");
        long portfolio = newPortfolio();
        long purchase = create(portfolio, from, "2025-06-30", "buy", "10", "100");
        long freePurchase = create(portfolio, to, "2025-06-30", "buy", "2", "100");
        long sale = create(portfolio, from, "2025-07-01", "sell", "4", "100");

        // La compra de «from» sostiene una venta: no se puede sacar de ese instrumento.
        HttpResponse<String> blocked = send("PUT", "/trades/" + purchase, body(portfolio, to, "2025-06-30", "buy", "10", "100", null));
        assertEquals(422, blocked.statusCode(), blocked.body());
        assertTrue(blocked.body().contains("QUITAR_DEJA_VENTA_SIN_COBERTURA"), blocked.body());

        // La del segundo instrumento no sostiene nada: sí se puede mover.
        HttpResponse<String> moved = send("PUT", "/trades/" + freePurchase, body(portfolio, from, "2025-06-30", "buy", "2", "100", null));
        assertEquals(200, moved.statusCode(), moved.body());
        assertQuantities(pending(portfolio), "6", "2");      // from: 10 - 4 = 6 y 2 sin vender
        assertEquals(1, stored(sale));
    }

    // ---- borrar ----------------------------------------------------------------------------------

    @Test
    void aPurchaseASaleDependsOnCannotBeDeleted() throws Exception {
        String isin = "IE00TRADE370";
        instrument(isin, "LOT8.DE");
        long portfolio = newPortfolio();
        long purchase = create(portfolio, isin, "2025-06-30", "buy", "10", "100");
        create(portfolio, isin, "2025-07-01", "sell", "4", "100");

        HttpResponse<String> response = send("DELETE", "/trades/" + purchase, null);

        assertEquals(422, response.statusCode(), response.body());
        assertTrue(response.body().contains("QUITAR_DEJA_VENTA_SIN_COBERTURA"), response.body());
        assertEquals(1, stored(purchase));
    }

    @Test
    void deletingASaleGivesTheUnitsBackToTheLots() throws Exception {
        String isin = "IE00TRADE388";
        instrument(isin, "LOT9.DE");
        long portfolio = newPortfolio();
        create(portfolio, isin, "2025-06-30", "buy", "10", "100");
        long sale = create(portfolio, isin, "2025-07-01", "sell", "4", "100");
        assertQuantities(pending(portfolio), "6");

        assertEquals(204, send("DELETE", "/trades/" + sale, null).statusCode());

        assertQuantities(pending(portfolio), "10");
        assertEquals(404, send("GET", "/trades/" + sale, null).statusCode());
    }

    @Test
    void deletingAPurchaseNobodyNeedsRemovesItsLot() throws Exception {
        String isin = "IE00TRADE396";
        instrument(isin, "LOT10.DE");
        long portfolio = newPortfolio();
        create(portfolio, isin, "2025-06-30", "buy", "10", "100");
        long second = create(portfolio, isin, "2025-07-01", "buy", "5", "100");
        assertQuantities(pending(portfolio), "10", "5");

        assertEquals(204, send("DELETE", "/trades/" + second, null).statusCode());

        assertQuantities(pending(portfolio), "10");
    }

    @Test
    void deletingAnUnknownOperationIsNotFound() throws Exception {
        assertEquals(404, send("DELETE", "/trades/999999999", null).statusCode());
    }
}
