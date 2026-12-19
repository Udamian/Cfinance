# Backend

Spring Boot 4.2.0 con Java 21, Spring Data JPA, Flyway y PostgreSQL. Las pruebas usan Testcontainers, así que necesitan Docker en marcha.

```bash
./mvnw verify          # en PowerShell: .\mvnw.cmd verify
```

El esquema vive en `src/main/resources/db/migration` y lo aplica Flyway al arrancar; Hibernate solo lo valida (`ddl-auto=validate`).

Para arrancarlo junto a la base de datos, desde la raíz del repositorio: `docker compose up --build`. El estado de salud queda en http://127.0.0.1:8080/actuator/health.

## Instrumentos

| Ruta | Qué hace |
|---|---|
| `GET /instruments`, `GET /instruments/{isin}` | Lista o consulta instrumentos con sus listados. |
| `POST /instruments` | Alta: `isin`, `name`, `accumulating`, `referenceSymbol` (Xetra, `.DE`), opcionales `backupSymbol` (Milán, `.MI`) y `launchDate`. |
| `PUT /instruments/{isin}` | Edita nombre, fecha de lanzamiento y símbolos con el mismo cuerpo que el alta (`isin` es opcional, y si va tiene que ser el de la ruta: `ISIN_NO_CAMBIABLE`). Se puede añadir un respaldo cuando no lo había. Un símbolo **con precios guardados** no se cambia ni se quita (`409 SIMBOLO_CON_PRECIOS`): los precios quedarían bajo otro valor. |

Errores: `404` si el instrumento no existe (solo en `PUT`), `422` si incumple una regla (ISIN con dígito de control incorrecto, ETF de distribución, símbolo que no sea `.DE`/`.MI`…) y `409` si el ISIN o un símbolo ya existen. El cuerpo es `{"errors":[{"code","field","message"}]}`.

El alta **no descarga precios**: después se lanza el recolector (`cfinance-collect SÍMBOLO`). Que el listado cotice en euros lo comprueba el recolector al descargar.

## Carteras y operaciones

| Ruta | Qué hace |
|---|---|
| `GET /carteras`, `POST /carteras` | Lista o crea carteras (`name`, `demo`). |
| `POST /trades` | Registra una operación: `portfolioId`, `isin`, `date`, `type` (`buy`/`sell`), `quantity`, `price`, opcionales `commission`, `amountEur` y `motive`. |
| `GET /trades?portfolioId=`, `GET /trades/{id}` | Lista (la más reciente primero) o consulta. |
| `PUT /trades/{id}`, `DELETE /trades/{id}` | Corrige o borra una operación. Se revalida todo el instrumento (no se puede dejar sin compra una venta) y se recalculan los lotes. No se puede mover a otra cartera. |
| `GET /trades/{id}/compare?alt=` | La misma compra frente a un ETF del catálogo (sección 11.4): con el mismo dinero, qué habrían valido el activo y la alternativa a 1, 3 y 12 meses. La diferencia es alternativa menos activo (euros y fracción). Sin `alt`, la alternativa por defecto de los ajustes o, si es el propio activo, la siguiente del catálogo. Solo compras. |
| `GET /trades/{id}/alternatives` | La misma compra frente a **todos** los ETF del catálogo con precios ese día, en una sola respuesta: `capitalEur`, `defaultAlternative` (la de los ajustes o la siguiente; `null` si ninguna tiene datos), `alternatives` (una comparación como la de `compare`, ordenadas por ISIN) y `skipped` (los que no tenían precios ese día, con el motivo). Solo compras. |
| `GET /scenarios?isin=&horizon=` | Escenarios hacia atrás: cada día de la serie es una compra hipotética y se mira el horizonte completo. `horizon` en meses (1, 3, 6, 12, 24, 36, 60; otro valor, 422 `HORIZONTE_NO_VALIDO`; ISIN desconocido o sin precios, 404). Devuelve ventanas, años de histórico, ventanas independientes aproximadas, `shortHistory` (menos de 5 años), `enough` (al menos 250 ventanas), la distribución (mínimo, P10, mediana, P90, máximo, fracción negativa e histograma con el 0 % en un borde) y el riesgo (volatilidad anualizada y peor caída). Sin ventanas suficientes `distribution` es `null`. |
| `GET /scenarios/in-progress?portfolioId=` | Las compras abiertas de la cartera (lotes FIFO) situadas en la historia: plazo transcurrido en meses completos, retorno hasta el último cierre y percentil (porcentaje de ventanas con resultado igual o menor; `null` si hay pocas ventanas o no ha pasado un mes). |
| `GET /trades/{id}/review` | Revisión de una compra (contexto de entrada, resultados a 1, 3 y 12 meses, peor caída —`null` hasta que pasan los 12 meses—, timing del mes y notas) o de una venta (contexto de salida, variación del precio tras vender, plusvalía FIFO y valor si se hubiera mantenido). |

Las reglas están en `TradeValidator` (sección 12 del documento). Los **errores** (entre ellos, que el instrumento aún no tenga precios descargados) dan `422` y no guardan nada; los **avisos** (precio distinto del cierre, día sin cotización, operación duplicada, dato antiguo) se guardan y vienen en `warnings`:

```json
{"trade": {"id": 1, "type": "BUY", "...": "..."}, "warnings": [{"code": "PRECIO_DISTINTO_DEL_CIERRE", "field": "price", "message": "..."}]}
```

El **timing del mes** (solo compras, sección 11.7) sitúa el cierre de entrada entre los cierres del mes natural de la compra: `percentileHigher` es la fracción de días del mes que cerraron por encima (0 = compró en el máximo del mes), `meanClose` el cierre medio del mes y `differenceFromMean` lo que el cierre de entrada se aleja de esa media (negativo = compró por debajo). `available` es `false` hasta que la fecha de valoración alcanza el último día del mes. Es una medida, no un juicio: con un solo mes no distingue habilidad de suerte.

La revisión devuelve **fracciones** (0,0345 es un 3,45 %) y parte del cierre de la serie, no del precio del formulario. La fecha de valoración es la última fecha de precio común a las posiciones abiertas (y al instrumento revisado); un plazo que aún no ha terminado sale con `available: false`. `409` si no hay precios en o antes de la fecha de la operación.

Los **lotes** (`lote`) se recalculan desde cero para el instrumento tras cada alta, edición o borrado (FIFO, sin comisiones: no es un cálculo fiscal). La fecha del motivo (`motivo_anotado_en`) solo cambia si el texto del motivo cambia.

## Valoración y efectivo

| Ruta | Qué hace |
|---|---|
| `GET /positions?portfolioId=` | Posiciones abiertas a la fecha de valoración: unidades × cierre, coste, ganancia y rentabilidad (en euros y como fracción), con totales. |
| `GET /portfolio/evolution?portfolioId=&isin=` | Un punto por día natural desde la primera operación hasta la fecha de valoración: valor de las inversiones, coste de los lotes abiertos, ganancia, efectivo y patrimonio. Con `isin` (opcional) solo cuenta ese instrumento y el efectivo es cero; si la cartera no tiene operaciones de él, 422 `ISIN_SIN_OPERACIONES`. |
| `POST /cash`, `GET /cash?portfolioId=`, `GET/PUT/DELETE /cash/{id}` | Tramos de efectivo (`name`, `since`, `balance`, `tae` opcional como fracción). Un cambio de saldo o de TAE es un tramo nuevo con el mismo nombre. |

La **fecha de valoración** es la menor de las últimas fechas de precio de los instrumentos con posición abierta (no «hoy»). `limitsValuationDate` marca el instrumento que la hace bajar, `previousCloseUsed` los que no cotizaron ese día y `stale` avisa si han pasado más días naturales que el umbral de la cartera. Una operación posterior a la fecha de valoración todavía no cuenta y se anota en `tradesAfterValuationDate`; los instrumentos abiertos sin precios salen en `withoutPrices`.

El **coste** es `importe_eur` si existe y, si no, cantidad × precio + comisión. Con ventas parciales, un lote conserva la fracción de su coste que queda (FIFO). El efectivo vale saldo × (1 + TAE)^(días / 365) desde el inicio del tramo y es independiente de las operaciones. Sin posiciones abiertas la evolución llega hasta la última operación.

## Documentación de la API (Swagger)

La API se documenta con springdoc 3.3.0, que declara soporte de Spring Boot 4. Está **apagada por defecto**: se enciende con el perfil `swagger`.

```powershell
.\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=swagger"
```

Con la base de datos levantada, Swagger UI queda en http://127.0.0.1:8080/swagger-ui.html y el OpenAPI en JSON en http://127.0.0.1:8080/v3/api-docs (de ahí se generarán los tipos del front y el Swagger estático de la demo). Comprobado con Spring Boot 4.2.0: arranca, sirve OpenAPI 3.1 y documenta los controladores del backend.

## Precios

| Ruta | Qué hace |
|---|---|
| `GET /prices/status` | Una fila por listado (referencia y respaldo): primera y última fecha de precio, `ageDays` (días naturales hasta hoy), `lastDownloadAt`, `lastError` y, en los respaldos, `backupDeviation` (fracción). Lo escribe el recolector; el backend solo lo lee. Un listado sin descargar sale con las fechas a `null`. |
| `GET /instruments/{isin}/history?portfolioId=&from=` | La serie que usa el análisis (la de referencia y, antes de su primera fecha, la del respaldo; cada punto lleva `backup`) y, si se indica cartera, sus operaciones sobre el instrumento como marcas (`buy`/`sell`). `from` (`AAAA-MM-DD`) recorta el principio. `404` si el instrumento no existe, `422 CARTERA_DESCONOCIDA` si no existe la cartera. |

## Ajustes y copia de seguridad

| Ruta | Qué hace |
|---|---|
| `GET /settings?portfolioId=`, `PUT /settings?portfolioId=` | Alternativa por defecto del comparador (un instrumento del catálogo o `null`), `staleDays` (1 a 365) y `priceDeviationPct` (en puntos: 3 es un 3 %). El `PUT` sustituye los tres. |
| `GET /backup?portfolioId=` | Copia en JSON de la cartera: operaciones (con el motivo y la fecha en que se anotó), efectivo y ajustes. Sin precios: se vuelven a descargar. |
| `POST /backup/restore` | Restaura una copia **en una cartera nueva** (nunca sobrescribe) y devuelve la cartera, cuánto se importó y los avisos. Los instrumentos tienen que estar dados de alta, pero no hacen falta sus precios. Si algo falla (todos los problemas se devuelven a la vez, con `trades[3].quantity` como campo) no queda nada creado. Una alternativa que no esté en el catálogo de esta instalación se descarta con el aviso `ALTERNATIVA_DESCARTADA`. |

Plan de fases: [`../docs/ROADMAP.md`](../docs/ROADMAP.md).
