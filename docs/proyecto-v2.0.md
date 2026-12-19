# CFinance: documento del proyecto

Versión 2.0 · diseño funcional cerrado (los pendientes están en la sección 20) · 7 de diciembre de 2026 · Damián Cambeiro

Sustituye al «Informe de traspaso: Revisor de decisiones de inversión» del 6 de diciembre de 2026. Nombre de trabajo anterior: «Revisor de decisiones».

## 0. Cómo usar este documento

Adjúntalo o pégalo al empezar una conversación nueva y escribe, por ejemplo: «Continuamos CFinance desde la etapa 1 (diseño visual). Lee el documento y propón la dirección estética y los wireframes». Contiene decisiones cerradas, datos comprobados y pendientes.

Convenciones:

- **Decidido** significa cerrado en conversación con Damián. No se reabre sin motivo.
- **Provisional** es un valor propuesto que se puede cambiar (umbrales, nombres).
- **No verificado** no debe darse por cierto hasta comprobarlo.
- Hasta que Damián lo indique, no se escribe código: este documento es solo diseño.

## 1. Resumen

CFinance convierte las operaciones de un bróker (MyInvestor) en un histórico verificable y revisa cada compra: qué se sabía ese día y qué ocurrió después.

La aplicación completa funciona solo en local (Spring Boot, PostgreSQL y un recolector de precios en Python). La demo pública es una página estática en GitHub Pages que lee ficheros JSON precalculados de una cartera ficticia con precios reales de Yahoo Finance.

Primera línea prevista del README, en español e inglés: «CFinance revisa cada compra de tu cartera con lo que se sabía ese día y lo que ocurrió después; no es otro rastreador de carteras» y «CFinance reviews every purchase in your portfolio with what was known that day and what happened afterwards; it is not another portfolio tracker».

Por qué no es otro rastreador de carteras: herramientas como [Ghostfolio](https://github.com/ghostfolio/ghostfolio) ya consolidan carteras; el foco aquí es revisar cada decisión sin mirar el futuro.

## 2. Perfil, objetivo y restricciones

- Damián Cambeiro, desarrollador junior. Estudios: DAM y especialización en Big Data e IA. Prácticas: Python y Odoo, APIs REST, n8n y una solución RAG.
- Busca empleo en backend y datos con Python y Java/Spring Boot. Quiere añadir Java al portfolio.
- Portfolio publicado en Udamian.github.io: un buscador ficticio llamado «Cambeiro», con una página por proyecto. Proyectos actuales: RelocationDevs (Streamlit, datos reales, demo viva) y YTM Sync (app de Spicetify en TypeScript con ayudante en Python; demo en vídeo).
- Restricciones: infraestructura 100 % gratuita; demo real o, si no es viable, repositorio que arranque con `docker compose up` más Swagger; la demo pública no puede usar datos personales.
- Formato preferido para presentar ideas: título, base, ejemplo concreto y dos habilidades que destacan.

## 3. Cómo se llegó a este proyecto

De unas 30 ideas sobre backend, datos, IA y automatización, un concurso con métricas ponderadas (valor empresarial 30 %, viabilidad 25 %, impacto en el reclutador 20 %, motivación 15 %, originalidad 10 %) dio este resultado: Revisor de inversiones 7,95; Cultivos con sensores IoT 7,10; API de RelocationDevs en Java 6,98. Ganador provisional: este proyecto (el concurso no se cerró formalmente). Quedaron eliminados Detective de la luz, Salud del coche (decisión de Damián) y Lonja en directo.

Reserva: Cultivos con sensores IoT, que Damián haría con sensores reales; faltan datos (sensores, presupuesto, conexión en la finca). Se decide más adelante si pasa a ser el segundo proyecto.

## 4. Decisiones cerradas

| Tema | Decisión |
|---|---|
| Ejecución | La aplicación completa funciona solo en local. No hay backend ni base de datos alojados. |
| Demo | Página estática en GitHub Pages que lee JSON precalculados. Precios reales de Yahoo, cartera ficticia rotulada, fecha de corte siempre visible. Se actualiza a mano desde local una vez al mes, con series diarias. |
| Entrada de datos | Solo formulario manual. No hay importación de Excel ni CSV de operaciones (MyInvestor no ofrece exportación a Damián). |
| Funciones añadidas | Motivo o anotación en cada operación, revisión de ventas, timing frente a azar en cada compra, y calidad visible (Swagger estático y README en español e inglés). |
| Idioma | Interfaz en español. README en español e inglés. |
| Corrección de datos | Las operaciones se pueden editar y borrar; los lotes y análisis afectados se recalculan. |
| Copia de seguridad | Exportación e importación en JSON de tu propia cartera (operaciones, efectivo y ajustes). No es una importación del bróker. |
| Orden de trabajo | Por etapas (sección 19): primero el diseño visual y después la construcción. Se hará el proyecto completo. |
| Usuarios | Sin login, sin cuentas y sin registro con Google. |
| Alcance | Sin versión 2: se mantienen todas las funciones del boceto, ordenadas por dependencias. |
| Instrumentos | Solo ETF de acumulación. Un ETF de distribución se rechaza al dar de alta el instrumento. Las acciones quedan descartadas (NVDA sale del proyecto). |
| Bolsa | Xetra (Alemania) como listado de referencia, siempre en euros. |
| Divisa | Todo en euros. No hay conversión de divisas: se elimina el BCE y la tabla `tipo_cambio`. |
| Importe | `importe_eur` (importe pagado en euros, con comisión) es opcional en cada operación. |
| Serie de respaldo | Si el listado de referencia no tiene histórico antiguo (caso de VUAA.DE), se usa antes de esa fecha una serie de otra bolsa en euros (Milán), marcada como respaldo. |
| Front | React con TypeScript. Catálogo de la demo: unos 15 activos. |
| Nombre | CFinance (de trabajo). |
| Fuente de precios | yfinance (Yahoo Finance) ejecutado solo en local. |

## 5. Alcance

### 5.1 Incluido

Las siete pantallas del boceto, con todas sus funciones (sección 14): Home, Registro de operación, Análisis, Comparador, Escenarios, Efectivo y Ajustes. Además: motivo o anotación en cada operación, revisión de las ventas, medida de timing frente a azar en cada compra, copia de seguridad en JSON, Swagger estático junto a la demo y README en español e inglés.

### 5.2 Fuera de alcance

- Acciones y cualquier activo que no sea un ETF de acumulación.
- ETF de distribución y dividendos: se rechazan al dar de alta el instrumento.
- Varios brókeres, impuestos y declaración de la renta.
- Recomendaciones de compra o venta y predicciones de cualquier tipo.
- Precios en tiempo real.
- Usuarios, login, backend alojado y PDF.
- Importación de ficheros del bróker.
- Conversión de divisas y bolsas que no coticen en euros.

## 6. Arquitectura

### 6.1 Dos modos con el mismo front y el mismo modelo de datos

**Modo local (el real).** El front React llama a la API REST de Spring Boot, que lee y escribe en PostgreSQL. Un recolector en Python con yfinance descarga los precios y los guarda en la base; al arrancar se pone al día con los días que falten. Tus datos reales nunca salen de tu máquina.

**Modo demo (público).** Un comando de exportación genera ficheros JSON de una cartera marcada como demo, con el mismo formato que devuelve la API. El front, compilado en modo demo, lee esos ficheros en vez de llamar a la API. Se publica en GitHub Pages.

```mermaid
flowchart LR
  Y[Yahoo Finance] --> R[Recolector Python]
  R --> DB[(PostgreSQL local)]
  F[Front React modo local] --> A[API Spring Boot]
  A --> DB
  DB --> E[Exportador]
  E -->|solo cartera demo| J[JSON precalculado]
  J --> D[Front React modo demo en GitHub Pages]
```

### 6.2 Patrón de dos implementaciones

- **`FuenteDatos` (front):** interfaz con dos implementaciones, REST para local y JSON estático para la demo. El resto de la aplicación no sabe de dónde vienen los datos. Los JSON de la demo reproducen el formato de las respuestas de la API.
- **`ProveedorPrecios` (backend):** interfaz que lee precios. Implementaciones: PostgreSQL (rellenada por el recolector) y, como plan B, importación manual de CSV de precios (solo precios, nunca operaciones). Operaciones principales: cierre en o antes de una fecha, y serie entre dos fechas. «Cierre en o antes» implementa la regla de «si ese día no cotizó, se usa el cierre anterior».

### 6.3 Estructura prevista del repositorio

- `backend/`: Spring Boot, migraciones Flyway, pruebas.
- `collector/`: recolector de precios en Python.
- `frontend/`: React con TypeScript y Vite.
- `docs/`: este documento, decisiones y capturas.
- `docker-compose.yml`: PostgreSQL, backend y recolector.

Los datos de Yahoo no se guardan en la rama principal.

## 7. Fuentes de datos

### 7.1 Decisión

yfinance como fuente principal de precios diarios, ejecutado solo en local, con una interfaz `ProveedorPrecios` que permite cambiar de fuente sin tocar el análisis.

### 7.2 Resultados de la prueba (script de yfinance, datos hasta el 04/12/2026)

| Símbolo | Primera fecha | Filas | Divisa |
|---|---|---|---|
| VUAA.DE | 2024-12-30 | 490 | EUR |
| VUAA.L | 2019-05-14 | 1912 | USD |
| VUAA.MI | 2019-05-14 | 1923 | EUR |
| EXUS.DE | 2024-03-11 | 695 | EUR |
| EXUS.L | 2024-03-06 | 697 | USD |
| EXUS.MI | 2024-05-13 | 650 | EUR |
| WSML.L | 2018-03-27 | 2197 | USD |
| NVDA | 1999-01-22 | 7011 | USD |

Lecturas: el número de filas es coherente con unas 250 sesiones al año, sin huecos grandes. Los listados `.L` cotizan en USD y los `.DE` y `.MI` en EUR. VUAA.DE solo tiene histórico desde finales de 2024, de ahí la serie de respaldo (sección 7.5). NVDA queda fuera del proyecto. **No verificado:** IUSN.DE, EUNL.DE y los ETF candidatos del catálogo.

### 7.3 Alternativas descartadas

- **Google Finance:** sin API; `GOOGLEFINANCE` solo funciona en Google Sheets y no permite sacar histórico.
- **Alpha Vantage (gratis):** 25 peticiones al día y 100 puntos por petición; no sirve para histórico largo.
- **Twelve Data (gratis):** 800 peticiones al día, pero su cobertura gratuita de ETF europeos no está confirmada y `/time_series` de esos ETF parece requerir el plan Basic o superior (de pago desde 79 $ al mes).
- **EODHD (gratis):** un año de histórico; no sirve para compras antiguas.
- **Stooq:** CSV gratuito con captcha y límite diario. No verificado: cobertura y condiciones de uso.
- **Exportar desde Yahoo:** solo carteras creadas en Yahoo, y no importa nada de MyInvestor.

### 7.4 Yahoo Finance: riesgos

- No hay API oficial desde 2017. yfinance (no oficial, Apache 2.0) se presenta en su [README](https://raw.githubusercontent.com/ranaroussi/yfinance/main/README.md) como «para investigación y educación» y recuerda que la API de Yahoo es «solo para uso personal».
- Sin contrato ni aviso de cambios. Son habituales los errores 429, y las IP de nube compartidas pueden verse limitadas. Yahoo bloquea las conexiones sin huella de navegador, por lo que yfinance usa curl_cffi (la versión 1.8.0, del 3 de noviembre de 2026, lo exige en 0.17 o superior).
- Según un README de terceros de enero de 2026, `/v7/finance/quote` está roto, la descarga CSV histórica pide autenticación y `/v8/finance/chart` funciona sin ella.
- Veredicto: la mejor opción gratuita y práctica para uso personal con ETF europeos, pero no apta como dependencia crítica ni para publicar datos derivados. La demo los publica bajo responsabilidad de Damián (sección 18).

### 7.5 Serie de respaldo

- Cada instrumento tiene un listado de referencia (Xetra, `.DE`, EUR). Si su serie empieza tarde, puede tener un listado de respaldo que también cotice en euros (por ejemplo Milán, `.MI`).
- El respaldo se usa solo para fechas anteriores a la primera fecha de la referencia. No se reescalan los precios: el empalme se anota en el análisis.
- En el periodo en que ambas series existen, el recolector calcula la desviación media entre las dos y la guarda. Si supera el 0,5 % (provisional), avisa.
- Solo se admiten respaldos en EUR. Si no existe uno, el histórico es el de Xetra.
- Caso conocido: VUAA.DE (desde 2024-12-30) con respaldo VUAA.MI (desde 2019-05-14).

### 7.6 Actualización de precios

- El recolector se ejecuta en local: al arrancar la aplicación y cuando se lance a mano. La demo se refresca una vez al mes (recolector, exportación y subida a mano).
- Cada precio se descarga una vez. Un instrumento nuevo recibe su histórico completo una sola vez; después solo lo nuevo.
- Ritmo bajo: como máximo 2 peticiones por segundo, con reintentos espaciados ante un 429.
- El cierre ajustado cambia con cada dividendo o split. En cada pasada el recolector compara un par de días ya guardados con lo que devuelve la fuente y, si difieren, rehace la serie de ese activo.
- Se descarta por ahora la automatización en la nube. GitHub Actions con tareas programadas es gratis, pero en repositorios públicos se desactivan solas tras 60 días sin actividad, y Yahoo puede rechazar las IP de esos servidores. Se podría probar más adelante con una ejecución manual.
- Plan B: importación manual de CSV de precios.
- El recolector escribe solo en `precio_diario` y `cotizacion` (precios y estado de descarga) y nunca en las demás tablas. Una prueba comprueba el contrato del esquema entre recolector y backend.

## 8. Catálogo de la demo

Unos 15 ETF, todos de acumulación, listados en Xetra en euros. Sirve para el comparador, los escenarios y los gráficos de la demo. Cualquier ISIN que Damián registre en local recibe su histórico completo bajo demanda.

**Los cuatro de Damián (confirmados):**

| Ticker Xetra | Nombre | ISIN |
|---|---|---|
| VUAA.DE | Vanguard S&P 500 UCITS ETF USD Accumulation | IE00BFMXXD54 |
| EXUS.DE | Xtrackers MSCI World ex USA UCITS ETF 1C USD | IE0006WW1TQ4 |
| IUSN.DE | iShares MSCI World Small Cap UCITS ETF USD (Acc) (mismo fondo que WSML) | IE00BF4RFH31 |
| EUNL.DE | iShares Core MSCI World UCITS ETF USD (Acc) | IE00B4L5Y983 (no verificado) |

Datos de los fondos: EXUS lanzado el 6 de marzo de 2024 (USD, acumula, comisión 0,15 %); WSML/IUSN lanzado el 27 de marzo de 2018 (USD, acumula, comisión 0,35 %). Los fondos tienen divisa base USD, pero su cotización en Xetra es en euros.

**Candidatos propuestos por Claude (no verificados; nombres, tickers e ISIN por comprobar):**

- SXR8.DE: iShares Core S&P 500.
- VWCE.DE: Vanguard FTSE All-World.
- IUSQ.DE: iShares MSCI ACWI.
- XDWD.DE: Xtrackers MSCI World (otro emisor).
- SXRV.DE: iShares NASDAQ 100.
- IS3N.DE: iShares Core MSCI EM IMI.
- XMME.DE: Xtrackers MSCI Emerging Markets.
- DBXD.DE: Xtrackers DAX.
- ZPRV.DE: SPDR MSCI USA Small Cap Value Weighted.
- ZPRX.DE: SPDR MSCI Europe Small Cap Value Weighted.
- Plaza 15: un ETF de renta fija por elegir. El oro queda fuera: suele ser un ETC y no un ETF.

Cada candidato debe pasar el script de comprobación de yfinance (primera fecha, divisa, número de filas) para su listado de referencia y, si hace falta, su respaldo.

## 9. Modelo de datos (8 tablas)

Todo el dinero se guarda como `NUMERIC` y se calcula con `BigDecimal`. Las migraciones las gestiona Flyway.

**`instrumento`**

| Campo | Tipo y notas |
|---|---|
| `isin` | Clave primaria, 12 caracteres. |
| `nombre` | Texto. |
| `acumula` | Booleano. Si es falso, el sistema avisa de que no cubre dividendos. |
| `fecha_lanzamiento` | Fecha, opcional. |
| `en_catalogo` | Booleano: pertenece al catálogo de la demo y del comparador. |
| `creado_en` | Marca de tiempo. |

**`cotizacion`** (un registro por listado)

| Campo | Tipo y notas |
|---|---|
| `id` | Clave primaria. |
| `isin` | Clave foránea a `instrumento`. |
| `rol` | `referencia` o `respaldo`. |
| `mercado` | Por ejemplo XETRA o MILAN. |
| `simbolo` | Símbolo de Yahoo, único (por ejemplo `VUAA.DE`). |
| `divisa` | Siempre `EUR` (restricción de la tabla). |
| `primera_fecha`, `ultima_fecha` | Derivables de `precio_diario`; se guardan para consultar rápido. |
| `ultima_descarga_en`, `ultimo_error` | Estado de la última descarga del recolector: hora y mensaje de error, si lo hubo. |
| `desviacion_media` | Solo en respaldos: desviación media frente a la referencia en el periodo común. |

**`cartera`**

| Campo | Tipo y notas |
|---|---|
| `id` | Clave primaria. |
| `nombre` | Texto. |
| `divisa_base` | `EUR`. |
| `es_demo` | Booleano, falso por defecto. Solo las carteras con `es_demo` se pueden exportar. |
| `alternativa_defecto` | ISIN de la alternativa por defecto del comparador (VUAA al empezar). |
| `umbral_dato_antiguo` | Días naturales desde el último precio tras los que se avisa de datos antiguos (5, provisional). |
| `umbral_precio_pct` | Desviación que dispara el aviso de precio distinto del cierre (3 %, provisional). |
| `creado_en` | Marca de tiempo. |

Los campos `alternativa_defecto` y los dos umbrales son los «ajustes» de la pantalla Ajustes.

**`operacion`**

| Campo | Tipo y notas |
|---|---|
| `id` | Clave primaria. |
| `cartera_id`, `isin` | Claves foráneas. |
| `fecha` | Fecha de la operación. |
| `tipo` | `compra` o `venta`. |
| `cantidad` | `NUMERIC(18,6)`, mayor que 0. |
| `precio_unitario` | `NUMERIC(18,6)` en euros, mayor que 0. |
| `comision` | Opcional. |
| `importe_eur` | Opcional: importe pagado o recibido en euros, incluida la comisión. |
| `motivo` | Texto opcional (hasta 2.000 caracteres): por qué se hizo la operación o una anotación libre. |
| `motivo_anotado_en` | Marca de tiempo de la última vez que se escribió o editó el motivo. |
| `creado_en` | Marca de tiempo. |

**`lote`**: id, `operacion_compra_id`, `cantidad_inicial`, `cantidad_pendiente`. Sirve para calcular las ventas por FIFO.

**`precio_diario`** (clave primaria: `cotizacion_id` y `fecha`)

| Campo | Notas |
|---|---|
| `cierre` | Cierre de la sesión. |
| `cierre_ajustado` | Ajustado por splits (los ETF de acumulación no reparten dividendos). Sirve para detectar reajustes retroactivos y se sobrescribe cuando cambia. |
| `fuente` | `yfinance` o `csv`. |
| `descargado_en` | Marca de tiempo. |

**`activo_manual`** (efectivo y dinero remunerado; cada fila es un tramo): id, `cartera_id`, `nombre` (de la cuenta), `fecha_desde`, `saldo`, `tae` (nulo si no remunera). Un cambio de saldo o de TAE crea un tramo nuevo.

**`analisis`** (único por operación y versión del método)

| Campo | Notas |
|---|---|
| `operacion_id`, `version_metodo`, `calculado_en`, `fecha_valoracion` | Identificación y fecha de los datos. |
| `ctx_pos_media`, `ctx_pos_rango`, `ctx_dist_maximo` | Contexto de entrada (ver sección 11). Nulos si hay menos de 3 meses de histórico. |
| `ctx_meses` | Meses de histórico usados (12 si el contexto es completo). |
| `r1`, `r3`, `r12`, `peor_caida` | Resultados. Nulos si el plazo aún no ha terminado. |
| `alt_isin`, `alt_r1`, `alt_r3`, `alt_r12` | Alternativa por defecto (solo en compras). |
| `timing_pct_mes`, `timing_dif_media_mes` | Posición del precio de entrada dentro del mes de la compra (ver sección 11). Nulos si el mes sigue en curso. |
| `plusvalia_eur`, `valor_si_mantenida_eur` | Solo en ventas: plusvalía FIFO y valor actual de lo vendido si se hubiera mantenido. |
| `notas` | JSON: avisos (cierre anterior usado, serie de respaldo, contexto parcial u omitido). |

En una venta, los campos `ctx_*` son el contexto de salida y `r1`, `r3` y `r12` son los retornos del activo tras vender.

`analisis` es una caché, no la fuente de verdad: se calcula al consultar y se guarda con su `fecha_valoracion`. Cuando llegan precios nuevos y esa fecha queda atrás, se recalcula (por ejemplo, el resultado a 12 meses de una compra reciente pasa de «aún no disponible» a un valor). La demo exporta el resultado ya calculado.

## 10. Sistema de valoración

- **Posición:** cantidad pendiente (lotes) por el cierre del listado de referencia a la fecha de valoración. Todo está en euros.
- **Fecha de valoración:** la última fecha de precio común a todos los instrumentos con posición abierta (la menor de sus últimas fechas), para que la valoración y la evolución mezclen solo precios del mismo día. No es «hoy». Si un instrumento va por detrás (por ejemplo, una descarga fallida), la fecha baja y la pantalla indica cuál. La demo usa la fecha de corte de la exportación y lo dice en pantalla. Si falta el precio de un día, se usa el cierre anterior y se anota.
- **Dato antiguo:** se avisa si han pasado más días naturales que `umbral_dato_antiguo` desde el último precio (se cuentan todos los días, sin calendario de festivos).
- **Coste:** suma de `importe_eur` cuando existe; si no, cantidad por precio unitario más comisión si se informó. Con `importe_eur`, la diferencia con cantidad por precio es la comisión implícita.
- **Rentabilidad:** valor menos coste, en euros y en porcentaje. Los ETF de acumulación se valoran con el cierre.
- **Evolución:** para cada día entre la primera operación y la fecha de valoración se calculan por separado el valor de las inversiones (cantidad por cierre), su coste acumulado (coste de los lotes abiertos ese día) y el efectivo. La diferencia entre valor y coste es la ganancia, así que una aportación nueva no se confunde con rentabilidad. El patrimonio es inversiones más efectivo. Se calcula al consultar y se cachea después.
- **Efectivo remunerado:** saldo del tramo por (1 + TAE) elevado a (días desde el inicio del tramo entre 365). Es una aproximación: los intereses reales se abonan periódicamente. El efectivo es independiente de las operaciones: comprar un ETF no lo descuenta, y los cambios de saldo se registran a mano como un tramo nuevo.
- **Sin tiempo real:** los precios son de cierre diario.

## 11. Cálculos del análisis

Notación: *d* es la fecha de la compra y P(t) el cierre del listado de referencia (con respaldo antes de su primera fecha).

1. **Contexto de entrada** (solo datos hasta *d*, nunca posteriores):
   - Posición frente a la media: P(d) entre la media de cierres de los últimos 12 meses, menos 1.
   - Posición en el rango: (P(d) − mínimo de 12 meses) entre (máximo − mínimo).
   - Distancia al máximo de 12 meses.
   - Es completo con 12 meses de datos anteriores a *d*. Con entre 3 y 12 meses sale «parcial»: se calcula con lo disponible y se anota cuántos meses se usaron (`ctx_meses`). Con menos de 3 meses no se calcula.
2. **Resultados a 1, 3 y 12 meses:** R(h) = P(d+h) / P(d) − 1, sobre la serie y no sobre el precio del formulario. Si ese día no cotizó, se usa el cierre anterior y se anota. Un plazo cuya fecha final supere la fecha de valoración se muestra como «aún no disponible».
3. **Peor caída posterior:** el valor mínimo de P(t) entre *d* y *d* + 12 meses, relativo a P(d). Solo se calcula cuando esos 12 meses han terminado en la fecha de valoración (como dice la sección 9, `peor_caida` es nulo mientras el periodo no acaba): un mínimo parcial sería un dato provisional que parece definitivo.
4. **Alternativa comparable:** con un capital C (importe pagado o cantidad por precio), el mismo dinero invertido en otro ETF del catálogo en la fecha *d* valdría C × P_alt(d+h) / P_alt(d). Se muestra la diferencia en euros y en puntos porcentuales. La alternativa por defecto es la de los ajustes; si coincide con el propio activo de la compra, se usa la siguiente del catálogo. Como todo cotiza en euros, no hay efecto de divisa.
5. **Ventas y su revisión:** plusvalía por lotes FIFO: se consume el lote más antiguo primero y se calcula (precio de venta − precio del lote) por cantidad consumida. No es un cálculo fiscal. Una venta se revisa mirando la salida: contexto de salida (posición del precio frente a su media y su rango de 12 meses, solo con datos hasta la venta), retornos del activo a 1, 3 y 12 meses tras vender, y el valor actual de lo vendido si se hubiera mantenido (unidades vendidas por el cierre de la fecha de valoración, frente a lo cobrado). Se presenta sin juicio: un precio posterior más alto o más bajo no dice si vender fue buena decisión. Los lotes se derivan de las operaciones: tras cualquier alta, edición o borrado se regeneran desde cero para ese ISIN.
6. **Escenarios, solo hacia atrás:**
   - Para un activo y un horizonte, se toman todos los días posibles de compra con el horizonte completo y se calcula la distribución de resultados: mínimo, percentil 10, mediana, percentil 90, máximo y porcentaje de resultados negativos.
   - Además, la volatilidad anualizada (desviación estándar de los retornos diarios por la raíz de 252) y la peor caída histórica de la serie.
   - «En marcha»: para cada posición abierta, su retorno desde la entrada y su percentil dentro de la distribución histórica para el mismo plazo transcurrido.
   - Calidad de la muestra: cada distribución muestra los años de histórico, el número de ventanas y las ventanas independientes aproximadas (histórico entre horizonte), porque las ventanas de un día a otro se solapan. Solo se muestra con al menos 250 ventanas (provisional) y lleva la etiqueta «histórico corto» si hay menos de 5 años de datos.
   - Aviso fijo: el catálogo son ETF elegidos y el periodo puede no incluir mercados bajistas largos; no es una predicción.
7. **Timing frente a azar (compras):** separa la parte del resultado que depende del día elegido de la que depende del activo y del mercado. Con los cierres del mes de la compra se calcula el percentil de P(d) dentro del mes (porcentaje de días del mes con un cierre más alto que el de tu entrada: cuanto mayor, mejor entrada) y la diferencia entre P(d) y la media del mes. Es una medida posterior al hecho, no contexto de entrada, así que usa el mes completo, y solo se calcula cuando ese mes ya ha terminado en la fecha de valoración. Un percentil no distingue habilidad de suerte, y con unos 20 días de un mes la medida es tosca; se presenta con esa advertencia.
8. **Motivo anotado:** se muestra junto a los resultados, con la fecha en que se escribió, para contrastar lo que se pensaba entonces con lo que ocurrió. Si se escribió después de la operación, se indica.

## 12. Validaciones del formulario

Los errores se devuelven al enviar; no se guardan. Las mismas reglas se aplican al editar una operación.

**Errores que impiden guardar:**

- ISIN desconocido (hay que dar de alta el instrumento antes).
- Venta superior a lo comprado hasta esa fecha. También se rechaza editar o borrar una compra si eso deja sin cobertura una venta posterior.
- Fecha anterior al lanzamiento del ETF o al primer precio de su serie (referencia más respaldo).
- Fecha futura.
- Cantidad o precio menores o iguales a cero.
- Motivo de más de 2.000 caracteres.
- Instrumento sin listado en euros, o ETF de distribución (se rechaza al dar de alta el instrumento).
- Instrumento sin precios descargados: sin ellos no se puede comprobar la fecha ni el precio (hay que lanzar el recolector antes).

**Avisos que permiten guardar:**

- Precio muy distinto del cierre de ese día (más que `umbral_precio_pct`): posible listado equivocado, error de tecleo o split.
- Fecha sin cotización (fin de semana o festivo).
- Operación idéntica ya registrada (mismo ISIN, fecha, cantidad y precio).
- Dato de precios antiguo.

## 13. API local

Documentada con springdoc (Swagger). Los tipos de TypeScript del front se generan desde el OpenAPI. El front nunca accede a la base de datos.

| Método y ruta | Función |
|---|---|
| `GET /carteras`, `POST /carteras` | Listar y crear carteras (con `es_demo`). |
| `POST /trades` | Registrar una operación, con motivo opcional (errores y avisos en la respuesta). |
| `PUT /trades/{id}`, `DELETE /trades/{id}` | Corregir o borrar una operación. Se revalidan las ventas y se recalculan los lotes y los análisis del ISIN afectado. |
| `GET /trades` | Lista de operaciones con su resumen. |
| `GET /trades/{id}` | Detalle de una operación. |
| `GET /trades/{id}/review` | Revisión completa de una compra o de una venta, con el motivo anotado, el timing del mes y, en ventas, el valor si se hubiera mantenido. |
| `GET /trades/{id}/compare?alt=` | La misma inversión frente a un ETF del catálogo. |
| `GET /trades/{id}/alternatives` | La misma inversión frente a todos los ETF del catálogo con precios ese día (la usa el Comparador; en la demo equivale a `compare.json`). Incluye la alternativa por defecto y los instrumentos que no se pudieron comparar. |
| `GET /instruments` | Lista de instrumentos. |
| `POST /instruments` | Alta de un instrumento (ISIN, nombre, símbolo Xetra y respaldo opcional); dispara la descarga de su histórico. |
| `PUT /instruments/{isin}` | Editar símbolos y datos. Un símbolo con precios guardados no se cambia ni se quita (409); el ISIN no cambia nunca. |
| `GET /instruments/{isin}/history` | Serie de precios (referencia y, antes de su primera fecha, respaldo, con cada punto marcado) y marcas de las operaciones de la cartera. |
| `GET /prices/status` | Última fecha de precio y antigüedad por instrumento. |
| `GET /positions` | Posiciones y valoración a la fecha de valoración. |
| `GET /portfolio/evolution?isin=` | Evolución diaria del valor de las inversiones, su coste acumulado y el efectivo. Con `isin`, solo ese instrumento y sin efectivo (para las miniaturas de Inicio); se rechaza con 422 si la cartera no tiene operaciones de él. |
| `GET /scenarios?isin=&horizon=` | Distribución histórica y riesgo de un activo. `horizon` en meses: 1, 3, 6, 12, 24, 36 o 60 (otro, 422 `HORIZONTE_NO_VALIDO`). Con menos de 250 ventanas no hay distribución (`enough: false`). |
| `GET /scenarios/in-progress?portfolioId=` | Cada compra con parte sin vender (lotes FIFO abiertos), con su retorno desde la entrada y su percentil en la historia del mismo activo al mismo plazo transcurrido en meses completos. |
| `/cash` | Crear, consultar, modificar y borrar tramos de efectivo. |
| `GET /backup`, `POST /backup/restore` | Exportar e importar en JSON las operaciones, el efectivo y los ajustes de una cartera propia (copia de seguridad, no importación del bróker). Restaurar crea siempre una cartera nueva, exige que los instrumentos estén dados de alta (no sus precios) y no deja nada a medias si falla. |
| `GET /settings`, `PUT /settings` | Ajustes de la cartera (alternativa por defecto y umbrales). |

## 14. Pantallas y comportamiento en la demo

| Pantalla | Función | En la demo |
|---|---|---|
| Home | Evolución del valor frente al coste acumulado y selector de activo. El gráfico del activo muestra el periodo antes y después de cada compra marcada, y no solo desde que compraste. Es la mejor captura del diferenciador. | Precalculado. |
| Registro de operación | Formulario (y edición o borrado desde la lista): instrumento (con enlace para dar de alta uno nuevo), fecha, compra o venta, cantidad, precio unitario, comisión (opcional), importe pagado en euros (opcional) y motivo o anotación (opcional). | Visible, en solo lectura, con una nota que explica que solo funciona en local. |
| Análisis de operaciones | Lista y detalle de cada operación ya hecha: contexto, resultados, peor caída, alternativa, timing del mes, el motivo anotado y, en las ventas, qué habría pasado de mantener la posición. | Precalculado. |
| Comparador de inversiones | Cada compra frente a las alternativas del catálogo. | Cada compra precalculada contra cada activo del catálogo. |
| Explorar escenarios | Posibles y en marcha, solo hacia atrás. | Precalculado por activo y horizonte. |
| Efectivo | Saldos y dinero remunerado. | Precalculado. |
| Ajustes | Alternativa por defecto, avisos y aviso legal. | Solo lectura. |

Como la demo es estática, solo permite las combinaciones precalculadas. Es una limitación asumida a cambio de no duplicar lógica de cálculo en TypeScript ni mantener infraestructura. En todas las pantallas el aviso legal y la fecha de los datos son visibles.

## 15. Exportación y demo estática

### 15.1 Proceso

1. Se registra en local la cartera ficticia, marcada con `es_demo`.
2. Una vez al mes, se ejecuta el recolector para tener los precios al día.
3. Un comando de exportación genera los JSON.
4. El exportador se niega a exportar cualquier cartera que no sea demo, para no filtrar nunca datos reales a un repositorio público.
5. Se sube el resultado a mano.

La demo compilada y sus JSON viven en una rama aparte (`gh-pages`) o en un repositorio solo de demo, de modo que se pueda retirar sin tocar el historial del código. **Pendiente:** decidir cuál de las dos.

### 15.2 Ficheros JSON (mismo formato que las respuestas de la API)

| Fichero | Contenido |
|---|---|
| `meta.json` | Fecha de corte, versión del método, fuente y aviso. |
| `instruments.json` | Catálogo. |
| `prices/{isin}.json` | Serie diaria de cierres del catálogo. |
| `instruments/{isin}/history.json` | Serie y marcas de compra de la cartera demo. |
| `trades.json` | Lista de operaciones de la cartera demo. |
| `trades/{id}/review.json` | Análisis de cada compra. |
| `trades/{id}/compare.json` | Comparación con cada activo del catálogo. |
| `positions.json` | Posiciones. |
| `portfolio/evolution.json` | Evolución del valor, del coste acumulado y del efectivo. |
| `scenarios/{isin}.json` | Escenarios de todos los horizontes, con su calidad de muestra. |
| `cash.json`, `settings.json` | Efectivo y ajustes. |

Con unos 15 activos y unos 2.500 días de histórico por activo, el volumen es del orden de pocos MB.

### 15.3 La cartera ficticia

- Está rotulada como ficticia en todas las pantallas.
- Sus compras son anteriores en más de 12 meses a la fecha de corte, para tener completos los tres plazos.
- Debe tener al menos 12 meses de contexto anterior en cada compra: para VUAA lo permite la serie de respaldo; para EXUS, las compras deben ser de marzo de 2025 o posteriores. Si hay menos, el contexto sale parcial (mínimo 3 meses) o se omite.
- Se guarda como un seed versionado en el repositorio (solo operaciones, sin datos de Yahoo), con 6 a 8 operaciones elegidas para contar casos: una compra en máximos, una en plena caída, una venta. Cada operación lleva un motivo anotado para contar la historia. Sirve también para las pruebas.
- Los JSON exportados se validan contra el esquema OpenAPI en las pruebas.

## 16. Herramientas y calidad

- **Backend:** Java (versión LTS) y Spring Boot, springdoc (Swagger), Flyway, JUnit y Testcontainers. Las versiones concretas se fijan al empezar y se anotan en `docs/`.
- **Datos:** PostgreSQL local con Docker Compose y un volumen con nombre. La copia de seguridad se hace con la exportación JSON de la sección 13.
- **Recolector:** Python con yfinance.
- **Front:** React con TypeScript y Vite, rutas por hash (GitHub Pages no redirige rutas de una SPA) y Chart.js. Los tipos se generan desde el OpenAPI.
- **Calidad:** integración continua con GitHub Actions en cada push (pruebas del backend y compilación del front), sin tareas programadas. Registros breves de decisiones (ADR) en `docs/`. La integración continua también genera el Swagger estático a partir del OpenAPI.
- **Empaquetado:** Docker Compose. Ya no hace falta Apache POI.

Pruebas previstas:

- Cálculos con casos resueltos a mano para contexto, resultados, caída, alternativa y FIFO.
- Prueba de «no mirar el futuro»: si se alteran los precios posteriores a la compra, el contexto no cambia.
- Prueba del empalme con la serie de respaldo.
- Validaciones del formulario (errores y avisos), edición y borrado con recálculo de lotes y análisis.
- Contrato del esquema entre recolector y backend.
- Exportación y restauración de la copia de seguridad: ida y vuelta sin pérdidas.
- Revisión de ventas (contexto de salida, retornos posteriores y valor si se hubiera mantenido) y medida de timing del mes, con casos a mano.
- Generación del Swagger estático desde el OpenAPI.
- Integración con Testcontainers.
- El exportador rechaza una cartera que no sea demo.
- Los JSON exportados cumplen el esquema OpenAPI y coinciden con ficheros de referencia.

## 17. Qué ve un reclutador

- La demo en GitHub Pages, con precios reales, una cartera ficticia rotulada y actualización mensual, enlazada desde la página del proyecto en el portfolio.
- El repositorio con `docker compose up`, un README en español e inglés, un Swagger estático publicado junto a la demo.
- Limitación honesta: la demo no ejecuta Java en vivo; esa parte se demuestra con el repositorio y las pruebas.

Puntos fuertes:

- Problema entendible en 30 segundos: «¿fue buena mi compra con lo que se sabía ese día?».
- Rigor en los cálculos: no mirar el futuro, dinero con precisión y pruebas.
- Stack habitual en backend: Java, Spring, PostgreSQL, Flyway, Testcontainers y Docker.
- Combina Java, Python y TypeScript, y es distinto de RelocationDevs y YTM Sync.

## 18. Riesgos y reglas de honestidad

- **Datos de Yahoo en la demo pública:** yfinance es de uso personal y no hay licencia de redistribución. Se publican datos derivados bajo responsabilidad de Damián, con atribución y aviso visible («Datos de Yahoo Finance, uso demostrativo, hasta tal fecha»), fuera de la rama principal y con la posibilidad de retirarlos. No es asesoramiento legal.
- **yfinance inestable:** plan B con CSV manual de precios.
- **Parecer asesoramiento financiero:** solo describe lo ocurrido; aviso visible en la web.
- **Datos reales:** la cartera de la demo es ficticia y está rotulada; el exportador tiene guarda.
- **Listado real de la compra:** puede no ser Xetra; el sistema usa Xetra como referencia y avisa si el precio se aleja.
- **Serie de respaldo:** puede diferir ligeramente; el empalme se anota y se mide la desviación.
- **Escenarios engañosos:** muestras cortas y ventanas solapadas; se muestran con su calidad de muestra, un mínimo de ventanas y un aviso fijo de sesgo.
- **Motivo escrito a posteriori:** una anotación hecha tras ver el resultado sesga la comparación; por eso se guarda y se muestra la fecha en que se escribió.
- **Medidas de timing y de ventas:** un percentil no distingue habilidad de suerte y un precio posterior a una venta no dice si vender fue buena decisión; se muestran sin juicio y con esa advertencia.
- **Pérdida de datos locales:** los datos reales viven solo en tu máquina; la copia de seguridad en JSON y un recordatorio en el README lo mitigan.
- **Alcance:** lo excluido está en la sección 5.2 y se copiará al README.

### Borrador del aviso legal (provisional)

«CFinance es un proyecto de portfolio con fines educativos y demostrativos. No constituye asesoramiento financiero ni una recomendación de compra o venta. Describe lo ocurrido con datos pasados; la rentabilidad pasada no garantiza resultados futuros. Los datos proceden de Yahoo Finance con fines demostrativos, pueden contener errores y pueden no estar actualizados (consulta la fecha de los datos). La cartera mostrada en la demo es ficticia.»

## 19. Etapas

El proyecto se hará completo, por etapas en orden de dependencias y sin plazos: se avanza poco a poco. Cada etapa deja algo que se puede enseñar. Las tareas detalladas de cada una se desglosan al empezarla.

**Etapa 1: diseño visual y de experiencia.** Dirección estética (identidad, paleta, tipografía, tema claro y oscuro), wireframes y mockups de las siete pantallas, y sistema de componentes (tablas, gráficos, avisos). Incluye el gráfico del «antes y después», los estados «aún no disponible», «histórico corto» y «dato antiguo», la accesibilidad (contraste, no depender solo del color), el uso en móvil y la coherencia con el portfolio «Cambeiro». Criterio: la interfaz no debe sugerir consejo, así que nada de verdes y rojos como veredicto de «bueno» o «malo». Hecho cuando: hay mockups aprobados de todas las pantallas y una guía de estilo breve.

**Etapa 2: base y rebanada vertical.** Repositorio, Docker Compose, migración de las 8 tablas, alta de instrumentos, `POST /trades` con validaciones, recolector mínimo de un ETF y `GET /trades/{id}/review` básico. Hecho cuando: una compra registrada devuelve un análisis que coincide con un cálculo a mano.

**Etapa 3: backend completo.** FIFO, edición y borrado con recálculo, recolector completo (incremental, puesta al día, reajustes, respaldo, estado de descarga), valoración y evolución, comparador, `analisis` como caché, motivo, timing, revisión de ventas, copia de seguridad y pruebas. Hecho cuando: pasan las pruebas de la sección 16 y Swagger documenta todo.

**Etapa 4: front local.** Construir en React el diseño de la etapa 1: Home, Registro (con edición, borrado y motivo), Análisis, Comparador y Ajustes, con tipos generados del OpenAPI, aviso legal y fecha de los datos visibles.

**Etapa 5: efectivo y escenarios.** API y pantalla de efectivo, y escenarios hacia atrás con calidad de muestra.

**Etapa 6: demo pública.** Seed de la cartera ficticia con motivos, exportador con guarda, JSON validados, modo demo del front y publicación en GitHub Pages junto al Swagger estático. Primera actualización y rutina mensual.

**Etapa 7: cierre y presentación.** README en español e inglés, aviso legal definitivo, ficha del proyecto (título, base, ejemplo concreto y dos habilidades) y página en el portfolio.

## 20. Pendientes

1. Definir la dirección estética, los wireframes y la guía de estilo (etapa 1).
2. Pasar el script de comprobación de yfinance a los símbolos del catálogo (referencia `.DE` y respaldo `.MI`), empezando por IUSN.DE y EUNL.DE: primera fecha, divisa y filas.
3. Confirmar la lista final de los 15 activos (sección 8).
4. Cerrar los umbrales provisionales: dato antiguo (5 días naturales), aviso de precio distinto (3 %), desviación del respaldo (0,5 %), ventanas mínimas de escenarios (250), «histórico corto» (menos de 5 años) y contexto mínimo (3 meses).
5. Decidir dónde se publica la demo: rama `gh-pages` o repositorio aparte.
6. Redactar el aviso legal definitivo y fijar el nombre definitivo.
7. Diseñar la cartera ficticia (6 a 8 operaciones con motivo, fechas e importes) respetando las restricciones de la sección 15.3.
8. Fijar al empezar las versiones de Java y Spring Boot.
9. Informativo: comprobar en MyInvestor en qué bolsa se compraron los ETF reales.
10. Más adelante: decidir si la reserva (Cultivos con sensores IoT) pasa a ser el segundo proyecto.