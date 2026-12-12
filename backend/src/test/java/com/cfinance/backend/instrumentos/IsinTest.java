package com.cfinance.backend.instrumentos;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class IsinTest {

    @Test
    void theCatalogIsinsHaveAValidCheckDigit() {
        for (String isin : new String[] {
            "IE00BFMXXD54", "IE0006WW1TQ4", "IE00BF4RFH31", "IE00B4L5Y983", "IE00BSPLC298", "IE00BSPLC413"}) {
            assertTrue(Isin.hasValidCheckDigit(isin), isin);
        }
    }

    @Test
    void wellKnownIsinsOutsideTheCatalogAlsoPass() {
        assertTrue(Isin.hasValidCheckDigit("US0378331005"));
        assertTrue(Isin.hasValidCheckDigit("DE000BAY0017"));
    }

    @Test
    void changingTheCheckDigitOrALetterBreaksTheCheckDigit() {
        assertFalse(Isin.hasValidCheckDigit("IE00BFMXXD55"));   // cifra de control cambiada
        assertFalse(Isin.hasValidCheckDigit("IE00BFMXXE54"));   // una letra cambiada
    }

    @Test
    void theCheckDigitIsAHelpNotAGuarantee() {
        // Limitación conocida de Luhn sobre letras convertidas a cifras: este intercambio pasa.
        assertTrue(Isin.hasValidCheckDigit("IE00BMFXXD54"));
    }

    @Test
    void formatMatchesTheDatabaseConstraint() {
        assertTrue(Isin.hasValidFormat("IE00BFMXXD54"));
        assertFalse(Isin.hasValidFormat(null));
        assertFalse(Isin.hasValidFormat(""));
        assertFalse(Isin.hasValidFormat("ie00bfmxxd54"));       // en minúsculas no
        assertFalse(Isin.hasValidFormat("IE00BFMXXD5"));        // 11 caracteres
        assertFalse(Isin.hasValidFormat("IE00BFMXXD54X"));      // 13 caracteres
        assertFalse(Isin.hasValidFormat("1E00BFMXXD54"));       // país con cifra
        assertFalse(Isin.hasValidFormat("IE00BFMXXD5A"));       // control no numérico
    }

    @Test
    void invalidFormatNeverPassesTheCheckDigit() {
        assertFalse(Isin.hasValidCheckDigit(null));
        assertFalse(Isin.hasValidCheckDigit("IE00BFMXXD5"));
    }
}
