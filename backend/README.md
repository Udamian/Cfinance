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

Errores: `422` si incumple una regla (ISIN con dígito de control incorrecto, ETF de distribución, símbolo que no sea `.DE`/`.MI`…) y `409` si el ISIN o un símbolo ya existen. El cuerpo es `{"errors":[{"code","field","message"}]}`.

El alta **no descarga precios**: después se lanza el recolector (`cfinance-collect SÍMBOLO`). Que el listado cotice en euros lo comprueba el recolector al descargar.

## Carteras y operaciones

| Ruta | Qué hace |
|---|---|
| `GET /carteras`, `POST /carteras` | Lista o crea carteras (`name`, `demo`). |
| `POST /trades` | Registra una operación: `portfolioId`, `isin`, `date`, `type` (`buy`/`sell`), `quantity`, `price`, opcionales `commission`, `amountEur` y `motive`. |
| `GET /trades?portfolioId=`, `GET /trades/{id}` | Lista (la más reciente primero) o consulta. |
| `PUT /trades/{id}`, `DELETE /trades/{id}` | Corrige o borra una operación. Se revalida todo el instrumento (no se puede dejar sin compra una venta) y se recalculan los lotes. No se puede mover a otra cartera. |
| `GET /trades/{id}/review` | Revisión de una compra (contexto de entrada, resultados a 1, 3 y 12 meses, peor caída —`null` hasta que pasan los 12 meses— y notas) o de una venta (contexto de salida, variación del precio tras vender, plusvalía FIFO y valor si se hubiera mantenido). |

Las reglas están en `TradeValidator` (sección 12 del documento). Los **errores** (entre ellos, que el instrumento aún no tenga precios descargados) dan `422` y no guardan nada; los **avisos** (precio distinto del cierre, día sin cotización, operación duplicada, dato antiguo) se guardan y vienen en `warnings`:

```json
{"trade": {"id": 1, "type": "BUY", "...": "..."}, "warnings": [{"code": "PRECIO_DISTINTO_DEL_CIERRE", "field": "price", "message": "..."}]}
```

La revisión devuelve **fracciones** (0,0345 es un 3,45 %) y parte del cierre de la serie, no del precio del formulario. La fecha de valoración es la última fecha de precio común a las posiciones abiertas (y al instrumento revisado); un plazo que aún no ha terminado sale con `available: false`. `409` si no hay precios en o antes de la fecha de la operación.

Los **lotes** (`lote`) se recalculan desde cero para el instrumento tras cada alta, edición o borrado (FIFO, sin comisiones: no es un cálculo fiscal). La fecha del motivo (`motivo_anotado_en`) solo cambia si el texto del motivo cambia.

## Valoración y efectivo

| Ruta | Qué hace |
|---|---|
| `GET /positions?portfolioId=` | Posiciones abiertas a la fecha de valoración: unidades × cierre, coste, ganancia y rentabilidad (en euros y como fracción), con totales. |
| `GET /portfolio/evolution?portfolioId=` | Un punto por día natural desde la primera operación hasta la fecha de valoración: valor de las inversiones, coste de los lotes abiertos, ganancia, efectivo y patrimonio. |
| `POST /cash`, `GET /cash?portfolioId=`, `GET/PUT/DELETE /cash/{id}` | Tramos de efectivo (`name`, `since`, `balance`, `tae` opcional como fracción). Un cambio de saldo o de TAE es un tramo nuevo con el mismo nombre. |

La **fecha de valoración** es la menor de las últimas fechas de precio de los instrumentos con posición abierta (no «hoy»). `limitsValuationDate` marca el instrumento que la hace bajar, `previousCloseUsed` los que no cotizaron ese día y `stale` avisa si han pasado más días naturales que el umbral de la cartera. Una operación posterior a la fecha de valoración todavía no cuenta y se anota en `tradesAfterValuationDate`; los instrumentos abiertos sin precios salen en `withoutPrices`.

El **coste** es `importe_eur` si existe y, si no, cantidad × precio + comisión. Con ventas parciales, un lote conserva la fracción de su coste que queda (FIFO). El efectivo vale saldo × (1 + TAE)^(días / 365) desde el inicio del tramo y es independiente de las operaciones. Sin posiciones abiertas la evolución llega hasta la última operación.

Plan de fases: [`../docs/ROADMAP.md`](../docs/ROADMAP.md).
