# Símbolos de Yahoo Finance verificados

Resultado del script `cfinance-check` (pendiente 2 del documento v2.0), ejecutado por Damián el 11 de diciembre de 2026 hacia las 16:34 hora de Madrid. Todos los símbolos devuelven la divisa en euros salvo los que no tienen datos.

| Símbolo | Primera fecha | Filas | Hueco máximo | Estado |
|---|---|---:|---:|---|
| VUAA.DE | 2024-12-30 | 495 | 6 d | Referencia de VUAA |
| VUAA.MI | 2019-05-14 | 1.928 | 6 d | Respaldo válido de VUAA (EUR) |
| EXUS.DE | 2024-03-11 | 700 | 6 d | Referencia de EXUS |
| EXUS.MI | 2024-05-13 | 655 | 6 d | No sirve de respaldo: empieza después que Xetra |
| IUSN.DE | 2018-04-26 | 2.192 | 6 d | Referencia de IUSN |
| IUSN.MI | — | 0 | — | Sin datos; no hace falta respaldo |
| EUNL.DE | 2009-09-25 | 4.372 | 6 d | Referencia de EUNL |
| EUNL.MI | — | 0 | — | Sin datos; no hace falta respaldo |
| SXR8.DE | 2010-05-19 | 4.210 | 6 d | Candidato |
| VWCE.DE | 2019-07-29 | 1.876 | 6 d | Candidato |
| IUSQ.DE | 2011-10-21 | 3.843 | 6 d | Candidato |
| XDWD.DE | 2014-08-15 | 3.128 | 6 d | Candidato |
| SXRV.DE | 2010-05-07 | 4.160 | **10 d** | Candidato; revisar el hueco de 10 días |
| IS3N.DE | 2014-06-11 | 3.176 | 6 d | Candidato |
| XMME.DE | 2017-06-21 | 2.409 | 6 d | Candidato |
| DBXD.DE | 2008-01-02 | 4.813 | 6 d | Candidato |
| ZPRV.DE | 2015-02-18 | 3.002 | 6 d | Candidato |
| ZPRX.DE | 2015-02-18 | 3.003 | 6 d | Candidato |

## Qué implica

- **Los cuatro ETF de Damián tienen listado de referencia válido en Xetra y en euros.** Solo VUAA necesita serie de respaldo (VUAA.MI, desde 2019-05-14). Con EXUS no hace falta: Milán empieza dos meses después que Xetra.
- **Contexto completo de EXUS:** con 12 meses de histórico previo, las compras de EXUS deben ser del 11 de marzo de 2025 o posteriores (confirma la restricción de la sección 15.3 del documento).
- **Catálogo:** 14 de los 15 activos previstos tienen histórico en euros. Falta el ETF de renta fija (la «plaza 15»).
- **Hueco de 10 días en SXRV.DE:** los demás símbolos no pasan de 6 días (festivos largos). Hay que comprobar si es un fallo de Yahoo antes de incluirlo en el catálogo.
- **Barra del día en curso:** la última fecha de todos los símbolos es 2026-12-11, y la comprobación se hizo con Xetra abierta (cierra a las 17:30). Esa barra es un precio intradía, no un cierre. El recolector descarta ahora las sesiones sin terminar (ADR 0004).

## Acumulación

El script no comprueba si un ETF acumula. Según [justETF](https://www.justetf.com/en/etf-profile.html?isin=IE00BSPLC298), ZPRX (IE00BSPLC298) es de acumulación, y según [justETF](https://www.justetf.com/en-at/etf-profile.html?isin=IE00BSPLC413) también lo es ZPRV (IE00BSPLC413). La acumulación de SXR8, VWCE, IUSQ, XDWD, SXRV, IS3N, XMME y DBXD sigue **sin verificar**: hay que confirmarla por ISIN antes de darlos de alta, porque el sistema rechaza los de distribución.
