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
| `GET /trades/{id}/compare?alt=` | La misma compra frente a un ETF del catálogo (sección 11.4): con el mismo dinero, qué habrían valido el activo y la alternativa a 1, 3 y 12 meses. La diferencia es alternativa menos activo (euros y fracción). Sin `alt`, la alternativa por defecto de los ajustes o, si es el propio activo, la siguiente del catálogo. Solo compras. |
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

## Documentación de la API (Swagger)

La API se documenta con springdoc 3.3.0, que declara soporte de Spring Boot 4. Está **apagada por defecto**: se enciende con el perfil `swagger`.

```powershell
.\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=swagger"
```

Con la base de datos levantada, Swagger UI queda en http://127.0.0.1:8080/swagger-ui.html y el OpenAPI en JSON en http://127.0.0.1:8080/v3/api-docs (de ahí se generarán los tipos del front y el Swagger estático de la demo). Pendiente de comprobar en una máquina con Maven: la compatibilidad exacta con Boot 4.2.0; si diera problemas, basta con cambiar la versión de la dependencia en `pom.xml`.

## Ajustes y copia de seguridad

| Ruta | Qué hace |
|---|---|
| `GET /settings?portfolioId=`, `PUT /settings?portfolioId=` | Alternativa por defecto del comparador (un instrumento del catálogo o `null`), `staleDays` (1 a 365) y `priceDeviationPct` (en puntos: 3 es un 3 %). El `PUT` sustituye los tres. |
| `GET /backup?portfolioId=` | Copia en JSON de la cartera: operaciones (con el motivo y la fecha en que se anotó), efectivo y ajustes. Sin precios: se vuelven a descargar. |
| `POST /backup/restore` | Restaura una copia **en una cartera nueva** (nunca sobrescribe) y devuelve la cartera, cuánto se importó y los avisos. Los instrumentos tienen que estar dados de alta, pero no hacen falta sus precios. Si algo falla (todos los problemas se devuelven a la vez, con `trades[3].quantity` como campo) no queda nada creado. Una alternativa que no esté en el catálogo de esta instalación se descarta con el aviso `ALTERNATIVA_DESCARTADA`. |

Plan de fases: [`../docs/ROADMAP.md`](../docs/ROADMAP.md).
