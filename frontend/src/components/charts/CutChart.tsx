import { useMemo } from 'react'
import { axisDate, date as formatDate, longDate, price, quantity, signedPct } from '../../lib/format.ts'
import { addMonths } from '../../lib/dates.ts'
import { dayNumber, linePath, linear, niceTicks } from '../../lib/scale.ts'
import { useWidth } from '../../lib/useWidth.ts'
import { ChartTip, type Tip } from './ChartTip.tsx'
import { useCursor } from './useCursor.ts'

export interface CutPoint {
  date: string
  close: number
}

interface Props {
  points: CutPoint[]
  /** Día de la operación: la línea vertical del Corte. */
  cutDate: string
  /** Otras operaciones del mismo activo, como círculos pequeños. */
  otherDates?: string[]
  /** Marcas sobre el eje a 1, 3 y 12 meses de la operación (Análisis). */
  horizons?: { label: string; date: string }[]
  description: string
  height?: number
}

/** Márgenes iguales a izquierda y derecha: así el día de la operación cae justo en el centro. */
const MARGIN = { top: 10, right: 48, bottom: 24, left: 48 }
/** Huecos sin datos más anchos que esto (en días) se rotulan. */
const GAP_DAYS = 25

/**
 * El Corte (design.md, 7.7): precio del activo con la operación en el centro y un año a cada lado. Antes, en gris
 * azulado sobre una zona ocre suave; después, en tinta. Lo que aún no ha pasado se queda en blanco, a propósito.
 */
export function CutChart({ points, cutDate, otherDates = [], horizons = [], description, height = 230 }: Props) {
  const [ref, width] = useWidth<HTMLDivElement>()

  const geometry = useMemo(() => {
    const start = addMonths(cutDate, -12)
    const end = addMonths(cutDate, 12)
    const shown = points.filter((p) => p.date >= start && p.date <= end)
    if (shown.length < 2 || width === 0) return null
    const ticks = niceTicks(Math.min(...shown.map((p) => p.close)), Math.max(...shown.map((p) => p.close)), 4)
    const x = linear(dayNumber(start), dayNumber(end), MARGIN.left, width - MARGIN.right)
    const y = linear(ticks[0], ticks[ticks.length - 1], height - MARGIN.bottom, MARGIN.top)
    const xy = (p: CutPoint) => [x(dayNumber(p.date)), y(p.close)] as const
    const before = shown.filter((p) => p.date <= cutDate).map(xy)
    // El tramo posterior arranca en el último punto anterior para que las dos líneas se toquen.
    const firstAfter = shown.findIndex((p) => p.date > cutDate)
    const after = (firstAfter <= 0 ? [] : shown.slice(firstAfter - 1)).map(xy)
    const cutX = x(dayNumber(cutDate))
    const atCut = [...shown].reverse().find((p) => p.date <= cutDate) ?? null
    const spot = (iso: string) => {
      const point = [...shown].reverse().find((p) => p.date <= iso)
      return point === undefined || iso < start || iso > end ? null : ([x(dayNumber(iso)), y(point.close)] as const)
    }
    const missingBefore = dayNumber(shown[0].date) - dayNumber(start) > GAP_DAYS
    const missingAfter = dayNumber(end) - dayNumber(shown[shown.length - 1].date) > GAP_DAYS
    return {
      shown, start, end, ticks, x, y, before, after, cutX, atCut, spot,
      gapBefore: missingBefore ? { from: MARGIN.left, to: x(dayNumber(shown[0].date)) } : null,
      gapAfter: missingAfter ? { from: x(dayNumber(shown[shown.length - 1].date)), to: width - MARGIN.right } : null,
      xs: shown.map((p) => x(dayNumber(p.date))),
    }
  }, [points, cutDate, width, height])

  const cursor = useCursor(geometry?.xs ?? [])
  let tip: Tip | null = null
  if (geometry && cursor.index !== null) {
    const at = geometry.shown[cursor.index]
    const rows = [{ label: 'Cierre', value: `${price(at.close)} €` }]
    if (geometry.atCut && at.date !== geometry.atCut.date) {
      rows.push({ label: 'Frente al día de la operación', value: signedPct(at.close / geometry.atCut.close - 1) })
    }
    tip = { x: geometry.xs[cursor.index], title: longDate(at.date), rows }
  }

  const baseline = height - MARGIN.bottom
  const gapLabelY = MARGIN.top + (baseline - MARGIN.top) / 2

  return (
    <div ref={ref} className="chart" style={{ height }} {...cursor.pointer}>
      {geometry === null ? null : (
        <>
          <svg width={width} height={height} role="img" aria-label={description} className="chart-surface" {...cursor.keyboard}>
            <rect x={MARGIN.left} y={MARGIN.top} width={Math.max(0, geometry.cutX - MARGIN.left)} height={baseline - MARGIN.top} fill="var(--ochre-wash)" />
            {geometry.ticks.map((tick) => (
              <g key={tick}>
                <line x1={MARGIN.left} x2={width - MARGIN.right} y1={geometry.y(tick)} y2={geometry.y(tick)} stroke="var(--grid)" strokeWidth={1} />
                <text x={MARGIN.left - 8} y={geometry.y(tick)} dy="0.32em" textAnchor="end" className="axis">{quantity(tick)} €</text>
              </g>
            ))}
            <line x1={geometry.cutX} x2={geometry.cutX} y1={MARGIN.top} y2={height} stroke="var(--ochre)" strokeWidth={1.5} />
            <text x={MARGIN.left} y={height - 6} className="axis">{axisDate(geometry.start)}</text>
            <text x={geometry.cutX} y={height - 6} textAnchor="middle" className="axis halo">{formatDate(cutDate)}</text>
            <text x={width - MARGIN.right} y={height - 6} textAnchor="end" className="axis">{axisDate(geometry.end)}</text>
            {geometry.gapBefore && geometry.gapBefore.to - geometry.gapBefore.from > 92 && (
              <text x={(geometry.gapBefore.from + geometry.gapBefore.to) / 2} y={gapLabelY} textAnchor="middle" className="cut-label">Sin histórico</text>
            )}
            {geometry.gapAfter && geometry.gapAfter.to - geometry.gapAfter.from > 112 && (
              <text x={(geometry.gapAfter.from + geometry.gapAfter.to) / 2} y={gapLabelY} textAnchor="middle" className="cut-label">Aún no ha pasado</text>
            )}
            <path d={linePath(geometry.before)} fill="none" stroke="var(--cost)" strokeWidth={2} strokeLinejoin="round" />
            <path d={linePath(geometry.after)} fill="none" stroke="var(--ink)" strokeWidth={2} strokeLinejoin="round" />
            {otherDates.map((iso) => {
              const spot = geometry.spot(iso)
              return spot === null ? null : <circle key={iso} cx={spot[0]} cy={spot[1]} r={3.5} fill="var(--paper)" stroke="var(--ink)" strokeWidth={1.5} />
            })}
            {geometry.atCut && <circle cx={geometry.cutX} cy={geometry.y(geometry.atCut.close)} r={6.5} fill="var(--ochre)" stroke="var(--ink)" strokeWidth={2} />}
            {horizons.filter((h) => h.date >= geometry.start && h.date <= geometry.end).map((h, i, all) => {
              const at = geometry.x(dayNumber(h.date))
              const edge = at > width - MARGIN.right - 14
              // En pantallas estrechas «1 m» y «3 m» se pisan: se deja la marca y se rotula solo el segundo.
              const crowded = i + 1 < all.length && geometry.x(dayNumber(all[i + 1].date)) - at < 30
              return (
                <g key={h.label}>
                  <line x1={at} x2={at} y1={baseline - 6} y2={baseline} stroke="var(--ink)" strokeWidth={1.5} />
                  {!crowded && <text x={at} y={baseline - 11} textAnchor={edge ? 'end' : 'middle'} className="axis">{h.label}</text>}
                </g>
              )
            })}
            <text x={MARGIN.left + 8} y={MARGIN.top + 16} className="cut-label">Antes</text>
            <text x={width - MARGIN.right - 8} y={MARGIN.top + 16} textAnchor="end" className="cut-label">Después</text>
            {cursor.index !== null && (
              <>
                <line x1={geometry.xs[cursor.index]} x2={geometry.xs[cursor.index]} y1={MARGIN.top} y2={baseline} className="cursor-line" />
                <circle cx={geometry.xs[cursor.index]} cy={geometry.y(geometry.shown[cursor.index].close)} r={4} fill="var(--ink)" stroke="var(--paper)" strokeWidth={2} />
              </>
            )}
          </svg>
          <ChartTip tip={tip} width={width} />
        </>
      )}
    </div>
  )
}
