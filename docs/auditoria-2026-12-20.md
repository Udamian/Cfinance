# Auditoría del proyecto · 20 de diciembre de 2026

Revisión del estado de CFinance frente a `proyecto-v2.0.md`: qué está hecho, qué falta y con qué calidad. Se separan los **hechos comprobados** (comandos ejecutados, CI de GitHub) de las **sospechas** (lectura de código sin ejecutar).

## 1. Hechos comprobados

| Qué | Resultado |
|---|---|
| Integración continua (3 trabajos: backend, front, recolector) | Verde en el último commit |
| `mvnw verify` ejecutado por Damián (18 dic.) | 268 pruebas, 0 fallos (antes de Escenarios) |
| Pruebas Java (`@Test`) | 283 (unitarias puras ≈ 189 y 94 de API con Testcontainers aprox.) |
| Pruebas del recolector | 60 contra PostgreSQL real |
| Pruebas del front (Vitest) | 37; `tsc`, `oxlint` y `build` limpios |
| Tamaño del front | 377 kB de JS (115 kB comprimido) + tipografías |
| Código | backend 5,3 k líneas (+5,4 k de pruebas), recolector 0,7 k (+0,8 k), front 4,1 k (+0,7 k del mock) |
| Git | 1 autor (Damián), 0 trailers de Claude, solo la rama `main`, sin `node_modules` ni `dist` versionados |

Incidencia: las dos subidas del 19 dic. (Escenarios) dejaron el CI en **rojo durante unas 23 horas** por un test mío mal calculado a mano (396 ventanas, no 31). Corregido; no era un fallo del código de producción. Aprendizaje: comprobar `gh run list` después de cada push.

## 2. Estado frente al plan (etapas de la sección 19)

| Etapa | Estado |
|---|---|
| 1. Diseño | **Parcial.** Siete pantallas orientativas; faltan tema oscuro y móvil cuidado (solo hay un punto de corte a 1000 px) |
| 2. Rebanada vertical | Hecha |
| 3. Backend completo | **Casi.** Falta la carga inicial del catálogo y que el recolector se lance al arrancar la aplicación (hoy es manual) |
| 4. Front local | **Hecho** en las 6 pantallas pedidas + Escenarios; pendiente el mismo criterio de «tipos generados del OpenAPI» |
| 5. Efectivo y escenarios | Hecha |
| 6. Demo pública | **No empezada**: cartera ficticia con motivos, exportador con guarda, JSON validados, `StaticSource`, GitHub Pages, Swagger estático |
| 7. Cierre | **No empezada**: README en español e inglés, aviso legal definitivo, ficha del portfolio. No hay `LICENSE` |

## 3. Huecos y riesgos, por prioridad

**Alta (afectan al uso real o a la demo)**
1. **Catálogo vacío en una base real.** Ninguna migración ni código siembra los ~14 ETF con `en_catalogo` ni la alternativa por defecto: Comparador y Escenarios salen vacíos hasta dar de alta los instrumentos a mano. *(Sospecha fuerte: no se encontró ningún `insert` de instrumentos.)*
2. **Contrato front/back sin garantía.** Los tipos de `src/api/types.ts` se escriben a mano (la spec pide generarlos del OpenAPI) y el mock reimplementa lógica de negocio (escenarios, comparación, FIFO). Si el backend cambia un campo, nada falla hasta que alguien lo ve. Mitigación: generar tipos con `openapi-typescript` en CI y, para la demo, validar los JSON exportados contra el esquema.
3. **Duplicación de la fórmula de TAE** en `frontend/src/lib/cash.ts` y `CashCalculator` (backend). Hoy coinciden; si una cambia, la pantalla de Efectivo y el backend dirán cosas distintas.
4. **Pruebas de API no se ejecutan en mi entorno.** Solo Damián (o el CI) las ejecuta; ya costó un fallo. Conviene mirar siempre el CI tras cada push.

**Media**
5. **Cobertura del front desigual.** 37 pruebas, casi todas de utilidades (formato, escalas, efectivo) y de Comparador, Efectivo y Escenarios con una fuente simulada. Sin pruebas: formulario de Operaciones (validación y mapeo de errores 422/409), Inicio, Análisis, Ajustes y el mock.
6. **Escenarios en la demo ficticia** parecen «todo ganancias» porque la serie sintética de 2,9 años no incluye caídas largas; está bien como aviso, pero conviene que la cartera de demo real tenga un activo con una caída visible.
7. **Percentil de «En marcha» con meses completos**: aproxima el plazo real (hasta 30 días de diferencia). Documentado, pero conviene vigilar que no se lea como precisión.
8. **Un único punto de corte responsive** y sin pruebas de teclado/lector de pantalla. Hay 49 atributos ARIA y los botones son nativos; falta comprobación real (Lighthouse/axe).
9. **Documentación sin estado.** `ROADMAP.md` no marca qué fases están hechas; la spec aún dice Chart.js (decidimos SVG propio) y sección 16 menciona «tipos generados».

**Baja**
10. Sin `LICENSE`. Sin cabecera de licencias de las tipografías (Newsreader e Instrument Sans son OFL, hay que citarlas).
11. Ficheros grandes del front (`Operaciones.tsx` 311 líneas, `Inicio.tsx` 287): aceptables, pero conviene extraer el formulario de alta de instrumento.
12. Logo aún provisional en PNG (pendiente SVG).

## 4. Calidad: lo que está bien

- Paquetes por dominio, validación en un solo sitio por entidad, errores con cuerpo uniforme y códigos estables.
- Pruebas de cálculo con valores resueltos a mano y comparación contra casos límite (series vacías, horizontes sin datos, ventanas insuficientes).
- Núcleo de análisis sin Spring (`ScenarioCalculator`, `PriceSeries`…), por eso se puede probar sin base de datos.
- CI con tres trabajos independientes; recolector probado contra PostgreSQL real con esquema por prueba.
- Historial de git limpio y autoría coherente.
- Front sin dependencias de gráficos, bundle pequeño, accesible por teclado en botones y formularios, reglas de diseño respetadas (sin verde/rojo, signos en texto, raya larga para dato ausente).

## 5. Orden recomendado

1. Sembrar catálogo (migración V2 o comando de carga) y alternativa por defecto.
2. Generar tipos desde OpenAPI en CI.
3. Pruebas del formulario de Operaciones y de Ajustes.
4. Etapa 6 (demo): cartera ficticia, exportador con guarda, `StaticSource`, validación de JSON, Pages, Swagger estático.
5. Etapa 7: README ES/EN, `LICENSE`, aviso legal definitivo, tema oscuro y móvil.
