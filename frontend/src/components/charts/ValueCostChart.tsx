import { useMemo } from 'react'
import { eur, axisDate } from '../../lib/format.ts'
import { dayNumber, evenIndexes, linePath, linear, niceTicks, stepPath } from '../../lib/scale.ts'
import { useWidth } from '../../lib/useWidth.ts'

export interface ChartPoint {
  date: string
  value: number
  /** Coste acumulado; si falta en todos los puntos no se dibuja la línea. */
  cost?: number
}

export interface ChartMark {
  id: number
  date: string
  type: 'buy' | 'sell'
  label: string
}

interface Props {
  points: ChartPoint[]
  marks?: ChartMark[]
  selectedMarkId?: number | null
  onSelectMark?: (id: number) => void
  description: string
  height?: number
}

const MARGIN = { top: 12, right: 14, bottom: 26, left: 66 }

/**
 * "Valor frente a lo que te costó" (design.md, 7.5): valor en tinta, coste escalonado y discontinuo, relleno
 * bajo el valor, rejilla horizontal y marcas de operación. Compra: círculo; venta: rombo; la seleccionada, ocre.
 */
export function ValueCostChart({ points, marks = [], selectedMarkId = null, onSelectMark, description, height = 290 }: Props) {
  const [ref, width] = useWidth<HTMLDivElement>()

  const geometry = useMemo(() => {
    if (points.length === 0 || width === 0) return null
    const values = points.flatMap((p) => (p.cost === undefined ? [p.value] : [p.value, p.cost]))
    const ticks = niceTicks(Math.min(...values), Math.max(...values), 5)
    const x = linear(dayNumber(points[0].date), dayNumber(points[points.length - 1].date), MARGIN.left, width - MARGIN.right)
    const y = linear(ticks[0], ticks[ticks.length - 1], height - MARGIN.bottom, MARGIN.top)
    const valueXY = points.map((p) => [x(dayNumber(p.date)), y(p.value)] as const)
    const hasCost = points.every((p) => p.cost !== undefined)
    const costXY = hasCost ? points.map((p) => [x(dayNumber(p.date)), y(p.cost as number)] as const) : []
    const baseline = height - MARGIN.bottom
    const area = `${linePath(valueXY)} L${valueXY[valueXY.length - 1][0].toFixed(1)} ${baseline} L${valueXY[0][0].toFixed(1)} ${baseline} Z`
    const positioned = marks.flatMap((mark) => {
      // La marca se coloca sobre la línea del valor del día de la operación (o el anterior con dato).
      let index = -1
      for (let i = 0; i < points.length && points[i].date <= mark.date; i++) index = i
      if (index < 0 || mark.date < points[0].date) return []
      return [{ mark, left: x(dayNumber(mark.date)), top: y(points[index].value) }]
    })
    return { ticks, x, y, valueXY, costXY, area, positioned, baseline }
  }, [points, marks, width, height])

  return (
    <div ref={ref} className="chart" style={{ height }}>
      {geometry === null ? null : (
        <>
          <svg width={width} height={height} role="img" aria-label={description}>
            {geometry.ticks.map((tick) => (
              <g key={tick}>
                <line x1={MARGIN.left} x2={width - MARGIN.right} y1={geometry.y(tick)} y2={geometry.y(tick)} stroke="var(--grid)" strokeWidth={1} />
                <text x={MARGIN.left - 10} y={geometry.y(tick)} dy="0.32em" textAnchor="end" className="axis">
                  {eur(tick, { round: true })}
                </text>
              </g>
            ))}
            {evenIndexes(points.length, 6).map((i, n, all) => (
              <text
                key={i} x={geometry.x(dayNumber(points[i].date))} y={height - 6} className="axis"
                textAnchor={n === 0 ? 'start' : n === all.length - 1 ? 'end' : 'middle'}
              >
                {axisDate(points[i].date)}
              </text>
            ))}
            <path d={geometry.area} fill="var(--area)" />
            {geometry.costXY.length > 0 && (
              <path d={stepPath(geometry.costXY)} fill="none" stroke="var(--cost)" strokeWidth={1.6} strokeDasharray="6 5" />
            )}
            <path d={linePath(geometry.valueXY)} fill="none" stroke="var(--ink)" strokeWidth={2.6} strokeLinejoin="round" strokeLinecap="round" />
          </svg>
          {geometry.positioned.map(({ mark, left, top }) => (
            <button
              key={mark.id}
              type="button"
              className={`mark ${mark.type}${selectedMarkId === mark.id ? ' selected' : ''}`}
              style={{ left, top }}
              aria-label={mark.label}
              aria-pressed={selectedMarkId === mark.id}
              onClick={() => onSelectMark?.(mark.id)}
            >
              <span className="mark-shape" />
            </button>
          ))}
        </>
      )}
    </div>
  )
}
