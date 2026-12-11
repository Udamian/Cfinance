# 0004. El recolector solo guarda sesiones completas

- **Estado:** aceptada
- **Fecha:** 11 de diciembre de 2026

## Contexto

Al ejecutar `cfinance-check` el 11 de diciembre de 2026 a las 16:34 (hora de Madrid), todos los símbolos devolvieron esa misma fecha como última. Xetra cierra a las 17:30, así que esa barra era un precio intradía, no un cierre.

## Decisión

El recolector descarta toda barra posterior al último cierre completo del mercado de la cotización: la hora de cierre más 30 minutos de margen (Xetra 17:30, Milán 17:35; zonas horarias de cada bolsa). El criterio vive en `collector/src/cfinance_collector/sessions.py`.

## Consecuencias

- Un precio intradía nunca llega a `precio_diario`, ni siquiera de forma temporal, de modo que los análisis no cambian al día siguiente.
- La «fecha de valoración» (sección 10 del documento) no puede ser la del día en curso hasta pasado el margen.
- Los festivos de cada bolsa no se modelan: una sesión que no existió simplemente no aparece en la descarga.
