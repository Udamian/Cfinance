package com.cfinance.backend.instrumentos;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.cfinance.backend.TestcontainersConfiguration;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpResponse;
import java.net.http.HttpResponse.BodyHandlers;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * La API de instrumentos contra un PostgreSQL real: comprueba también que el mapeo JPA cuadra con el
 * esquema de Flyway y que las restricciones de la base de datos son las que esperamos.
 *
 * <p>La base de datos se comparte entre las pruebas de la clase, así que cada una usa sus propios ISIN y
 * símbolos.
 */
@Import(TestcontainersConfiguration.class)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class InstrumentApiTest {

    @Value("${local.server.port}")
    private int port;

    @Autowired
    private JdbcTemplate jdbc;

    private final HttpClient client = HttpClient.newHttpClient();

    private HttpResponse<String> post(String json) throws Exception {
        return client.send(HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/instruments"))
                .header("Content-Type", "application/json")
                .POST(BodyPublishers.ofString(json))
                .build(), BodyHandlers.ofString());
    }

    private HttpResponse<String> get(String path) throws Exception {
        return client.send(HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path)).GET().build(),
                BodyHandlers.ofString());
    }

    private static String body(String isin, String name, String accumulating, String reference, String backup) {
        return """
                {"isin":"%s","name":"%s","accumulating":%s,"referenceSymbol":%s,"backupSymbol":%s}
                """.formatted(isin, name, accumulating,
                reference == null ? "null" : "\"" + reference + "\"",
                backup == null ? "null" : "\"" + backup + "\"");
    }

    private int count(String table, String isin) {
        return jdbc.queryForObject("select count(*) from " + table + " where isin = ?", Integer.class, isin);
    }

    private int countSymbol(String symbol) {
        return jdbc.queryForObject("select count(*) from cotizacion where simbolo = ?", Integer.class, symbol);
    }

    @Test
    void registersAnInstrumentWithItsReferenceAndBackupListings() throws Exception {
        HttpResponse<String> response = post(body("IE00BFMXXD54", "Vanguard S&P 500", "true", "VUAA.DE", "VUAA.MI"));

        assertEquals(201, response.statusCode(), response.body());
        assertEquals("/instruments/IE00BFMXXD54", response.headers().firstValue("Location").orElseThrow());
        assertTrue(response.body().contains("\"isin\":\"IE00BFMXXD54\""), response.body());

        List<Map<String, Object>> rows = jdbc.queryForList(
                "select rol, mercado, simbolo, divisa from cotizacion where isin = ? order by rol", "IE00BFMXXD54");
        assertEquals(2, rows.size());
        assertEquals(Map.of("rol", "referencia", "mercado", "XETRA", "simbolo", "VUAA.DE", "divisa", "EUR"), rows.get(0));
        assertEquals(Map.of("rol", "respaldo", "mercado", "MILAN", "simbolo", "VUAA.MI", "divisa", "EUR"), rows.get(1));
        assertEquals(Boolean.TRUE, jdbc.queryForObject(
                "select acumula from instrumento where isin = ?", Boolean.class, "IE00BFMXXD54"));
    }

    @Test
    void theRegisteredInstrumentCanBeReadBack() throws Exception {
        post(body("IE0006WW1TQ4", "Xtrackers MSCI World ex USA", "true", "EXUS.DE", null));

        HttpResponse<String> one = get("/instruments/IE0006WW1TQ4");
        HttpResponse<String> all = get("/instruments");

        assertEquals(200, one.statusCode(), one.body());
        assertTrue(one.body().contains("\"symbol\":\"EXUS.DE\""), one.body());
        assertEquals(200, all.statusCode());
        assertTrue(all.body().contains("IE0006WW1TQ4"), all.body());
    }

    @Test
    void anUnknownInstrumentIsNotFound() throws Exception {
        assertEquals(404, get("/instruments/IE00BF4RFH31").statusCode());
    }

    @Test
    void aDistributingEtfIsRejectedAndNothingIsStored() throws Exception {
        HttpResponse<String> response = post(body("IE00B4L5Y983", "iShares Core MSCI World", "false", "EUNL.DE", null));

        assertEquals(422, response.statusCode(), response.body());
        assertTrue(response.body().contains("DISTRIBUCION_RECHAZADA"), response.body());
        assertEquals(0, count("instrumento", "IE00B4L5Y983"));
        assertEquals(0, count("cotizacion", "IE00B4L5Y983"));
    }

    @Test
    void aWrongCheckDigitIsRejected() throws Exception {
        HttpResponse<String> response = post(body("IE00BSPLC299", "SPDR", "true", "ZPRV.DE", null));

        assertEquals(422, response.statusCode(), response.body());
        assertTrue(response.body().contains("ISIN_DIGITO_CONTROL"), response.body());
    }

    @Test
    void aMissingBodyFieldIsAValidationErrorNotAServerError() throws Exception {
        HttpResponse<String> response = post("{}");

        assertEquals(422, response.statusCode(), response.body());
        assertTrue(response.body().contains("ISIN_OBLIGATORIO"), response.body());
        assertTrue(response.body().contains("SIMBOLO_REFERENCIA_OBLIGATORIO"), response.body());
    }

    @Test
    void registeringTheSameIsinTwiceIsAConflict() throws Exception {
        assertEquals(201, post(body("IE00BSPLC298", "SPDR Europe Small Cap", "true", "ZPRX.DE", null)).statusCode());

        HttpResponse<String> again = post(body("IE00BSPLC298", "SPDR Europe Small Cap", "true", "ZPRY.DE", null));

        assertEquals(409, again.statusCode(), again.body());
        assertTrue(again.body().contains("ISIN_DUPLICADO"), again.body());
        assertEquals(0, countSymbol("ZPRY.DE"));
    }

    @Test
    void aSymbolAlreadyInUseIsAConflictAndTheInstrumentIsNotStored() throws Exception {
        assertEquals(201, post(body("IE00BSPLC413", "SPDR USA Small Cap Value", "true", "ZPRV.DE", null)).statusCode());

        HttpResponse<String> clash = post(body("IE00BF4RFH31", "iShares World Small Cap", "true", "ZPRV.DE", null));

        assertEquals(409, clash.statusCode(), clash.body());
        assertTrue(clash.body().contains("SIMBOLO_REFERENCIA_DUPLICADO"), clash.body());
        assertEquals(0, count("instrumento", "IE00BF4RFH31"));
    }

    @Test
    void malformedJsonIsABadRequest() throws Exception {
        assertEquals(400, post("{no es json").statusCode());
    }
}
