# CFinance

CFinance revisa cada compra de tu cartera con lo que se sabía ese día y lo que ocurrió después; no es otro rastreador de carteras.

**[Probar la demo](https://udamian.github.io/demos/cfinance/)**: cartera ficticia, solo lectura, sin registro.

> CFinance reviews every purchase in your portfolio with what was known that day and what happened afterwards; it is not another portfolio tracker.

![Inicio: patrimonio, evolución frente al coste y el Corte de una compra](docs/img/inicio.png)

*Cartera ficticia con precios inventados.*

## Qué hace

- **El Corte:** cada compra partida en dos por su fecha: a un lado lo que se sabía ese día (máximo y media de 12 meses, posición en el rango) y al otro lo que pasó después (1, 3 y 12 meses, peor caída). Junto a ello, el motivo que anotaste entonces.
- **Comparador:** qué habría sido del mismo dinero en otros ETF el mismo día.
- **Escenarios:** qué historial tiene cada ETF del catálogo en periodos de 12 meses, con el tamaño de la muestra a la vista.
- **Cartera y efectivo:** lotes FIFO, evolución del valor frente al coste y efectivo remunerado.

Describe lo ocurrido; no aconseja.

![Análisis de una compra, en tema oscuro](docs/img/analisis-oscuro.png)

**Estado:** la aplicación local está completa: backend, recolector y las siete pantallas, con tema claro y oscuro y adaptada a móvil. La [demo pública](https://udamian.github.io/demos/cfinance/) está publicada, de solo lectura y con una cartera ficticia. Falta también el README en inglés (ver el [roadmap](docs/ROADMAP.md)).

## Cómo está organizado

| Carpeta | Contenido | Estado |
|---|---|---|
| `backend/` | API en Spring Boot, Flyway y pruebas (Java 21) | Análisis, carteras, operaciones con lotes FIFO, valoración, escenarios, efectivo, copia de seguridad y catálogo de 14 ETF |
| `collector/` | Recolector de precios en Python con yfinance | Descarga incremental, detecta reajustes y mide la desviación del respaldo |
| `frontend/` | React, TypeScript y Vite | Siete pantallas con gráficos SVG propios |
| `demo/`, `scripts/` | Cartera ficticia de la demo y script que la actualiza y publica | Demo publicada en el portfolio |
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

Los datos viven en el volumen `cfinance_db` de tu máquina. Haz copias con la exportación JSON desde Ajustes.

Al arrancar, Flyway crea el esquema y carga el catálogo de ETF ([`R__catalogo.sql`](backend/src/main/resources/db/catalog/R__catalogo.sql)). No pisa lo que ya tengas dado de alta.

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

Con el backend arrancado al menos una vez. Los 14 ETF del catálogo ya están dados de alta; cualquier otro hay que registrarlo antes en la aplicación.

```bash
cfinance-collect VUAA.DE              # un símbolo
cfinance-collect --all                # todos los dados de alta (la referencia antes que su respaldo); tarda la primera vez
cfinance-collect VUAA.DE --full       # vuelve a descargar el histórico completo
```

Si el usuario de Windows tiene tildes en su ruta, el recolector copia los certificados a una carpeta sin ellas mientras se ejecuta; sin eso, la descarga falla con `curl: (77)`.

La primera vez baja el histórico completo; después solo pide desde unos días antes del último cierre guardado. En cada pasada compara los últimos cierres guardados con los de la fuente y, si difieren (un dividendo o un split reajusta la serie hacia atrás), rehace la serie de ese activo y lo dice. Si el instrumento tiene respaldo, calcula y guarda la desviación media frente a la referencia y avisa por encima del 0,5 %. Va a un máximo de 2 peticiones por segundo y reintenta, espaciando, ante un 429. Solo guarda cierres de sesiones terminadas; la barra del día en curso se descarta.

## Pruebas del recolector

```bash
python -m pytest                      # las pruebas con base de datos se omiten sin la variable
# PowerShell, con docker compose up -d db en marcha:
$env:CFINANCE_TEST_DSN = "postgresql://cfinance:cfinance@127.0.0.1:5432/cfinance"
python -m pytest                      # ejecuta también las del esquema y la descarga
```

Cada prueba crea y borra su propio esquema, así que no toca tus datos.

## Front

React + Vite + TypeScript. Pantallas: Inicio, Operaciones, Análisis, Comparador, Escenarios, Efectivo y Ajustes. Los gráficos son SVG escritos a mano, sin librería de gráficos, y se pueden recorrer con el ratón, el dedo o el teclado.

```bash
cd frontend
npm ci
npm run dev:mock   # sin backend: una cartera ficticia en memoria (todas las pantallas, también escribir)
npm run dev        # contra el backend local; /api se reenvía a http://127.0.0.1:8080
npm test           # Vitest: cálculos de presentación, pantallas y contrato con los tipos del backend
npm run lint
npm run build      # compilación de producción
```

Si el backend corre en otro puerto, cámbialo en `frontend/vite.config.ts` (`server.proxy`).

## Demo pública

Es el mismo front compilado como sitio estático de solo lectura: en lugar de la API lee ficheros JSON con sus respuestas. La cartera que enseña es ficticia y está descrita en [`demo/cartera.json`](demo/cartera.json): solo fechas, importes y motivos; el precio de cada operación es el cierre de ese día en tu base de datos.

Con el backend en marcha, los precios descargados y el entorno del recolector activado:

```bash
python -m cfinance_collector.demo     # crea la cartera demo si falta y exporta a frontend/demo-data
cd frontend
npm run build:demo                    # sitio completo en frontend/dist-demo
npm run preview:demo                  # para verlo antes de publicar
```

O todo seguido en PowerShell, desde la raíz (no hace falta activar nada):

```powershell
.\scripts\actualizar-demo.ps1              # no publica
.\scripts\actualizar-demo.ps1 -Publicar    # publica
```

La demo se publica dentro del [portfolio](https://udamian.github.io/), en `demos/cfinance/`. El script trabaja sobre una copia temporal del portfolio: sustituye solo esa carpeta, ejecuta el generador (el resultado de CFinance aparece en el buscador cuando la demo existe) y sube un commit a `main`. Se niega a escribir en un repositorio que no sea el portfolio. Se repite una vez al mes.

Lo que protege tus datos: solo se exporta una cartera marcada como demo **y** idéntica a `demo/cartera.json` (operaciones, motivos y efectivo); de instrumentos y precios solo salen los del catálogo y los de la demo. `frontend/demo-data` y `frontend/dist-demo` no se suben a este repositorio.

Los precios publicados son de Yahoo Finance, que no concede licencia de redistribución: la demo lo indica en todas las pantallas y puede retirarse borrando `demos/cfinance/` del portfolio y ejecutando `python tools/build.py`. Los datos ya publicados siguen en el historial de git de ese repositorio.

## Licencia

El código se publica con licencia [MIT](LICENSE). Las tipografías Newsreader e Instrument Sans tienen licencia SIL Open Font License. Los precios de Yahoo Finance no forman parte de esta licencia.

## Aviso

CFinance es un proyecto de portfolio con fines educativos y demostrativos. No constituye asesoramiento financiero ni una recomendación de compra o venta. Describe lo ocurrido con datos pasados; la rentabilidad pasada no garantiza resultados futuros.
