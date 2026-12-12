package com.cfinance.backend.analisis;

/** Aviso que acompaña a un análisis; se guarda en {@code analisis.notas}. */
public record AnalysisNote(Code code, String detail) {

    public enum Code {
        /** Un día sin cotización: se usó el cierre anterior. */
        CIERRE_ANTERIOR_USADO,
        /** El análisis usa datos del listado de respaldo, con el empalme en la fecha indicada. */
        SERIE_RESPALDO,
        /** Contexto de entrada calculado con menos de 12 meses de histórico. */
        CONTEXTO_PARCIAL,
        /** Menos de 3 meses de histórico: no se calculó el contexto. */
        CONTEXTO_OMITIDO
    }
}
