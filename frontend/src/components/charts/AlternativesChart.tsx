import { useMemo } from 'react'
import { eur } from '../../lib/format.ts'
import { linePath, linear, niceTicks } from '../../lib/scale.ts'
import { useWidth } from '../../lib/useWidth.ts'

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

/**
 * Valor de la misma inversión en tu activo y en las alternativas, a 0, 1, 3 y 12 meses. Solo hay datos en esos
 * plazos: las líneas unen esos puntos. La línea discontinua es lo que pagaste.
 */
export function AlternativesChart({ series, capital, description, height = 330 }: Props) {
  const [ref, width] = useWidth<HTMLDivElement>()

  const geometry = useMemo(() => {
    const values = series.flatMap((s) => s.points.map((p) => p.value)).concat(capital)
    if (width === 0 || values.length === 0) return null
    const ticks = niceTicks(Math.min(...values), Math.max(...values), 5)
    const x = linear(0, 12, MARGIN.left, width - MARGIN.right)
    const y = linear(ticks[0], ticks[ticks.length - 1], height - MARGIN.bottom, MARGIN.top)
    const ends = series.filter((s) => s.points.length > 0).map((s) => {
      const last = s.points[s.points.length - 1]
      return { s, x: x(last.month), y: y(last.value), value: last.value }
    }).sort((a, b) => a.y - b.y)
    // Las etiquetas del extremo no se pisan: separación mínima de 16 px.
    const labelY: number[] = []
    ends.forEach((e, i) => labelY.push(i === 0 ? e.y : Math.max(e.y, labelY[i - 1] + 16)))
    return { ticks, x, y, ends, labelY }
  }, [series, capital, width, height])

  return (
    <div ref={ref} className="chart" style={{ height }}>
      {geometry && (
        <svg width={width} height={height} role="img" aria-label={description}>
          {geometry.ticks.map((tick) => (
            <g key={tick}>
              <line x1={MARGIN.left} x2={width - MARGIN.right} y1={geometry.y(tick)} y2={geometry.y(tick)} stroke="var(--grid)" />
              <text x={MARGIN.left - 10} y={geometry.y(tick)} dy="0.32em" textAnchor="end" className="axis">{eur(tick, { round: true })}</text>
            </g>
          ))}
          {AXIS_MONTHS.map(([month, label]) => (
            <text key={month} x={geometry.x(month)} y={height - 6} textAnchor="middle" className="axis">{label}</text>
          ))}
          <line
            x1={geometry.x(0)} x2={geometry.x(12)} y1={geometry.y(capital)} y2={geometry.y(capital)}
            stroke="var(--cost)" strokeWidth={1.6} strokeDasharray="6 5"
          />
          {[...series].sort((a, b) => Number(a.own ?? false) - Number(b.own ?? false)).map((s) => (
            <path
              key={s.id} d={linePath(s.points.map((p) => [geometry.x(p.month), geometry.y(p.value)] as const))}
              fill="none" stroke={s.color} strokeWidth={s.own ? 3 : 2} strokeLinejoin="round" strokeLinecap="round"
            />
          ))}
          {geometry.ends.map((e, i) => (
            <text key={e.s.id} x={e.x + 10} y={geometry.labelY[i]} dy="0.32em" className={`axis end-label${e.s.own ? ' own' : ''}`}>
              {e.s.label} {eur(e.value, { round: true })}
            </text>
          ))}
        </svg>
      )}
    </div>
  )
}
