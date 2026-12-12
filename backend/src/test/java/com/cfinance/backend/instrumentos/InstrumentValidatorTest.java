package com.cfinance.backend.instrumentos;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.cfinance.backend.validacion.ValidationIssue;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

class InstrumentValidatorTest {

    private static final LocalDate TODAY = LocalDate.parse("2026-12-12");

    private static InstrumentRequest vuaa() {
        return new InstrumentRequest("IE00BFMXXD54", "Vanguard S&P 500 UCITS ETF USD Accumulation", true,
                LocalDate.parse("2019-05-14"), "VUAA.DE", "VUAA.MI");
    }

    private static List<String> codes(InstrumentValidation validation) {
        return validation.errors().stream().map(ValidationIssue::code).toList();
    }

    @Test
    void aCompleteInstrumentIsAccepted() {
        InstrumentValidation result = InstrumentValidator.validate(vuaa(), TODAY);

        assertTrue(result.valid());
        InstrumentDraft draft = result.draft();
        assertEquals("IE00BFMXXD54", draft.isin());
        assertEquals(new InstrumentDraft.Listing(Market.XETRA, "VUAA.DE"), draft.reference());
        assertEquals(new InstrumentDraft.Listing(Market.MILAN, "VUAA.MI"), draft.backup().orElseThrow());
        assertEquals(LocalDate.parse("2019-05-14"), draft.launchDate());
    }

    @Test
    void theBackupAndTheLaunchDateAreOptional() {
        InstrumentRequest request = new InstrumentRequest(
                "IE0006WW1TQ4", "Xtrackers MSCI World ex USA", true, null, "EXUS.DE", null);

        InstrumentValidation result = InstrumentValidator.validate(request, TODAY);

        assertTrue(result.valid());
        assertTrue(result.draft().backup().isEmpty());
        assertNull(result.draft().launchDate());
    }

    @Test
    void inputIsTrimmedAndUppercased() {
        InstrumentRequest request = new InstrumentRequest(
                "  ie00bfmxxd54 ", "  Vanguard S&P 500  ", true, null, " vuaa.de ", " vuaa.mi");

        InstrumentValidation result = InstrumentValidator.validate(request, TODAY);

        assertTrue(result.valid());
        assertEquals("IE00BFMXXD54", result.draft().isin());
        assertEquals("Vanguard S&P 500", result.draft().name());
        assertEquals("VUAA.DE", result.draft().reference().symbol());
        assertEquals("VUAA.MI", result.draft().backup().orElseThrow().symbol());
    }

    @Test
    void aDistributingEtfIsRejected() {
        InstrumentRequest request = new InstrumentRequest(
                "IE00BFMXXD54", "Algún ETF", false, null, "VUAA.DE", null);

        assertEquals(List.of("DISTRIBUCION_RECHAZADA"), codes(InstrumentValidator.validate(request, TODAY)));
    }

    @Test
    void notSayingWhetherItAccumulatesIsAlsoRejected() {
        InstrumentRequest request = new InstrumentRequest(
                "IE00BFMXXD54", "Algún ETF", null, null, "VUAA.DE", null);

        assertEquals(List.of("DISTRIBUCION_RECHAZADA"), codes(InstrumentValidator.validate(request, TODAY)));
    }

    @Test
    void isinProblemsAreReportedOneAtATime() {
        assertEquals(List.of("ISIN_OBLIGATORIO"), codes(withIsin(null)));
        assertEquals(List.of("ISIN_OBLIGATORIO"), codes(withIsin("   ")));
        assertEquals(List.of("ISIN_FORMATO"), codes(withIsin("IE00BFMXXD5")));
        assertEquals(List.of("ISIN_DIGITO_CONTROL"), codes(withIsin("IE00BFMXXD55")));
    }

    private static InstrumentValidation withIsin(String isin) {
        InstrumentRequest v = vuaa();
        return InstrumentValidator.validate(new InstrumentRequest(
                isin, v.name(), v.accumulating(), v.launchDate(), v.referenceSymbol(), v.backupSymbol()), TODAY);
    }

    @Test
    void theNameIsRequiredAndLimited() {
        InstrumentRequest v = vuaa();
        InstrumentRequest blank = new InstrumentRequest(
                v.isin(), "  ", true, null, v.referenceSymbol(), null);
        InstrumentRequest tooLong = new InstrumentRequest(
                v.isin(), "x".repeat(InstrumentValidator.MAX_NAME_LENGTH + 1), true, null, v.referenceSymbol(), null);
        InstrumentRequest longest = new InstrumentRequest(
                v.isin(), "x".repeat(InstrumentValidator.MAX_NAME_LENGTH), true, null, v.referenceSymbol(), null);

        assertEquals(List.of("NOMBRE_OBLIGATORIO"), codes(InstrumentValidator.validate(blank, TODAY)));
        assertEquals(List.of("NOMBRE_LARGO"), codes(InstrumentValidator.validate(tooLong, TODAY)));
        assertTrue(InstrumentValidator.validate(longest, TODAY).valid());
    }

    @Test
    void theLaunchDateCannotBeInTheFuture() {
        InstrumentRequest v = vuaa();
        InstrumentRequest tomorrow = new InstrumentRequest(
                v.isin(), v.name(), true, TODAY.plusDays(1), "VUAA.DE", null);
        InstrumentRequest today = new InstrumentRequest(
                v.isin(), v.name(), true, TODAY, "VUAA.DE", null);

        assertEquals(List.of("LANZAMIENTO_FUTURO"), codes(InstrumentValidator.validate(tomorrow, TODAY)));
        assertTrue(InstrumentValidator.validate(today, TODAY).valid());
    }

    @Test
    void theReferenceMustBeXetra() {
        assertEquals(List.of("SIMBOLO_REFERENCIA_OBLIGATORIO"), codes(withSymbols(null, null)));
        assertEquals(List.of("SIMBOLO_REFERENCIA_FORMATO"), codes(withSymbols("VUAA", null)));
        assertEquals(List.of("SIMBOLO_REFERENCIA_FORMATO"), codes(withSymbols("VUAA.L", null)));   // Londres: USD
        assertEquals(List.of("SIMBOLO_REFERENCIA_FORMATO"), codes(withSymbols("VUAA.DE.DE", null)));
        assertEquals(List.of("SIMBOLO_REFERENCIA_MERCADO"), codes(withSymbols("VUAA.MI", null)));
    }

    @Test
    void theBackupMustBeMilan() {
        assertEquals(List.of("SIMBOLO_RESPALDO_FORMATO"), codes(withSymbols("VUAA.DE", "VUAA.L")));
        assertEquals(List.of("SIMBOLO_RESPALDO_MERCADO"), codes(withSymbols("VUAA.DE", "VUAA.DE")));
    }

    @Test
    void symbolsWithDigitsAndHyphensAreAccepted() {
        assertTrue(withSymbols("C50.DE", null).valid());
        assertTrue(withSymbols("0A0B.DE", "SX5E-X.MI").valid());
    }

    private static InstrumentValidation withSymbols(String reference, String backup) {
        InstrumentRequest v = vuaa();
        return InstrumentValidator.validate(new InstrumentRequest(
                v.isin(), v.name(), true, v.launchDate(), reference, backup), TODAY);
    }

    @Test
    void everyProblemIsReportedAtOnce() {
        InstrumentRequest request = new InstrumentRequest("XX", "", false, TODAY.plusDays(3), "A.L", "B.L");

        List<String> codes = codes(InstrumentValidator.validate(request, TODAY));

        assertEquals(List.of("ISIN_FORMATO", "NOMBRE_OBLIGATORIO", "DISTRIBUCION_RECHAZADA", "LANZAMIENTO_FUTURO",
                "SIMBOLO_REFERENCIA_FORMATO", "SIMBOLO_RESPALDO_FORMATO"), codes);
    }

    @Test
    void anInvalidRequestHasNoDraft() {
        InstrumentValidation result = withIsin("IE00BFMXXD55");

        assertFalse(result.valid());
        assertNull(result.draft());
    }
}
