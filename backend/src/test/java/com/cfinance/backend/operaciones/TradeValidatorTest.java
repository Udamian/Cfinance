package com.cfinance.backend.operaciones;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.cfinance.backend.analisis.PriceSeries;
import com.cfinance.backend.validacion.ValidationIssue;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Casos de la sección 12 del documento v2.0. «Hoy» es el jueves 2025-07-10. */
class TradeValidatorTest {

    private static final String ISIN = "IE00BFMXXD54";
    private static final LocalDate TODAY = LocalDate.parse("2025-07-10");

    /** 2025-06-30 es lunes y 2025-07-05 es sábado. */
    private static final PriceSeries SERIES = prices(
            "2025-01-02=100", "2025-06-30=110", "2025-07-01=111", "2025-07-02=112", "2025-07-03=113",
            "2025-07-04=114", "2025-07-07=115", "2025-07-08=116", "2025-07-09=117");

    private static PriceSeries prices(String... entries) {
        java.util.Map<LocalDate, BigDecimal> map = new java.util.LinkedHashMap<>();
        for (String entry : entries) {
            String[] p = entry.split("=");
            map.put(LocalDate.parse(p[0]), new BigDecimal(p[1]));
        }
        return PriceSeries.of(map);
    }

    private static LocalDate d(String iso) {
        return LocalDate.parse(iso);
    }

    private static BigDecimal n(String value) {
        return new BigDecimal(value);
    }

    private static TradeContext context(ExistingTrade... existing) {
        return new TradeContext(true, null, SERIES, List.of(existing), n("3.00"), 5, TODAY);
    }

    private static TradeRequest buy(String date, String quantity, String price) {
        return new TradeRequest(1L, ISIN, d(date), "buy", n(quantity), n(price), null, null, null);
    }

    private static TradeRequest sell(String date, String quantity, String price) {
        return new TradeRequest(1L, ISIN, d(date), "sell", n(quantity), n(price), null, null, null);
    }

    private static ExistingTrade bought(long id, String date, String quantity, String price) {
        return new ExistingTrade(id, d(date), TradeType.BUY, n(quantity), n(price));
    }

    private static ExistingTrade sold(long id, String date, String quantity, String price) {
        return new ExistingTrade(id, d(date), TradeType.SELL, n(quantity), n(price));
    }

    private static List<String> errors(TradeValidation v) {
        return v.errors().stream().map(ValidationIssue::code).toList();
    }

    private static List<String> warnings(TradeValidation v) {
        return v.warnings().stream().map(ValidationIssue::code).toList();
    }

    // ---- caso feliz y campos --------------------------------------------------------------------

    @Test
    void aCleanPurchaseIsAcceptedWithoutWarnings() {
        TradeValidation v = TradeValidator.validate(buy("2025-06-30", "10", "110"), context());

        assertTrue(v.valid());
        assertTrue(v.warnings().isEmpty());
        assertEquals(new TradeDraft(ISIN, d("2025-06-30"), TradeType.BUY, n("10"), n("110"), null, null, null), v.draft());
    }

    @Test
    void theIsinIsTrimmedAndUppercasedAndTheTypeAcceptsBothLanguages() {
        TradeRequest request = new TradeRequest(1L, " ie00bfmxxd54 ", d("2025-06-30"), " COMPRA ", n("1"), n("110"), null, null, null);

        TradeValidation v = TradeValidator.validate(request, context());

        assertTrue(v.valid(), v.errors().toString());
        assertEquals(ISIN, v.draft().isin());
        assertEquals(TradeType.BUY, v.draft().type());
    }

    @Test
    void anUnknownInstrumentIsRejected() {
        TradeContext unknown = new TradeContext(false, null, PriceSeries.of(java.util.Map.of()), List.of(), n("3"), 5, TODAY);

        assertEquals(List.of("ISIN_DESCONOCIDO"), errors(TradeValidator.validate(buy("2025-06-30", "1", "110"), unknown)));
    }

    @Test
    void anEmptyFormIsReportedFieldByField() {
        TradeRequest empty = new TradeRequest(1L, null, null, null, null, null, null, null, null);

        assertEquals(
                List.of("ISIN_OBLIGATORIO", "FECHA_OBLIGATORIA", "TIPO_INVALIDO", "CANTIDAD_OBLIGATORIA", "PRECIO_OBLIGATORIA"),
                errors(TradeValidator.validate(empty, context())));
    }

    @Test
    void anUnknownTypeIsRejected() {
        TradeRequest request = new TradeRequest(1L, ISIN, d("2025-06-30"), "hold", n("1"), n("110"), null, null, null);

        assertEquals(List.of("TIPO_INVALIDO"), errors(TradeValidator.validate(request, context())));
    }

    @Test
    void theDateCannotBeInTheFutureButTodayIsFine() {
        assertEquals(List.of("FECHA_FUTURA"), errors(TradeValidator.validate(buy("2025-07-11", "1", "117"), context())));
        assertTrue(TradeValidator.validate(buy("2025-07-10", "1", "117"), context()).valid());
    }

    @Test
    void quantityAndPriceMustBePositive() {
        assertEquals(List.of("CANTIDAD_NO_POSITIVA"), errors(TradeValidator.validate(buy("2025-06-30", "0", "110"), context())));
        assertEquals(List.of("CANTIDAD_NO_POSITIVA"), errors(TradeValidator.validate(buy("2025-06-30", "-1", "110"), context())));
        assertEquals(List.of("PRECIO_NO_POSITIVA"), errors(TradeValidator.validate(buy("2025-06-30", "1", "0"), context())));
        assertEquals(List.of("PRECIO_NO_POSITIVA"), errors(TradeValidator.validate(buy("2025-06-30", "1", "-5"), context())));
    }

    @Test
    void commissionAndAmountAreOptionalButCheckedWhenGiven() {
        TradeRequest request = new TradeRequest(1L, ISIN, d("2025-06-30"), "buy", n("1"), n("110"), n("-0.01"), n("0"), null);
        TradeRequest zeroCommission = new TradeRequest(1L, ISIN, d("2025-06-30"), "buy", n("1"), n("110"), n("0"), n("110.5"), null);

        assertEquals(List.of("COMISION_NEGATIVA", "IMPORTE_NO_POSITIVO"), errors(TradeValidator.validate(request, context())));
        assertTrue(TradeValidator.validate(zeroCommission, context()).valid());
    }

    @Test
    void numbersMustFitTheColumnsOfTheDatabase() {
        assertTrue(TradeValidator.validate(buy("2025-06-30", "1.123456", "110"), context()).valid());
        assertTrue(TradeValidator.validate(buy("2025-06-30", "1.1234560000", "110"), context()).valid());
        assertEquals(List.of("CANTIDAD_FORMATO"), errors(TradeValidator.validate(buy("2025-06-30", "1.1234567", "110"), context())));
        assertEquals(List.of("CANTIDAD_FORMATO"), errors(TradeValidator.validate(buy("2025-06-30", "1000000000000", "110"), context())));
        assertTrue(TradeValidator.validate(buy("2025-06-30", "999999999999", "110"), context()).valid());
    }

    @Test
    void theMotiveIsLimitedToTwoThousandCharactersAndBlankMeansNone() {
        TradeRequest ok = new TradeRequest(1L, ISIN, d("2025-06-30"), "buy", n("1"), n("110"), null, null, "x".repeat(2000));
        TradeRequest tooLong = new TradeRequest(1L, ISIN, d("2025-06-30"), "buy", n("1"), n("110"), null, null, "x".repeat(2001));
        TradeRequest blank = new TradeRequest(1L, ISIN, d("2025-06-30"), "buy", n("1"), n("110"), null, null, "   ");
        // Un emoji son dos unidades de Java pero un carácter para PostgreSQL (char_length).
        TradeRequest emojis = new TradeRequest(1L, ISIN, d("2025-06-30"), "buy", n("1"), n("110"), null, null, "😀".repeat(2000));

        assertTrue(TradeValidator.validate(ok, context()).valid());
        assertEquals(List.of("MOTIVO_LARGO"), errors(TradeValidator.validate(tooLong, context())));
        assertNull(TradeValidator.validate(blank, context()).draft().motive());
        assertTrue(TradeValidator.validate(emojis, context()).valid());
    }

    // ---- fechas frente a los precios ------------------------------------------------------------

    @Test
    void aDateBeforeTheFirstPriceIsRejected() {
        assertEquals(List.of("FECHA_ANTERIOR_A_PRIMER_PRECIO"), errors(TradeValidator.validate(buy("2025-01-01", "1", "100"), context())));
        assertTrue(TradeValidator.validate(buy("2025-01-02", "1", "100"), context()).valid());
    }

    @Test
    void aDateBeforeTheLaunchIsRejectedWithTheLaunchError() {
        TradeContext launched = new TradeContext(true, d("2025-06-01"), SERIES, List.of(), n("3"), 5, TODAY);

        assertEquals(List.of("FECHA_ANTERIOR_AL_LANZAMIENTO"), errors(TradeValidator.validate(buy("2025-05-30", "1", "100"), launched)));
    }

    @Test
    void aDayWithoutQuoteWarnsAndComparesWithThePreviousClose() {
        // Sábado 2025-07-05: cierre del viernes, 114.
        TradeValidation v = TradeValidator.validate(buy("2025-07-05", "1", "114"), context());

        assertTrue(v.valid());
        assertEquals(List.of("FECHA_SIN_COTIZACION"), warnings(v));
        assertTrue(v.warnings().get(0).message().contains("2025-07-04"));
    }

    @Test
    void aPriceFarFromTheCloseWarnsOnlyBeyondTheThreshold() {
        // Cierre 110, umbral 3 %: 113,30 y 106,70 están justo en el 3 % (sin aviso).
        assertTrue(warnings(TradeValidator.validate(buy("2025-06-30", "1", "113.30"), context())).isEmpty());
        assertTrue(warnings(TradeValidator.validate(buy("2025-06-30", "1", "106.70"), context())).isEmpty());
        assertEquals(List.of("PRECIO_DISTINTO_DEL_CIERRE"), warnings(TradeValidator.validate(buy("2025-06-30", "1", "113.31"), context())));
        assertEquals(List.of("PRECIO_DISTINTO_DEL_CIERRE"), warnings(TradeValidator.validate(buy("2025-06-30", "1", "106.69"), context())));
    }

    @Test
    void aPriceWarningStillLetsTheTradeBeSaved() {
        TradeValidation v = TradeValidator.validate(buy("2025-06-30", "1", "55"), context());

        assertTrue(v.valid());
        assertEquals(List.of("PRECIO_DISTINTO_DEL_CIERRE"), warnings(v));
        assertEquals(n("55"), v.draft().price());
    }

    @Test
    void thePriceThresholdComesFromTheContext() {
        TradeContext strict = new TradeContext(true, null, SERIES, List.of(), n("0.5"), 5, TODAY);

        assertEquals(List.of("PRECIO_DISTINTO_DEL_CIERRE"), warnings(TradeValidator.validate(buy("2025-06-30", "1", "111"), strict)));
    }

    @Test
    void withoutPricesTheTradeIsRejected() {
        TradeContext noPrices = new TradeContext(true, null, PriceSeries.of(java.util.Map.of()), List.of(), n("3"), 5, TODAY);

        TradeValidation v = TradeValidator.validate(buy("2025-06-30", "1", "110"), noPrices);

        assertFalse(v.valid());
        assertEquals(List.of("SIN_PRECIOS"), errors(v));
    }

    @Test
    void aDateAfterTheLastDownloadedPriceHasNothingToCompare() {
        // Último precio 2025-07-09; la operación es de hoy, 2025-07-10.
        TradeValidation v = TradeValidator.validate(buy("2025-07-10", "1", "50"), context());

        assertTrue(v.valid());
        assertTrue(v.warnings().isEmpty());
    }

    @Test
    void staleDataWarnsWhenMoreCalendarDaysThanTheThresholdHavePassed() {
        // Último precio jueves 2025-07-09. Con umbral 5: hasta el 14 (5 días) no avisa; el 15 (6 días) sí.
        TradeContext fiveDays = new TradeContext(true, null, SERIES, List.of(), n("3"), 5, d("2025-07-14"));
        TradeContext sixDays = new TradeContext(true, null, SERIES, List.of(), n("3"), 5, d("2025-07-15"));

        assertTrue(warnings(TradeValidator.validate(buy("2025-06-30", "1", "110"), fiveDays)).isEmpty());
        assertEquals(List.of("DATO_ANTIGUO"), warnings(TradeValidator.validate(buy("2025-06-30", "1", "110"), sixDays)));
    }

    @Test
    void theStaleThresholdComesFromTheContextAndWeekendsCountLikeAnyDay() {
        // Del viernes 04 al lunes 07 hay 3 días naturales, aunque ninguno sea de mercado.
        PriceSeries friday = prices("2025-01-02=100", "2025-07-04=114");
        TradeContext strict = new TradeContext(true, null, friday, List.of(), n("3"), 2, d("2025-07-07"));
        TradeContext lenient = new TradeContext(true, null, friday, List.of(), n("3"), 3, d("2025-07-07"));

        assertEquals(List.of("DATO_ANTIGUO"), warnings(TradeValidator.validate(buy("2025-07-04", "1", "114"), strict)));
        assertTrue(warnings(TradeValidator.validate(buy("2025-07-04", "1", "114"), lenient)).isEmpty());
    }

    // ---- ventas ---------------------------------------------------------------------------------

    @Test
    void sellingExactlyWhatWasBoughtIsAccepted() {
        assertTrue(TradeValidator.validate(sell("2025-07-01", "10", "111"), context(bought(1, "2025-06-30", "10", "110"))).valid());
    }

    @Test
    void sellingMoreThanWasBoughtIsRejectedAndSaysHowMuchThereWas() {
        TradeValidation v = TradeValidator.validate(
                sell("2025-07-01", "10.000001", "111"), context(bought(1, "2025-06-30", "10", "110")));

        assertEquals(List.of("VENTA_SUPERA_LO_COMPRADO"), errors(v));
        assertTrue(v.errors().get(0).message().contains("solo tienes 10"), v.errors().get(0).message());
    }

    @Test
    void sellingBeforeTheFirstPurchaseIsRejected() {
        TradeValidation v = TradeValidator.validate(
                sell("2025-06-30", "1", "110"), context(bought(1, "2025-07-01", "10", "111")));

        assertEquals(List.of("VENTA_SUPERA_LO_COMPRADO"), errors(v));
        assertTrue(v.errors().get(0).message().contains("solo tienes 0"), v.errors().get(0).message());
    }

    @Test
    void thePurchaseAndTheSaleOfTheSameDayAreOrderedBuyFirst() {
        assertTrue(TradeValidator.validate(sell("2025-07-01", "10", "111"), context(bought(1, "2025-07-01", "10", "111"))).valid());
    }

    @Test
    void aSaleCannotLeaveALaterSaleUncovered() {
        // Compra 10 el 30/06 y venta de 10 el 08/07. Vender 5 el 02/07 dejaría sin cobertura la del 08/07.
        TradeValidation v = TradeValidator.validate(
                sell("2025-07-02", "5", "112"),
                context(bought(1, "2025-06-30", "10", "110"), sold(2, "2025-07-08", "10", "116")));

        assertEquals(List.of("VENTA_SUPERA_LO_COMPRADO"), errors(v));
        assertTrue(v.errors().get(0).message().contains("2025-07-08"), v.errors().get(0).message());
    }

    @Test
    void aPurchaseNeverFailsTheCoverageCheck() {
        assertTrue(TradeValidator.validate(buy("2025-06-30", "5", "110"), context(sold(1, "2025-07-01", "1", "111"))).errors().isEmpty());
    }

    @Test
    void editingAPurchaseCannotLeaveALaterSaleUncovered() {
        // Al editar la compra de 10 a 3, el resto de operaciones (la venta de 4) llega como «existentes».
        TradeValidation v = TradeValidator.validate(
                buy("2025-06-30", "3", "110"), context(sold(2, "2025-07-01", "4", "111")));

        assertEquals(List.of("VENTA_SUPERA_LO_COMPRADO"), errors(v));
        assertTrue(v.errors().get(0).message().contains("2025-07-01"), v.errors().get(0).message());
    }

    @Test
    void editingAPurchaseToAnEnoughQuantityIsAccepted() {
        assertTrue(TradeValidator.validate(
                buy("2025-06-30", "4", "110"), context(sold(2, "2025-07-01", "4", "111"))).valid());
    }

    @Test
    void movingAPurchaseAfterItsSaleIsRejected() {
        assertEquals(List.of("VENTA_SUPERA_LO_COMPRADO"), errors(TradeValidator.validate(
                buy("2025-07-02", "10", "112"), context(sold(2, "2025-07-01", "4", "111")))));
    }

    @Test
    void removingAPurchaseThatASaleDependsOnIsRejected() {
        var issue = TradeValidator.validateRemoval(List.of(sold(2, "2025-07-01", "4", "111")));

        assertEquals("QUITAR_DEJA_VENTA_SIN_COBERTURA", issue.orElseThrow().code());
        assertTrue(issue.get().message().contains("2025-07-01"));
    }

    @Test
    void removingASaleOrAnUnneededPurchaseIsFine() {
        assertTrue(TradeValidator.validateRemoval(List.of(bought(1, "2025-06-30", "10", "110"))).isEmpty());
        assertTrue(TradeValidator.validateRemoval(List.of(
                bought(1, "2025-06-30", "10", "110"), bought(3, "2025-06-30", "5", "110"),
                sold(2, "2025-07-01", "4", "111"))).isEmpty());
        assertTrue(TradeValidator.validateRemoval(List.of()).isEmpty());
    }

    // ---- duplicados -----------------------------------------------------------------------------

    @Test
    void anIdenticalTradeWarnsEvenIfTheNumbersAreWrittenDifferently() {
        TradeValidation v = TradeValidator.validate(
                buy("2025-07-01", "5", "111.000000"), context(bought(1, "2025-07-01", "5.0", "111")));

        assertTrue(v.valid());
        assertEquals(List.of("OPERACION_DUPLICADA"), warnings(v));
    }

    @Test
    void aSimilarTradeIsNotADuplicate() {
        ExistingTrade existing = bought(1, "2025-07-01", "5", "111");

        assertTrue(warnings(TradeValidator.validate(buy("2025-07-01", "6", "111"), context(existing))).isEmpty());
        assertTrue(warnings(TradeValidator.validate(buy("2025-07-01", "5", "111.5"), context(existing))).isEmpty());
        assertTrue(warnings(TradeValidator.validate(buy("2025-07-02", "5", "111"), context(existing))).isEmpty());
        assertTrue(warnings(TradeValidator.validate(sell("2025-07-01", "5", "111"), context(existing))).isEmpty());
    }

    // ---- general --------------------------------------------------------------------------------

    @Test
    void aRejectedTradeHasNoDraftButStillReportsWarnings() {
        TradeValidation v = TradeValidator.validate(buy("2025-07-05", "0", "114"), context());

        assertFalse(v.valid());
        assertNull(v.draft());
        assertEquals(List.of("FECHA_SIN_COTIZACION"), warnings(v));
    }

    @Test
    void everyProblemOfABadFormIsReportedAtOnce() {
        TradeRequest request = new TradeRequest(1L, ISIN, d("2025-07-11"), "x", n("0"), n("-1"), n("-1"), n("0"), "x".repeat(2001));

        List<String> codes = new ArrayList<>(errors(TradeValidator.validate(request, context())));

        assertEquals(List.of("FECHA_FUTURA", "TIPO_INVALIDO", "CANTIDAD_NO_POSITIVA", "PRECIO_NO_POSITIVA",
                "COMISION_NEGATIVA", "IMPORTE_NO_POSITIVO", "MOTIVO_LARGO"), codes);
    }
}
