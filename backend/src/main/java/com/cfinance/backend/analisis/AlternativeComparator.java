package com.cfinance.backend.analisis;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;

/**
 * Compara una compra con la misma cantidad de dinero invertida en otro ETF el mismo día (documento v2.0,
 * sección 11.4): con un capital C, el activo propio valdría C × P(d+h) / P(d) y la alternativa
 * C × P_alt(d+h) / P_alt(d). Todo cotiza en euros, así que no hay efecto de divisa.
 */
public final class AlternativeComparator {

    private AlternativeComparator() {
    }

    /**
     * @param capital dinero invertido, en euros
     * @param own plazos del activo comprado
     * @param alternative plazos de la alternativa, en el mismo orden y con los mismos meses
     */
    public static List<HorizonComparison> compare(BigDecimal capital, List<HorizonResult> own, List<HorizonResult> alternative) {
        if (own.size() != alternative.size()) {
            throw new IllegalArgumentException("Los plazos del activo y de la alternativa no coinciden");
        }
        List<HorizonComparison> result = new ArrayList<>();
        for (int i = 0; i < own.size(); i++) {
            HorizonResult a = own.get(i);
            HorizonResult b = alternative.get(i);
            if (a.months() != b.months()) {
                throw new IllegalArgumentException("Los plazos del activo y de la alternativa no coinciden");
            }
            if (!a.available() || !b.available()) {
                result.add(new HorizonComparison(a.months(), a.targetDate(), false, null, null, null, null, null, null));
                continue;
            }
            BigDecimal ownValue = value(capital, a.returnFraction());
            BigDecimal altValue = value(capital, b.returnFraction());
            result.add(new HorizonComparison(a.months(), a.targetDate(), true, a.returnFraction(), b.returnFraction(),
                    ownValue, altValue, altValue.subtract(ownValue),
                    b.returnFraction().subtract(a.returnFraction()).setScale(Fractions.SCALE, RoundingMode.HALF_EVEN)));
        }
        return List.copyOf(result);
    }

    private static BigDecimal value(BigDecimal capital, BigDecimal returnFraction) {
        return capital.multiply(BigDecimal.ONE.add(returnFraction)).setScale(6, RoundingMode.HALF_EVEN);
    }
}
