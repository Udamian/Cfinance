# Roadmap

Orden de trabajo: **backend y rebanada vertical primero**; el diseño de las pantallas que faltan avanza en paralelo, por cuenta de Damián. Las fases 1 a 6 corresponden a las etapas 2 a 7 de [`proyecto-v2.0.md`](proyecto-v2.0.md). Sin plazos: una fase termina cuando se cumple su criterio.

| Fase | Contenido | Hecho cuando | Estado (25 dic. 2026) |
|---|---|---|---|
| 0. Preparación | Repositorio, Compose, CI, versiones, script de comprobación de yfinance | `docker compose up` levanta la base de datos y el backend, y la integración continua pasa en verde | Hecha |
| 1. Rebanada vertical | Migraciones de las 8 tablas, alta de instrumentos, recolector mínimo, `POST /trades`, `GET /trades/{id}/review` básico | Una compra registrada devuelve un análisis que coincide con un cálculo a mano en una prueba | Hecha |
| 2. Backend completo | Recolector completo, FIFO, edición y borrado, valoración, análisis completo, copia de seguridad, springdoc | Pasan las pruebas de la sección 16 del documento y Swagger documenta toda la API | Hecha. El recolector se sigue lanzando a mano |
| 3. Front local | Inicio con el Corte, Registro, Análisis, Comparador y Ajustes | Se puede registrar, corregir y revisar una compra real desde el navegador | Hecha |
| 4. Efectivo y escenarios | API y pantalla de Efectivo; escenarios hacia atrás con calidad de muestra | Los escenarios solo se muestran con al menos 250 ventanas | Hecha |
| 5. Demo pública | Seed de la cartera ficticia, exportador con guarda, JSON validados, modo demo, GitHub Pages y Swagger estático | La URL pública funciona sin la máquina de Damián | En curso: semilla, exportador y sitio de solo lectura probados en CI; publicación integrada en el portfolio (`demos/cfinance/`), probada contra una copia local; faltan la primera publicación y el Swagger estático |
| 6. Pulido y cierre | Móvil, tema oscuro, accesibilidad, README en español e inglés, portfolio | Un reclutador entiende el proyecto en 30 segundos | En curso: móvil y tema oscuro hechos; faltan revisión de accesibilidad con herramientas, README en inglés y ficha del portfolio |

## Diseño en paralelo

| Pieza | Hace falta antes de |
|---|---|
| Inicio (hecha), logo de la C en SVG | Fase 3 |
| Registro, Análisis, Comparador, Ajustes y estados vacío, error y «aún no disponible» | Fase 3 |
| Efectivo y Escenarios | Fase 4 |
| Móvil y tema oscuro (hechos en el código; ver `design.md`) | Fase 6 |
