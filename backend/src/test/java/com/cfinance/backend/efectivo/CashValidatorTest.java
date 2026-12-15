package com.cfinance.backend.efectivo;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.cfinance.backend.validacion.ValidationIssue;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Reglas del formulario de efectivo. */
class CashValidatorTest {

    private static final LocalDate TODAY = LocalDate.parse("2025-06-30");

    private static CashRequest request(String name, String since, String balance, String tae) {
        return new CashRequest(1L, name, since == null ? null : LocalDate.parse(since),
                balance == null ? null : new BigDecimal(balance), tae == null ? null : new BigDecimal(tae));
    }

    private static List<String> codes(CashRequest request) {
        return CashValidator.validate(request, TODAY).errors().stream().map(ValidationIssue::code).toList();
    }

    @Test
    void aValidSegmentIsNormalised() {
        CashValidator.Result result = CashValidator.validate(request("  Cuenta  ", "2025-06-30", "1000.50", "0.03"), TODAY);

        assertTrue(result.errors().isEmpty());
        assertEquals("Cuenta", result.draft().name());
        assertEquals(LocalDate.parse("2025-06-30"), result.draft().since());
    }

    @Test
    void theTaeIsOptionalAndTheRangeIncludesBothEnds() {
        assertTrue(codes(request("C", "2025-01-01", "0", null)).isEmpty());
        assertTrue(codes(request("C", "2025-01-01", "0", "0")).isEmpty());
        assertTrue(codes(request("C", "2025-01-01", "0", "1")).isEmpty());
        assertEquals(List.of("TAE_FUERA_DE_RANGO"), codes(request("C", "2025-01-01", "0", "1.000001")));
        assertEquals(List.of("TAE_FORMATO"), codes(request("C", "2025-01-01", "0", "0.1234567")));
    }

    @Test
    void everyProblemIsReportedAtOnce() {
        assertEquals(List.of("NOMBRE_OBLIGATORIO", "FECHA_OBLIGATORIA", "SALDO_OBLIGATORIO"),
                codes(request(" ", null, null, null)));
        assertEquals(List.of("FECHA_FUTURA", "SALDO_NEGATIVO"), codes(request("C", "2025-07-01", "-1", null)));
    }

    @Test
    void theBalanceFitsNumeric18Comma2() {
        assertTrue(codes(request("C", "2025-01-01", "1234567890123456.78", null)).isEmpty());
        assertEquals(List.of("SALDO_FORMATO"), codes(request("C", "2025-01-01", "12345678901234567", null)));
        assertEquals(List.of("SALDO_FORMATO"), codes(request("C", "2025-01-01", "1.005", null)));
        assertTrue(codes(request("C", "2025-01-01", "1.500", null)).isEmpty());
    }

    @Test
    void theNameHasALimitInCharacters() {
        assertTrue(codes(request("x".repeat(100), "2025-01-01", "1", null)).isEmpty());
        assertEquals(List.of("NOMBRE_LARGO"), codes(request("x".repeat(101), "2025-01-01", "1", null)));
    }
}
