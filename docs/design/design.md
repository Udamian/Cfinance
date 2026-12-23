# CFinance · design.md

Sistema visual del proyecto CFinance. Resume la estética, la identidad, la paleta, la tipografía y los componentes del diseño ganador de la fase 1 (**Guarda**: jaspeado de cabecera y tarjeta del patrimonio).

- **Estado:** fase 1 (diseño visual) cerrada. Este documento describe el diseño; no es código de la aplicación.
- **Fuente:** el cuadro `F1Guarda` de la página "Ronda final" del lienzo de diseño (1280 × 800 px, pantalla de inicio).
- **Datos del diseño:** la cartera mostrada es ficticia y los precios son inventados. Eso es parte del diseño: toda la demo pública debe seguir siéndolo.
- **Logo:** el logo real es la "C" de cuatro colores de Damián, que hace de C en "CFinance". No está incluido en este paquete. Las capturas locales usaban una C azul provisional.

---

## 1. Identidad en una frase

> Un cuaderno de cuentas encuadernado a mano: papel casi blanco, tinta azul noche, un solo jaspeado de guarda de libro como firma, y números grandes y tranquilos.

**Tono:** serio, elegante, sereno. Nunca cómico, nunca "app de trading". La interfaz informa y no aconseja.

**Firma visual (lo que hace reconocible a CFinance):**
1. **El jaspeado** de la cabecera, como la guarda de un libro antiguo. Es el único elemento decorativo y aparece una sola vez por pantalla.
2. **La tarjeta del patrimonio**: una placa tipo *ex libris* (papel, marco ocre fino) que flota sobre el jaspeado y lleva la cifra grande.
3. **El Corte**: el panel "antes / después" de cada compra, con una línea vertical en el día de la operación. Es el diferenciador del producto y es el elemento de datos más característico.

---

## 2. Principios

1. **La interfaz no sugiere consejo.** No hay verdes ni rojos como veredicto de "bueno" o "malo". El signo (`+`, `−`) va en el texto, no en el color.
2. **El color vive en los datos y en la selección, no en el cromo.** Fuera del jaspeado, la pantalla es papel y tinta.
3. **Una sola cosa decorativa por pantalla:** el jaspeado. Nada de degradados, sombras, vidrio, iconos en cuadrados de color ni ilustraciones.
4. **Las cifras son tipografía, no tarjetas.** Los totales se muestran como texto grande, no dentro de cajas de KPI.
5. **Superficies planas.** Sin sombras de elevación. La separación se hace con espacio, tono de fondo y líneas de 1 px solo donde hay tablas.
6. **Siempre visibles:** el aviso legal y la fecha de los datos (en todas las pantallas), y la etiqueta de cartera ficticia en la demo.
7. **Cada pantalla responde a una pregunta y muestra un hallazgo.** En Inicio: "¿cómo va mi cartera frente a lo que me costó y cómo me fue en cada compra?".

---

## 3. Paleta

### Tokens

| Token | Hex | Uso |
|---|---|---|
| `--paper` | `#FBFBFA` | Fondo de página, de la barra de marca, del menú y de la tarjeta del patrimonio |
| `--ink` | `#141B33` | Texto principal y línea del gráfico del valor |
| `--muted` | `#4E566E` | Texto secundario, ejes, leyendas, subtítulos |
| `--card` | `#E7E9EC` | Fondo de las pestañas de activo, del selector de periodo y de los chips sin seleccionar |
| `--grid` | `#DCDEE4` | Rejilla del gráfico y filas de las tablas (1 px) |
| `--navy` | `#16213F` | Fondo del pie legal. Es la tinta más oscura del jaspeado |
| `--footer-ink` | `#E9E5D6` | Texto sobre el pie |
| `--burgundy` | `#8A2A3B` | **Selección**: pestaña de activo activa, periodo activo, chip de operación activo |
| `--on-burgundy` | `#FFFFFF` | Texto sobre burdeos |
| `--ochre` | `#C4953D` | Marco de la tarjeta, marca seleccionada en el gráfico, línea del Corte, subrayado del menú |
| `--ochre-wash` | `rgba(196,149,61,0.12)` | Zona "Antes" del Corte |
| `--finding` | `#F3ECDD` | Franja "Lo más llamativo" |
| `--cost` | `#8F95AA` | Línea discontinua del coste y tramo "antes" del Corte |
| `--area` | `rgba(22,33,63,0.07)` | Relleno bajo la línea del valor |

Paleta de series (comparador y reparto, en este orden): `#1F3563`, `#008C7E`, `#B07D1F`, `#A33048`, `#7E5DB8`. Sustituye a la del diseño original, que no superaba las comprobaciones de luminosidad y saturación para daltonismo. La primera serie es «tu compra» y se dibuja más gruesa.

### Tema oscuro

El mismo sistema sobre azul marino. Sigue al sistema operativo salvo que se elija otro (botón de la cabecera o Ajustes › Apariencia).

| Token | Claro | Oscuro |
|---|---|---|
| `paper` | `#FBFBFA` | `#10162A` |
| `ink` | `#141B33` | `#ECE9DF` |
| `muted` | `#4E566E` | `#A9B0C6` |
| `card` | `#E7E9EC` | `#1B2340` |
| `grid` | `#DCDEE4` | `#2D3759` |
| `navy` | `#16213F` | `#090D1A` |
| `burgundy` (fondo de selección) | `#8A2A3B` | `#9E3247` |
| `accent-text` (burdeos como texto) | `#8A2A3B` | `#EE96A6` |
| `finding` | `#F3ECDD` | `#292A38` |
| `cost` | `#8F95AA` | `#737C9E` |
| Series 1 a 5 | ver arriba | `#9FB8EE`, `#27B0A6`, `#B58B22`, `#C9546F`, `#9C80DA` |

El jaspeado se atenúa (`brightness(.72) saturate(.85)`). El ocre no cambia.

### Paleta del jaspeado

Tinta `#16213F` · azul `#1F3563` · burdeos `#8A2A3B` · ocre `#C4953D` · hueso `#E9E5D9` · mar `#4F7F7C`.

### Reparto de color

Aproximadamente: 85 % papel y tinta, 10–12 % jaspeado y pie (sobre todo la cabecera), menos del 3 % color de datos y selección.

### Contrastes medidos (WCAG)

| Par | Ratio | Uso permitido |
|---|---|---|
| `ink` sobre `paper` | 16,4 : 1 | Todo el texto |
| `muted` sobre `paper` | 7,0 : 1 | Texto secundario |
| `muted` sobre `card` | 6,0 : 1 | Texto secundario sobre pestañas |
| blanco sobre `burgundy` | 8,5 : 1 | Elementos seleccionados |
| `footer-ink` sobre `navy` | 12,6 : 1 | Pie legal |
| `burgundy` sobre `paper` | 8,2 : 1 | Se puede usar como texto |
| **`ochre` sobre `paper`** | **2,6 : 1** | **Nunca para texto.** Solo líneas, marcos y relleno de marcas con borde oscuro |
| **`cost` sobre `paper`** | **2,9 : 1** | **Nunca para texto.** Solo la línea discontinua del coste |

---

## 4. Tipografía

| Rol | Familia | Pesos |
|---|---|---|
| Cifras grandes, títulos, importes de las pestañas, texto del motivo | **Newsreader** (serif) | 300, 400, 400 cursiva |
| Interfaz: menú, etiquetas, tablas, botones, aviso legal | **Instrument Sans** (sans) | 400, 600 |

Se cargan desde Google Fonts. En la demo estática conviene autoalojarlas para no depender de la red.

### Escala usada en la pantalla de inicio

| Elemento | Tamaño | Detalle |
|---|---|---|
| Patrimonio total | 82 px | Newsreader 300, interlineado 1,05, tracking −0,02 em, una sola línea |
| Etiqueta del patrimonio | 17 px | Newsreader cursiva 400 |
| Título de sección ("Valor frente a lo que te costó") | 22 px | Newsreader 400 |
| Título del Corte ("Compra del 08/04/2025 · VUAA") | 20 px | Newsreader 400 |
| Importe en cada pestaña de activo | 20 px | Newsreader 400 |
| Motivo del usuario | 16 px | Newsreader 400, interlineado 1,35 |
| Logotipo "Finance" | 26 px | Newsreader 400 |
| Menú, subtítulos, cifras de resumen | 13 px | Instrument Sans |
| Etiquetas de pestaña, botones, tablas | 12–12,5 px | Instrument Sans (el código del activo en 600) |
| Ejes del gráfico, leyenda, chips | 12 px | Instrument Sans |
| Aviso legal | 11 px | Instrument Sans, interlineado 1,4 |

**Reglas**
- Todas las cifras usan `font-variant-numeric: tabular-nums` para que las columnas no bailen.
- Texto en frase normal (sentence case). No se usan mayúsculas con tracking como etiqueta.
- Tamaño mínimo de texto: 11 px, solo para el aviso legal. Datos y etiquetas, 12–13 px.
- El menú y las etiquetas no van en negrita; la negrita (600) se reserva para códigos de activo y para cifras dentro de una frase.

---

## 5. El jaspeado

**Qué es:** un papel jaspeado "francés" generado matemáticamente (gotas de tinta, peine y vórtices) con la paleta de la identidad. Se usa como guarda de la cabecera.

**Cómo se muestra**
- Banda a todo el ancho, **292 px de alto** en el cuadro de 1280 px (`object-fit: cover`), pegada al borde superior.
- Imagen de origen 1920 × 990 px, JPEG calidad ~82.
- Animación opcional muy lenta: `scale(1) → scale(1.09)` en 28 s, `ease-in-out`, alternada, con `transform-origin: 40% 45%`. Se desactiva con `prefers-reduced-motion`.
- Sobre el jaspeado solo se colocan **placas de papel** (marca, menú, tarjeta del patrimonio). **Nunca** texto ni datos directamente sobre él.

**Cómo se genera** (script `assets/marble.py`, usa NumPy y Pillow):

```python
CL = ['#16213F', '#1F3563', '#8A2A3B', '#C4953D', '#E9E5D9', '#4F7F7C']
curls = [(190,170,3.4,62),(470,470,-3.2,58),(720,150,3.0,52),(1010,430,-3.6,70),
         (1190,110,3.0,50),(80,540,-2.8,48),(860,600,2.6,44)]
ops = [('gel',0,1,170,30,170,34), ('comb',0,-1,46,0,40,8), ('wave',20,520,0.7,'y')] \
      + [('vortex',x,y,a,l) for x,y,a,l in curls]
render(1280, 660, ops, bands(31,[3.4,3,1.8,1.3,1.2,1.6],5,30), CL,
       'guarda.jpg', ss=3, out=(1920,990), q=82)
```

La imagen ya generada está en `assets/guarda.jpg`. En la demo pública se sirve como archivo estático.

---

## 6. Estructura de la pantalla de inicio (1280 × 800, sin scroll)

Márgenes laterales de **40 px**. Todo se mide desde el borde del cuadro.

```
y   0  ┌───────────────── banda jaspeada (292 px) ─────────────────┐
y  22  │ [Placa marca]                         [Placa menú]        │
y  86  │          ┌── tarjeta del patrimonio (x 210–1070) ──┐      │
y 262  └──────────┴──── 6 pestañas de activo (sobresalen) ──┴─────┘
y 376    Evolución (x 40, ancho 690)      │  Corte (x 758 → 1240)
         + leyenda + chips de operación   │  título, motivo, gráfico,
         + franja "Lo más llamativo"      │  dos tablas de hechos
y 750  ▓▓▓▓▓▓▓▓▓▓▓▓▓ pie legal (50 px, #16213F) ▓▓▓▓▓▓▓▓▓▓▓▓▓▓▓▓▓
```

- **Jerarquía:** 1) patrimonio total; 2) la tira de activos; 3) la evolución y el Corte, a la par; 4) el hallazgo.
- El menú está **arriba**, en una placa de papel sobre el jaspeado (siete entradas: Inicio, Operaciones, Análisis, Comparador, Escenarios, Efectivo, Ajustes), con el botón de tema al lado.
- Las seis pestañas de activo cruzan el borde inferior del jaspeado: arriba sobre la imagen, abajo sobre el papel.

**Pantallas estrechas**
- Hasta 1000 px las columnas se apilan y la cifra grande baja a 64 px.
- Hasta 760 px el menú pasa a una fila que se desplaza en horizontal.
- Hasta 640 px el margen lateral es de 16 px y las pestañas de activo se desplazan en horizontal.
- Ninguna pantalla se desplaza de lado: las tablas anchas lo hacen dentro de su propia caja.

---

## 7. Componentes

### 7.1 Marca y menú
- **Placa de marca:** fondo `paper`, relleno `6px 20px 6px 12px`. Logo (C de 4 colores) de 32 px + "Finance" en Newsreader 26 px. Sin bordes.
- **Placa de menú:** fondo `paper`, relleno `6px 22px`, separación de 22 px entre entradas, 13 px.
- **Entrada activa:** subrayado ocre de 3 px, a 6 px del texto, del ancho exacto de la etiqueta. Las demás, sin subrayado. Al pasar el ratón, subrayado de texto con `text-underline-offset: 5px`.

### 7.2 Tarjeta del patrimonio (*ex libris*)
- Placa exterior `paper` con relleno de 8 px.
- Interior con **marco ocre de 1 px** (`outline: 1px solid #C4953D; outline-offset: -1px`), relleno `16px 32px 18px`.
- Dos columnas: a la izquierda la etiqueta ("Patrimonio a 4 de diciembre de 2026", Newsreader cursiva 17 px) y la cifra (82 px); a la derecha cuatro líneas de resumen de 13 px, con el importe en 600: *Invertido hoy vale*, *Te costó*, *Diferencia*, *En efectivo*.
- La cifra entra con la animación de aparición (ver 8).

### 7.3 Pestañas de activo (selector)
- Seis pestañas en una rejilla de 6 columnas, separación de 8 px: **Inversiones, VUAA, EXUS, IUSN, EUNL, Efectivo**.
- Cada una: relleno `10px 12px`, tres líneas: código (12,5 px, 600) y variación a la derecha; mini-gráfico de 20 px de alto con trazo de 1,6 px (`currentColor`); importe en Newsreader 20 px.
- **Normal:** fondo `card`, texto `ink`. **Seleccionada:** fondo `burgundy`, texto blanco.
- Efectivo muestra "2 % TAE" en lugar de variación.
- Al pasar el ratón: sube 4 px (ver 8). Cada pestaña es un `button` con `aria-pressed`.

### 7.4 Selector de periodo
- Grupo de tres botones: **6 meses · 1 año · Todo**, dentro de un contenedor `card` con 3 px de relleno.
- Botón: 32 px de alto, relleno horizontal de 14 px, 12,5 px, sin salto de línea. Activo: `burgundy` + blanco. Inactivo: transparente.

### 7.5 Gráfico de evolución ("Valor frente a lo que te costó")
- Línea del **valor**: `ink`, 2,6 px, tramos rectos (sin suavizar), uniones redondeadas.
- Línea del **coste acumulado**: `cost`, 1,6 px, discontinua `6 5`, **escalonada** (cambia en cada aportación).
- Relleno bajo el valor: `area`.
- Rejilla horizontal: 4–5 líneas de 1 px en `grid`, con valores en el eje izquierdo (12 px, `muted`) y seis fechas abajo ("ene 25 … dic 26").
- **Marcas de operación:** círculo de 11 px con borde de 2,5 px `ink` y relleno `paper` para compras; **rombo** (cuadrado girado 45°) para ventas. La operación seleccionada se rellena de **ocre**. Área táctil de 32 px.
- Un solo color de dato (la tinta). Sin leyenda en el gráfico; la explicación va en una línea debajo: "Línea continua: valor. Discontinua: coste. Círculos: compras. Rombo: venta."
- Cabecera del gráfico: título (22 px) + una línea con el valor, la ganancia en euros y el porcentaje sobre el coste.

### 7.6 Chips de operación
- Siete chips en fila, separación de 4 px, mismo ancho (`flex: 1`). Cada uno: código en 600 y fecha (`14/01/2025`) debajo; si es venta, la palabra "venta" tras el código.
- Relleno `7px 9px`, 12 px. **Normal:** transparente. **Seleccionado:** `burgundy` + blanco.
- Seleccionar un chip equivale a pulsar su marca en el gráfico.

### 7.7 El Corte (panel antes / después)
Es el componente que define el producto. Tiene, de arriba abajo:
1. **Título** ("Compra del 08/04/2025 · VUAA", Newsreader 20 px) y debajo el detalle ("1.500 € a 89,00 € por participación", 12,5 px `muted`).
2. **El motivo del usuario** entre comillas latinas «…», en Newsreader 16 px, seguido de la etiqueta pequeña "tu motivo" en `muted`.
3. **Gráfico del activo** (precio): tramo anterior a la operación en `cost` (gris azulado), tramo posterior en `ink`. Zona "Antes" con fondo `ochre-wash`; **línea vertical ocre** en el día de la operación; punto ocre grande en la operación y círculos pequeños en otras operaciones del mismo activo. Etiquetas "Antes" y "Después" en Newsreader 14 px, esquinas superior izquierda e inferior derecha de la zona.
4. **Dos tablas de hechos**, en dos columnas con 22 px de separación:
   - *Lo que se sabía ese día*: frente al máximo de 12 meses, frente a la media de 12 meses, posición en el rango del año ("0 de 100").
   - *Lo que pasó después*: a 1 mes, a 3 meses, a 12 meses, peor caída en el año siguiente.
   - Filas de 12,5 px con línea inferior de 1 px `grid`; etiqueta en `muted`, valor en 600 y sin salto de línea.
- Las cifras relativas siempre dicen su base ("frente al máximo de 12 meses").
- Sin adjetivos: el panel describe, no valora.

### 7.8 Franja de hallazgo
- Fondo `finding` (`#F3ECDD`), relleno `7px 10px`, 13 px.
- Formato: **"Lo más llamativo:"** en negrita + una frase con datos. Solo un hallazgo por pantalla.
- Ejemplo: "La compra de VUAA del 14/10/2025 entró a un 0,3 % de su máximo de 12 meses."

### 7.9 Botones
- El sistema no usa botones decorativos. Los botones son: pestañas de activo, periodo, chips y marcas del gráfico (todos con estado seleccionado en burdeos).
- Botón de acción (p. ej. "Revisar mis compras"): plano, fondo `burgundy`, texto blanco, 13 px en 600, 36–48 px de alto, esquinas rectas, sin sombra ni borde.
- Foco de teclado: contorno de 2 px visible en `ochre` con separación de 2 px (debe añadirse en la implementación; los prototipos usan el contorno del navegador).

### 7.10 Pie legal
- Franja de fondo `navy`, texto `footer-ink`, 11 px, relleno horizontal de 40 px, 50 px de alto en el cuadro (más alto en páginas con scroll).
- Izquierda, el aviso completo; derecha, "Datos a 04/12/2026 · Cierre diario" y "Cartera ficticia · precios inventados" (esta segunda línea solo en el diseño y en la demo).
- Texto literal del aviso:

> CFinance es un proyecto de portfolio con fines educativos y demostrativos. No constituye asesoramiento financiero ni una recomendación de compra o venta. Describe lo ocurrido con datos pasados; la rentabilidad pasada no garantiza resultados futuros. La cartera mostrada es ficticia. En este diseño los precios son inventados; la demo usará cierres de Yahoo Finance.

---

## 8. Movimiento

| Efecto | Especificación |
|---|---|
| Aparición de la cifra grande | `opacity 0 → 1` y `translateY(22px) → 0`, 0,8 s, `cubic-bezier(.2,.7,.2,1)`, una vez al cargar |
| Elevación al pasar el ratón (pestañas y chips) | `translateY(-4px)`, 0,18 s `ease` |
| Deriva del jaspeado | `scale 1 → 1,09`, 28 s, alternada, infinita |
| Reducir movimiento | Con `prefers-reduced-motion: reduce` se desactivan las tres |

No hay otras animaciones: ni contadores que suban, ni gráficos que se dibujen solos.

---

## 9. Datos y formatos

- **Idioma:** español de España. Tuteo ("lo que te costó", "tu motivo").
- **Números:** `1.201,38 €`, punto de millar y coma decimal, **siempre con agrupación de millares incluso con 4 cifras**. En `Intl.NumberFormat('es-ES')` hay que pasar `useGrouping: 'always'`; por defecto no agrupa los números de 4 cifras.
- **Importes en euros:** dos decimales (`10.975,77 €`). Sin decimales solo para importes redondos de operación ("1.500 €").
- **Porcentajes:** un decimal, espacio antes del símbolo (`19,8 %`, mejor con espacio fino no separable).
- **Signos:** `+1.815,95 €`, `−0,3 %` (el menos es `−`, U+2212, no el guion). El signo va en el texto; el color no cambia.
- **Fechas:** `14/01/2025` en tablas y chips; "4 de diciembre de 2026" en frases; `ene 25` en el eje.
- **Cierres diarios**, moneda **EUR**, mercado Xetra, ETF de acumulación.
- **Valores vacíos:** una raya `—`, nunca `0` inventado. Historial corto se avisa con una nota ("histórico corto").
- Un dato que se muestra dos veces sale de la misma variable. Los totales son la suma de las partes que se ven: 10.975,77 € invertidos + 3.116,29 € de efectivo = 14.092,06 € de patrimonio.

### Cartera de demostración (referencia)
Patrimonio 14.092,06 € · invertido hoy 10.975,77 € · coste 9.159,82 € · ganancia +1.815,95 € (+19,8 %) · efectivo 3.116,29 € (2 % TAE). Activos: VUAA 6.011,64 €, EXUS 1.201,38 €, IUSN 1.366,96 €, EUNL 2.395,79 €. Siete operaciones entre el 14/01/2025 y el 12/11/2025. Último cierre: 04/12/2026.

---

## 10. Gráficos en la implementación

SVG escrito a mano en React, sin librería de gráficos.

- Línea del valor recta, sin puntos, 2,6 px. Coste escalonado, 1,6 px, discontinuo `6 5`.
- Rejilla solo horizontal en `grid`. Marcas de operación: círculo para compras y rombo para ventas.
- El Corte muestra siempre 12 meses a cada lado, con la línea de la operación en el centro; lo que aún no ha ocurrido se rotula «Aún no ha pasado».
- Todos los gráficos tienen cursor con detalle: al pasar el ratón o el dedo, o con las flechas, Inicio, Fin y Escape.
- El detalle es plano (fondo `paper`, borde de 1 px, sin sombra) y usa los formatos de la sección 9.
- Junto a las cifras: un indicador de posición en el rango del año y una barra desde cero por cada horizonte, todas a la misma escala. La cifra con su signo está siempre escrita al lado.
- Sin animaciones de entrada.

## 11. Accesibilidad

- Contrastes de la tabla 3 (todo el texto ≥ 4,5 : 1). El ocre no lleva texto.
- Todo lo interactivo es un `button` o `a` con nombre accesible. Las marcas del gráfico llevan `aria-label` ("Compra de VUAA el 08/04/2025").
- Estados seleccionados con `aria-pressed`, y además con cambio de color **y** de forma (la marca seleccionada es ocre y más grande), para no depender solo del color.
- Áreas táctiles de al menos 32 px en las marcas del gráfico.
- Respeta `prefers-reduced-motion`.
- El significado de una cifra nunca depende del color: lleva signo y texto.

---

## 12. Lo que no se hace

- Verde y rojo como "bien" y "mal". Ni flechas de colores.
- Palabras que aconsejen: "comprar", "vender" como llamada a la acción, "oportunidad", "recomendado", "mal momento".
- Degradados, sombras, vidrio, desenfoques, esquinas muy redondeadas, iconos en cuadrados de color.
- Más de un jaspeado por pantalla, o datos escritos encima del jaspeado.
- Mayúsculas con espaciado como etiqueta, más de dos familias tipográficas, más de un color de dato en un mismo gráfico.
- Datos personales en la demo pública. Los datos de Yahoo no se guardan en la rama principal. El exportador se niega a exportar una cartera que no sea la demo.

---

## 13. Pantallas del proyecto y cómo aplican este sistema

Del diseño original solo **Inicio** estaba dibujada. Las otras heredan el sistema:

| Pantalla | Pregunta que responde | Cómo se resuelve |
|---|---|---|
| Inicio | ¿Cómo va mi cartera y cómo me fue en cada compra? | Tarjeta del patrimonio, pestañas, evolución y Corte |
| Operaciones | ¿Qué decidí y por qué? | Formulario y «cuaderno»: una entrada por operación, con el motivo en Newsreader |
| Análisis | ¿Qué sabía ese día y qué pasó después? | El Corte a mayor tamaño y la entrada dentro del mes |
| Comparador | ¿Y si hubiera comprado otro activo ese día? | Paleta de series, con la clave de color repetida en la tabla |
| Escenarios | ¿Qué historial tiene un periodo de 12 meses? | Histograma y tabla con el tamaño de la muestra |
| Efectivo | ¿Cuánto tengo en liquidez y cuánto rinde? | Cifras en texto grande, tramos y evolución del saldo |
| Ajustes | ¿Cómo configuro la app? | Formularios planos, apariencia y aviso legal |

En las pantallas interiores el jaspeado es más bajo.

---

## 14. Limitaciones conocidas

- El móvil y el tema oscuro se diseñaron directamente en el código; no hay cuadros en el lienzo.
- Los estados de carga, error y vacío son texto plano, sin dibujos.
- El tamaño del número grande (82 px) está por encima de lo habitual en pantallas de aplicación; es una decisión consciente de identidad.
- Falta una revisión con herramientas de accesibilidad (axe o Lighthouse) y con lector de pantalla.

---

## 15. Contenido de este paquete

| Archivo | Qué es |
|---|---|
| `design.md` | Este documento |
| `tokens.css` | Los tokens de este documento como variables CSS (referencia, no es código de la aplicación) |
| `assets/guarda.jpg` | El jaspeado de cabecera, 1920 × 990 px |
| `assets/marble.py` | Generador del jaspeado (Python, NumPy + Pillow) |
