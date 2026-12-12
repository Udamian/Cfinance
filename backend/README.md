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

Plan de fases: [`../docs/ROADMAP.md`](../docs/ROADMAP.md).
