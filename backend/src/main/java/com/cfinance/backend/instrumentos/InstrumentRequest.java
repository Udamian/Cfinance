package com.cfinance.backend.instrumentos;

import java.time.LocalDate;

/**
 * Datos del formulario de alta de un instrumento (documento v2.0, sección 13). Cualquier campo puede
 * llegar vacío: el validador lo convierte en un error en lugar de lanzar una excepción.
 *
 * @param accumulating {@code null} si no se indicó; se trata como no válido
 * @param launchDate fecha de lanzamiento del fondo, opcional
 * @param referenceSymbol símbolo de Yahoo del listado de referencia (Xetra, por ejemplo {@code VUAA.DE})
 * @param backupSymbol símbolo del listado de respaldo, opcional (Milán, por ejemplo {@code VUAA.MI})
 */
public record InstrumentRequest(
        String isin,
        String name,
        Boolean accumulating,
        LocalDate launchDate,
        String referenceSymbol,
        String backupSymbol) {
}
