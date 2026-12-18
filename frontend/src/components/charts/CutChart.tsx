import { useMemo } from 'react'
import { axisDate, date as formatDate, plain } from '../../lib/format.ts'
import { dayNumber, linePath, linear, niceTicks } from '../../lib/scale.ts'
import { useWidth } from '../../lib/useWidth.ts'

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

const MARGIN = { top: 10, right: 12, bottom: 24, left: 44 }

/**
 * El Corte (design.md, 7.7): precio del activo con la operación en el centro. Antes, en gris azulado y sobre una
 * zona ocre suave; después, en tinta. Una línea ocre vertical marca el día de la operación.
 */
export function CutChart({ points, cutDate, otherDates = [], horizons = [], description, height = 230 }: Props) {
  const [ref, width] = useWidth<HTMLDivElement>()

  const geometry = useMemo(() => {
    if (points.length < 2 || width === 0) return null
    const ticks = niceTicks(Math.min(...points.map((p) => p.close)), Math.max(...points.map((p) => p.close)), 4)
    const x = linear(dayNumber(points[0].date), dayNumber(points[points.length - 1].date), MARGIN.left, width - MARGIN.right)
    const y = linear(ticks[0], ticks[ticks.length - 1], height - MARGIN.bottom, MARGIN.top)
    const xy = (p: CutPoint) => [x(dayNumber(p.date)), y(p.close)] as const
    const before = points.filter((p) => p.date <= cutDate).map(xy)
    // El tramo posterior arranca en el último punto anterior para que las dos líneas se toquen.
    const firstAfter = points.findIndex((p) => p.date > cutDate)
    const after = (firstAfter <= 0 ? [] : points.slice(firstAfter - 1)).map(xy)
    const cutX = x(dayNumber(cutDate))
    const atCut = [...points].reverse().find((p) => p.date <= cutDate)
    const dot = (iso: string) => {
      const point = [...points].reverse().find((p) => p.date <= iso)
      return point === undefined ? null : ([x(dayNumber(iso)), y(point.close)] as const)
    }
    return { ticks, x, y, before, after, cutX, cutY: atCut ? y(atCut.close) : null, dot }
  }, [points, cutDate, width, height])

  return (
    <div ref={ref} className="chart" style={{ height }}>
      {geometry === null ? null : (
        <svg width={width} height={height} role="img" aria-label={description}>
          <rect x={MARGIN.left} y={MARGIN.top} width={Math.max(0, geometry.cutX - MARGIN.left)} height={height - MARGIN.top - MARGIN.bottom} fill="var(--ochre-wash)" />
          {geometry.ticks.map((tick) => (
            <g key={tick}>
              <line x1={MARGIN.left} x2={width - MARGIN.right} y1={geometry.y(tick)} y2={geometry.y(tick)} stroke="var(--grid)" strokeWidth={1} />
              <text x={MARGIN.left - 8} y={geometry.y(tick)} dy="0.32em" textAnchor="end" className="axis">{plain(tick, 0)}</text>
            </g>
          ))}
          {[points[0].date, cutDate, points[points.length - 1].date].map((iso, i) => (
            <text key={iso} x={geometry.x(dayNumber(iso))} y={height - 6} textAnchor={i === 0 ? 'start' : i === 2 ? 'end' : 'middle'} className="axis">
              {i === 1 ? formatDate(iso) : axisDate(iso)}
            </text>
          ))}
          <path d={linePath(geometry.before)} fill="none" stroke="var(--cost)" strokeWidth={2} strokeLinejoin="round" />
          <path d={linePath(geometry.after)} fill="none" stroke="var(--ink)" strokeWidth={2} strokeLinejoin="round" />
          <line x1={geometry.cutX} x2={geometry.cutX} y1={MARGIN.top} y2={height - MARGIN.bottom} stroke="var(--ochre)" strokeWidth={1.5} />
          {otherDates.map((iso) => {
            const spot = geometry.dot(iso)
            return spot === null ? null : <circle key={iso} cx={spot[0]} cy={spot[1]} r={3.5} fill="var(--paper)" stroke="var(--ink)" strokeWidth={1.5} />
          })}
          {geometry.cutY !== null && <circle cx={geometry.cutX} cy={geometry.cutY} r={6} fill="var(--ochre)" stroke="var(--ink)" strokeWidth={1.5} />}
          {horizons.filter((h) => h.date >= points[0].date && h.date <= points[points.length - 1].date).map((h) => (
            <g key={h.label}>
              <line x1={geometry.x(dayNumber(h.date))} x2={geometry.x(dayNumber(h.date))} y1={height - MARGIN.bottom - 6} y2={height - MARGIN.bottom} stroke="var(--ink)" strokeWidth={1.5} />
              <text
                x={Math.min(geometry.x(dayNumber(h.date)), width - MARGIN.right)} y={height - MARGIN.bottom - 12}
                textAnchor={geometry.x(dayNumber(h.date)) > width - MARGIN.right - 14 ? 'end' : 'middle'} className="axis"
              >{h.label}</text>
            </g>
          ))}
          <text x={MARGIN.left + 8} y={MARGIN.top + 16} className="cut-label">Antes</text>
          <text x={width - MARGIN.right - 8} y={horizons.length > 0 ? MARGIN.top + 16 : height - MARGIN.bottom - 10} textAnchor="end" className="cut-label">Después</text>
        </svg>
      )}
    </div>
  )
}
