import { useMemo } from 'react'
import { eur, months as monthsText } from '../../lib/format.ts'
import { linePath, linear, niceTicks } from '../../lib/scale.ts'
import { useWidth } from '../../lib/useWidth.ts'
import { ChartTip, type Tip } from './ChartTip.tsx'
import { useCursor } from './useCursor.ts'

export interface AlternativeSeries {
  id: string
  label: string
  /** Valor en euros a 0, 1, 3 y 12 meses; los plazos sin dato no aparecen. */
  points: { month: number; value: number }[]
  own?: boolean
  color: string
}

interface Props {
  series: AlternativeSeries[]
  capital: number
  description: string
  height?: number
}

const MARGIN = { top: 14, right: 150, bottom: 28, left: 66 }
const AXIS_MONTHS: [number, string][] = [[0, '0'], [1, '1 m'], [3, '3 m'], [6, '6 m'], [9, '9 m'], [12, '12 m']]
/** Por debajo de este ancho los rótulos del extremo no caben y pasan a una leyenda bajo el gráfico. */
const LEGEND_BELOW = 540

/**
 * Valor de la misma inversión en tu activo y en las alternativas, a 0, 1, 3 y 12 meses. Solo hay datos en esos
 * plazos: las líneas unen esos puntos. La línea discontinua es lo que pagaste.
 */
export function AlternativesChart({ series, capital, description, height = 330 }: Props) {
  const [ref, width] = useWidth<HTMLDivElement>()
  const narrow = width > 0 && width < LEGEND_BELOW
  const right = narrow ? 14 : MARGIN.right

  const geometry = useMemo(() => {
    const values = series.flatMap((s) => s.points.map((p) => p.value)).concat(capital)
    if (width === 0 || values.length === 0) return null
    const ticks = niceTicks(Math.min(...values), Math.max(...values), 5)
    const x = linear(0, 12, MARGIN.left, width - right)
    const y = linear(ticks[0], ticks[ticks.length - 1], height - MARGIN.bottom, MARGIN.top)
    const ends = series.filter((s) => s.points.length > 0).map((s) => {
      const last = s.points[s.points.length - 1]
      return { s, x: x(last.month), y: y(last.value), value: last.value }
    }).sort((a, b) => a.y - b.y)
    // Las etiquetas del extremo no se pisan: separación mínima de 16 px.
    const labelY: number[] = []
    ends.forEach((e, i) => labelY.push(i === 0 ? e.y : Math.max(e.y, labelY[i - 1] + 16)))
    const stops = [...new Set(series.flatMap((s) => s.points.map((p) => p.month)))].sort((a, b) => a - b)
    return { ticks, x, y, ends, labelY, stops, xs: stops.map(x) }
  }, [series, capital, width, height, right])

  const cursor = useCursor(geometry?.xs ?? [])
  let tip: Tip | null = null
  if (geometry && cursor.index !== null) {
    const month = geometry.stops[cursor.index]
    const rows = series
      .flatMap((s) => {
        const point = s.points.find((p) => p.month === month)
        return point ? [{ label: s.label, color: s.color, sort: point.value, value: eur(point.value) }] : []
      })
      .sort((a, b) => b.sort - a.sort)
    tip = { x: geometry.xs[cursor.index], title: month === 0 ? 'El día de la compra' : `A ${monthsText(month)}`, rows }
  }

  return (
    <>
      <div ref={ref} className="chart" style={{ height }} {...cursor.pointer}>
        {geometry && (
          <>
            <svg width={width} height={height} role="img" aria-label={description} className="chart-surface" {...cursor.keyboard}>
              {geometry.ticks.map((tick) => (
                <g key={tick}>
                  <line x1={MARGIN.left} x2={width - right} y1={geometry.y(tick)} y2={geometry.y(tick)} stroke="var(--grid)" />
                  <text x={MARGIN.left - 10} y={geometry.y(tick)} dy="0.32em" textAnchor="end" className="axis">{eur(tick, { round: true })}</text>
                </g>
              ))}
              {AXIS_MONTHS.map(([month, label]) => (
                <text key={month} x={geometry.x(month)} y={height - 6} textAnchor={month === 12 ? 'end' : 'middle'} className="axis">{label}</text>
              ))}
              <line
                x1={geometry.x(0)} x2={geometry.x(12)} y1={geometry.y(capital)} y2={geometry.y(capital)}
                stroke="var(--cost)" strokeWidth={1.6} strokeDasharray="6 5"
              />
              {cursor.index !== null && (
                <line x1={geometry.xs[cursor.index]} x2={geometry.xs[cursor.index]} y1={MARGIN.top} y2={height - MARGIN.bottom} className="cursor-line" />
              )}
              {[...series].sort((a, b) => Number(a.own ?? false) - Number(b.own ?? false)).map((s) => (
                <g key={s.id}>
                  <path
                    d={linePath(s.points.map((p) => [geometry.x(p.month), geometry.y(p.value)] as const))}
                    fill="none" stroke={s.color} strokeWidth={s.own ? 3.2 : 2} strokeLinejoin="round" strokeLinecap="round"
                  />
                  {s.points.map((p) => (
                    <circle key={p.month} cx={geometry.x(p.month)} cy={geometry.y(p.value)} r={s.own ? 4 : 3} fill={s.color} stroke="var(--paper)" strokeWidth={1.5} />
                  ))}
                </g>
              ))}
              {!narrow && geometry.ends.map((e, i) => (
                <text key={e.s.id} x={e.x + 10} y={geometry.labelY[i]} dy="0.32em" className={`end-label${e.s.own ? ' own' : ''}`}>
                  {e.s.label} {eur(e.value, { round: true })}
                </text>
              ))}
            </svg>
            <ChartTip tip={tip} width={width} />
          </>
        )}
      </div>
      {narrow && (
        <ul className="chart-legend">
          {series.map((s) => (
            <li key={s.id}>
              <span className="key" style={{ background: s.color }} aria-hidden="true" />
              {s.label}{s.own ? ' (tu compra)' : ''}
            </li>
          ))}
        </ul>
      )}
    </>
  )
}
