package com.cfinance.backend.operaciones;

import java.util.List;
import java.util.Optional;

/**
 * Qué alternativa se usa por defecto en el comparador (documento v2.0, sección 11.4): la de los ajustes de la
 * cartera; si coincide con el propio activo de la compra, la siguiente del catálogo; y si no hay ajuste (o ya
 * no está en el catálogo), la primera del catálogo que no sea el propio activo.
 */
final class AlternativeChoice {

    private AlternativeChoice() {
    }

    /**
     * @param own ISIN del activo comprado
     * @param defaultIsin alternativa de los ajustes; puede ser {@code null}
     * @param catalog ISIN del catálogo, en el orden en que se recorren
     * @return la alternativa, o vacío si el catálogo no tiene ningún otro instrumento
     */
    static Optional<String> defaultFor(String own, String defaultIsin, List<String> catalog) {
        int start = defaultIsin == null ? -1 : catalog.indexOf(defaultIsin);
        if (start >= 0 && !catalog.get(start).equals(own)) {
            return Optional.of(catalog.get(start));
        }
        // «La siguiente»: a partir de la alternativa de los ajustes y dando la vuelta al final.
        for (int step = 1; step <= catalog.size(); step++) {
            String candidate = catalog.get(Math.floorMod(start + step, catalog.size()));
            if (!candidate.equals(own)) {
                return Optional.of(candidate);
            }
        }
        return Optional.empty();
    }
}
