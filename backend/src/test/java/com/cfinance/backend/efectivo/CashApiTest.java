package com.cfinance.backend.efectivo;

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
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

/** El efectivo por la API: alta, consulta, edición, borrado y reglas del formulario. */
@Import(TestcontainersConfiguration.class)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class CashApiTest {

    private static final Pattern ID = Pattern.compile("\"id\":(\\d+)");

    @Value("${local.server.port}")
    private int port;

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

    private static String body(long portfolio, String name, String since, String balance, String tae) {
        return "{\"portfolioId\":" + portfolio + ",\"name\":\"" + name + "\",\"since\":\"" + since
                + "\",\"balance\":" + balance + ",\"tae\":" + tae + "}";
    }

    @Test
    void aSegmentCanBeCreatedReadListedEditedAndDeleted() throws Exception {
        long portfolio = newPortfolio();
        HttpResponse<String> created = send("POST", "/cash", body(portfolio, "  Cuenta remunerada ", "2025-01-01", "1000", "0.03"));

        assertEquals(201, created.statusCode(), created.body());
        long id = idOf(created);
        assertTrue(created.body().contains("\"name\":\"Cuenta remunerada\""), created.body());
        assertNumbers(created.body(), "balance", "1000");
        assertNumbers(created.body(), "tae", "0.03");

        assertEquals(200, send("GET", "/cash/" + id, null).statusCode());
        HttpResponse<String> listed = send("GET", "/cash?portfolioId=" + portfolio, null);
        assertEquals(200, listed.statusCode(), listed.body());
        assertTrue(listed.body().contains("\"id\":" + id), listed.body());

        HttpResponse<String> edited = send("PUT", "/cash/" + id, body(portfolio, "Cuenta remunerada", "2025-01-01", "1500.50", "null"));
        assertEquals(200, edited.statusCode(), edited.body());
        assertNumbers(edited.body(), "balance", "1500.5");
        assertTrue(edited.body().contains("\"tae\":null"), edited.body());

        assertEquals(204, send("DELETE", "/cash/" + id, null).statusCode());
        assertEquals(404, send("GET", "/cash/" + id, null).statusCode());
        assertEquals(404, send("DELETE", "/cash/" + id, null).statusCode());
        assertEquals(404, send("PUT", "/cash/" + id, body(portfolio, "x", "2025-01-01", "1", "null")).statusCode());
    }

    @Test
    void twoSegmentsOfTheSameAccountCannotStartOnTheSameDay() throws Exception {
        long portfolio = newPortfolio();
        assertEquals(201, send("POST", "/cash", body(portfolio, "Cuenta", "2025-01-01", "1000", "null")).statusCode());

        HttpResponse<String> duplicate = send("POST", "/cash", body(portfolio, "Cuenta", "2025-01-01", "2000", "null"));
        assertEquals(409, duplicate.statusCode(), duplicate.body());
        assertTrue(duplicate.body().contains("TRAMO_DUPLICADO"), duplicate.body());

        // Otra fecha u otro nombre sí se admiten.
        assertEquals(201, send("POST", "/cash", body(portfolio, "Cuenta", "2025-02-01", "2000", "null")).statusCode());
        assertEquals(201, send("POST", "/cash", body(portfolio, "Hucha", "2025-01-01", "50", "null")).statusCode());
    }

    @Test
    void editingASegmentOntoAnotherOnesDateIsRejected() throws Exception {
        long portfolio = newPortfolio();
        send("POST", "/cash", body(portfolio, "Cuenta", "2025-01-01", "1000", "null"));
        long second = idOf(send("POST", "/cash", body(portfolio, "Cuenta", "2025-02-01", "2000", "null")));

        HttpResponse<String> clash = send("PUT", "/cash/" + second, body(portfolio, "Cuenta", "2025-01-01", "2000", "null"));

        assertEquals(409, clash.statusCode(), clash.body());
        assertTrue(clash.body().contains("TRAMO_DUPLICADO"), clash.body());
    }

    @Test
    void theFormIsValidated() throws Exception {
        long portfolio = newPortfolio();
        String tomorrow = LocalDate.now().plusDays(2).toString();
        String[][] cases = {
            {body(portfolio, "", "2025-01-01", "1", "null"), "NOMBRE_OBLIGATORIO"},
            {body(portfolio, "x".repeat(101), "2025-01-01", "1", "null"), "NOMBRE_LARGO"},
            {body(portfolio, "C", tomorrow, "1", "null"), "FECHA_FUTURA"},
            {"{\"portfolioId\":" + portfolio + ",\"name\":\"C\",\"balance\":1}", "FECHA_OBLIGATORIA"},
            {body(portfolio, "C", "2025-01-01", "-1", "null"), "SALDO_NEGATIVO"},
            {body(portfolio, "C", "2025-01-01", "1.234", "null"), "SALDO_FORMATO"},
            {"{\"portfolioId\":" + portfolio + ",\"name\":\"C\",\"since\":\"2025-01-01\"}", "SALDO_OBLIGATORIO"},
            {body(portfolio, "C", "2025-01-01", "1", "1.5"), "TAE_FUERA_DE_RANGO"},
            {body(portfolio, "C", "2025-01-01", "1", "-0.01"), "TAE_FUERA_DE_RANGO"},
            {body(portfolio, "C", "2025-01-01", "1", "0.0123456"), "TAE_FORMATO"},
            {body(999999, "C", "2025-01-01", "1", "null"), "CARTERA_DESCONOCIDA"},
            {"{\"name\":\"C\",\"since\":\"2025-01-01\",\"balance\":1}", "CARTERA_OBLIGATORIA"},
        };
        for (String[] c : cases) {
            HttpResponse<String> response = send("POST", "/cash", c[0]);

            assertEquals(422, response.statusCode(), c[1] + ": " + response.body());
            assertTrue(response.body().contains(c[1]), c[1] + " en " + response.body());
        }
    }

    @Test
    void aSegmentCannotBeMovedToAnotherPortfolio() throws Exception {
        long portfolio = newPortfolio();
        long other = newPortfolio();
        long id = idOf(send("POST", "/cash", body(portfolio, "Cuenta", "2025-01-01", "1000", "null")));

        HttpResponse<String> response = send("PUT", "/cash/" + id, body(other, "Cuenta", "2025-01-01", "1000", "null"));

        assertEquals(422, response.statusCode(), response.body());
        assertTrue(response.body().contains("CARTERA_NO_CAMBIABLE"), response.body());
    }

    @Test
    void listingAnUnknownPortfolioIsRejected() throws Exception {
        HttpResponse<String> response = send("GET", "/cash?portfolioId=999999", null);

        assertEquals(422, response.statusCode(), response.body());
    }
}
