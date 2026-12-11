# 0003. Convenciones del esquema de base de datos

- **Estado:** aceptada
- **Fecha:** 11 de diciembre de 2026

## Contexto

La migración `V1__esquema_inicial.sql` implementa las 8 tablas de la sección 9 del documento v2.0. El documento deja abiertos algunos detalles de tipos y restricciones.

## Decisión

- **Dinero y cantidades:** `NUMERIC` (nunca coma flotante). Precios y cantidades con 6 decimales; saldos de efectivo con 2.
- **Rentabilidades, distancias y TAE:** fracciones, no porcentajes. `0,0345` es 3,45 %; `analisis.r12` y `activo_manual.tae` siguen esa convención, y la TAE está limitada a entre 0 y 1.
- **ISIN:** `VARCHAR(12)` con restricción de formato, para que Hibernate lo valide sin tipos especiales.
- **Solo euros:** `divisa` y `divisa_base` llevan una restricción que exige `EUR`.
- **Un listado de referencia y, como mucho, uno de respaldo por instrumento** (`UNIQUE (isin, rol)`); el símbolo de Yahoo es único.
- **Motivo:** hasta 2.000 caracteres, y si existe, `motivo_anotado_en` es obligatorio (la fecha de escritura es lo que permite avisar de un motivo escrito a posteriori).
- **Borrados en cascada** solo desde la operación hacia `lote` y `analisis`, y desde la cartera hacia sus operaciones y tramos de efectivo.
- Las validaciones que dependen de datos de otras tablas o del reloj (fecha futura, venta superior a lo comprado, fecha anterior al primer precio) se hacen en el backend, no con restricciones.

## Consecuencias

- Una prueba de contrato comprueba que las columnas que usa el recolector existen en el esquema (`collector/tests/test_esquema.py`).
- Los tipos de Java correspondientes son `BigDecimal`, `LocalDate` e `Instant`.
