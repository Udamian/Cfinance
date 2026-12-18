/** Utilidades de escala para los gráficos en SVG. Sin dependencias: son cuatro funciones. */

/** Días desde 1970 para una fecha ISO: sirve de coordenada en el eje del tiempo. */
export function dayNumber(iso: string): number {
  return Math.floor(Date.UTC(Number(iso.slice(0, 4)), Number(iso.slice(5, 7)) - 1, Number(iso.slice(8, 10))) / 86_400_000)
}

export function linear(d0: number, d1: number, r0: number, r1: number): (value: number) => number {
  const span = d1 - d0 || 1
  return (value) => r0 + ((value - d0) * (r1 - r0)) / span
}

/** Marcas "redondas" que cubren [min, max]: 1, 2, 2,5 o 5 por una potencia de diez. */
export function niceTicks(min: number, max: number, count = 5): number[] {
  if (!(max > min)) {
    const pad = Math.abs(min) * 0.05 || 1
    return niceTicks(min - pad, max + pad, count)
  }
  const raw = (max - min) / Math.max(1, count - 1)
  const magnitude = 10 ** Math.floor(Math.log10(raw))
  const step = [1, 2, 2.5, 5, 10].map((m) => m * magnitude).find((s) => s >= raw) ?? 10 * magnitude
  const first = Math.floor(min / step) * step
  const ticks: number[] = []
  for (let i = 0; ; i++) {
    const value = Number((first + i * step).toPrecision(12))
    ticks.push(value)
    if (value >= max - step * 1e-9) break
  }
  return ticks
}

/** `M x y L x y …` para una serie de puntos ya escalados. */
export function linePath(points: ReadonlyArray<readonly [number, number]>): string {
  return points.map(([x, y], i) => `${i === 0 ? 'M' : 'L'}${x.toFixed(1)} ${y.toFixed(1)}`).join(' ')
}

/** Igual, pero escalonado: el valor cambia en el instante del dato (el coste cambia con cada aportación). */
export function stepPath(points: ReadonlyArray<readonly [number, number]>): string {
  return points
    .map(([x, y], i) => (i === 0 ? `M${x.toFixed(1)} ${y.toFixed(1)}` : `L${x.toFixed(1)} ${points[i - 1][1].toFixed(1)} L${x.toFixed(1)} ${y.toFixed(1)}`))
    .join(' ')
}

/** `count` posiciones repartidas de forma pareja entre 0 y length - 1 (para las fechas del eje). */
export function evenIndexes(length: number, count: number): number[] {
  if (length <= 1) return [0]
  const n = Math.min(count, length)
  return Array.from({ length: n }, (_, i) => Math.round((i * (length - 1)) / (n - 1 || 1)))
}
