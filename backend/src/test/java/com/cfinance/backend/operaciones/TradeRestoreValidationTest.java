package com.cfinance.backend.operaciones;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.cfinance.backend.analisis.PriceSeries;
import com.cfinance.backend.validacion.ValidationIssue;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** Las reglas que se aplican al restaurar una copia: las del formulario, sin comparar con los precios. */
class TradeRestoreValidationTest {

    private static final LocalDate TODAY = LocalDate.parse("2025-06-30");

    private static TradeContext context(boolean known, ExistingTrade... existing) {
        return new TradeContext(known, null, PriceSeries.of(Map.of()), List.of(existing), BigDecimal.ONE, 5, TODAY);
    }

    private static TradeRequest request(String date, String type, String quantity, String price) {
        return new TradeRequest(null, "IE00BFMXXD54", LocalDate.parse(date), type, new BigDecimal(quantity),
                new BigDecimal(price), null, null, null);
    }

    private static List<String> codes(TradeValidation validation) {
        return validation.errors().stream().map(ValidationIssue::code).toList();
    }

    @Test
    void anInstrumentWithoutPricesIsAcceptedWhenRestoring() {
        TradeRequest request = request("2025-01-10", "buy", "10", "100");

        assertEquals(List.of("SIN_PRECIOS"), codes(TradeValidator.validate(request, context(true))));
        assertTrue(TradeValidator.validateForRestore(request, context(true)).errors().isEmpty());
    }

    @Test
    void theFormRulesStillApply() {
        assertEquals(List.of("ISIN_DESCONOCIDO"), codes(TradeValidator.validateForRestore(request("2025-01-10", "buy", "10", "100"), context(false))));
        assertEquals(List.of("FECHA_FUTURA"), codes(TradeValidator.validateForRestore(request("2025-07-01", "buy", "10", "100"), context(true))));
        assertEquals(List.of("CANTIDAD_NO_POSITIVA"), codes(TradeValidator.validateForRestore(request("2025-01-10", "buy", "0", "100"), context(true))));
        assertEquals(List.of("TIPO_INVALIDO"), codes(TradeValidator.validateForRestore(request("2025-01-10", "swap", "1", "100"), context(true))));
    }

    @Test
    void aSaleAboveWhatWasBoughtIsStillRejected() {
        ExistingTrade bought = new ExistingTrade(null, LocalDate.parse("2025-01-10"), TradeType.BUY, new BigDecimal("10"), new BigDecimal("100"));

        assertTrue(TradeValidator.validateForRestore(request("2025-02-10", "sell", "10", "100"), context(true, bought)).errors().isEmpty());
        assertEquals(List.of("VENTA_SUPERA_LO_COMPRADO"),
                codes(TradeValidator.validateForRestore(request("2025-02-10", "sell", "11", "100"), context(true, bought))));
    }
}
