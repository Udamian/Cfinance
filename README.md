# CFinance

CFinance revisa cada compra de tu cartera con lo que se sabía ese día y lo que ocurrió después; no es otro rastreador de carteras.

> CFinance reviews every purchase in your portfolio with what was known that day and what happened afterwards; it is not another portfolio tracker.

**Estado:** fase 1 terminada; fase 2 en curso. Hecho en la fase 2: lotes FIFO, revisión de ventas, edición y borrado de operaciones, valoración de la cartera, evolución y efectivo, alternativa comparable, ajustes y copia de seguridad. Falta: recolector incremental y Swagger. El README completo, en español e inglés, se escribe en la fase 6.

## Cómo está organizado

| Carpeta | Contenido | Estado |
|---|---|---|
| `backend/` | Spring Boot, Flyway y pruebas (Java 21) | Migración V1, cálculo del análisis, instrumentos, carteras, operaciones (alta, edición, borrado), lotes FIFO y revisión de compras y ventas; `mvnw verify` en verde |
| `collector/` | Recolector de precios en Python con yfinance | Descarga y guarda cierres; falta el modo incremental (fase 2) |
| `frontend/` | React, TypeScript y Vite | Esqueleto con tokens y fuentes |
| `docs/` | Documento del proyecto, diseño, roadmap y decisiones | Al día |

El documento de referencia es [`docs/proyecto-v2.0.md`](docs/proyecto-v2.0.md); el sistema visual, [`docs/design/design.md`](docs/design/design.md); el plan, [`docs/ROADMAP.md`](docs/ROADMAP.md).

## Requisitos

- Docker Desktop
- JDK 21 o superior (`java -version` debe mostrar 21 o más)
- Node 20 o superior
- Python 3.11 o superior

## Arrancar la base de datos y el backend

```bash
cp .env.example .env     # en PowerShell: Copy-Item .env.example .env
docker compose up -d --build
docker compose ps        # db debe aparecer como "healthy" y backend como "running"
```

El backend responde en http://127.0.0.1:8080/actuator/health.

Los datos viven en el volumen `cfinance_db` de tu máquina. Haz copias con la exportación JSON de la aplicación cuando exista (fase 2).

## Comprobar los símbolos de Yahoo Finance

Pendiente 2 del documento del proyecto. Se ejecuta en local, no desde la nube:

```bash
cd collector
python -m venv .venv
.venv\Scripts\activate          # en Linux o macOS: source .venv/bin/activate
pip install -e ".[dev]"
cfinance-check                  # descarga el histórico de los símbolos por defecto
```

Deja el resultado en `collector/out/check_symbols.json`. El resultado de la última comprobación está en [`docs/simbolos-verificados.md`](docs/simbolos-verificados.md).

## Descargar precios a la base de datos

Con la base de datos levantada y el instrumento ya dado de alta en el backend (su fila de `cotizacion` debe existir):

```bash
cfinance-collect VUAA.DE
```

Solo guarda cierres de sesiones terminadas; la barra del día en curso se descarta.

## Pruebas del recolector

```bash
python -m pytest                      # las pruebas con base de datos se omiten sin la variable
# PowerShell, con docker compose up -d db en marcha:
$env:CFINANCE_TEST_DSN = "postgresql://cfinance:cfinance@127.0.0.1:5432/cfinance"
python -m pytest                      # ejecuta también las del esquema y la descarga
```

Cada prueba crea y borra su propio esquema, así que no toca tus datos.

## Front

```bash
cd frontend
npm install
npm run dev        # servidor de desarrollo
npm run build      # compilación de producción
```

## Aviso

CFinance es un proyecto de portfolio con fines educativos y demostrativos. No constituye asesoramiento financiero ni una recomendación de compra o venta. Describe lo ocurrido con datos pasados; la rentabilidad pasada no garantiza resultados futuros.
