package com.cfinance.backend.instrumentos;

import java.util.regex.Pattern;

/** Comprobaciones de un ISIN (ISO 6166): formato y dígito de control. */
public final class Isin {

    /** El mismo formato que la restricción CHECK de la tabla {@code instrumento}. */
    private static final Pattern FORMAT = Pattern.compile("^[A-Z]{2}[A-Z0-9]{9}[0-9]$");

    private Isin() {
    }

    public static boolean hasValidFormat(String isin) {
        return isin != null && FORMAT.matcher(isin).matches();
    }

    /**
     * Dígito de control: las letras se sustituyen por sus números (A=10 … Z=35) y se aplica Luhn
     * sobre la cadena resultante. Detecta la mayoría de los errores de tecleo, pero no todos: por ejemplo,
     * ciertas letras intercambiadas pasan la comprobación. Es una ayuda, no una garantía de que el ISIN exista.
     */
    public static boolean hasValidCheckDigit(String isin) {
        if (!hasValidFormat(isin)) {
            return false;
        }
        StringBuilder digits = new StringBuilder();
        for (char c : isin.toCharArray()) {
            digits.append(Character.digit(c, 36));
        }
        int sum = 0;
        boolean doubleNext = false;
        for (int i = digits.length() - 1; i >= 0; i--) {
            int d = digits.charAt(i) - '0';
            if (doubleNext) {
                d *= 2;
                if (d > 9) {
                    d -= 9;
                }
            }
            sum += d;
            doubleNext = !doubleNext;
        }
        return sum % 10 == 0;
    }
}
