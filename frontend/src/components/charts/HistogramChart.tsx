import { useMemo } from 'react'
import type { ScenarioDistribution } from '../../api/types.ts'
import { pct, signedPct } from '../../lib/format.ts'
import { linear } from '../../lib/scale.ts'
import { useWidth } from '../../lib/useWidth.ts'

const MARGIN = { top: 34, right: 16, bottom: 46, left: 16 }
const STEPS = [0.05, 0.1, 0.2, 0.25, 0.5, 1]

/** Texto de un eje de porcentajes: `0 %`, `+10 %`, `−20 %`. */
function tick(value: number): string {
  return value === 0 ? pct(0, 0) : signedPct(value, 0)
}

/**
 * Histograma de resultados de todas las ventanas de un horizonte. Cada barra agrupa las que terminaron en ese rango;
 * la línea oscura es el 0 % y las discontinuas ocres, el percentil 10, la mediana y el percentil 90.
 */
export function HistogramChart({ distribution, description, height = 360 }: { distribution: ScenarioDistribution; description: string; height?: number }) {
  const [ref, width] = useWidth<HTMLDivElement>()

  const geometry = useMemo(() => {
    const bins = distribution.bins
    if (width === 0 || bins.length === 0) return null
    const low = bins[0].from
    const high = bins[bins.length - 1].to
    const x = linear(low, high, MARGIN.left, width - MARGIN.right)
    const peak = Math.max(...bins.map((b) => b.count))
    const y = linear(0, peak, height - MARGIN.bottom, MARGIN.top + 18)
    const step = STEPS.find((s) => (high - low) / s <= 8) ?? 1
    const ticks: number[] = []
    for (let v = Math.ceil(low / step - 1e-9) * step; v <= high + 1e-9; v += step) ticks.push(Math.round(v * 1e6) / 1e6)
    return { bins, x, y, ticks, low, high }
  }, [distribution, width, height])

  const marks = [
    { id: 'p10', label: 'P10', value: distribution.p10 },
    { id: 'median', label: 'Mediana', value: distribution.median },
    { id: 'p90', label: 'P90', value: distribution.p90 },
  ]

  return (
    <div ref={ref} className="chart" style={{ height }}>
      {geometry && (
        <svg width={width} height={height} role="img" aria-label={description}>
          {geometry.bins.map((b) => (
            <rect
              key={b.from} x={geometry.x(b.from) + 1} width={Math.max(1, geometry.x(b.to) - geometry.x(b.from) - 2)}
              y={geometry.y(b.count)} height={height - MARGIN.bottom - geometry.y(b.count)} fill="var(--series-1)"
            />
          ))}
          <line x1={MARGIN.left} x2={width - MARGIN.right} y1={height - MARGIN.bottom} y2={height - MARGIN.bottom} stroke="var(--ink)" />
          {geometry.ticks.map((t) => (
            <text key={t} x={geometry.x(t)} y={height - MARGIN.bottom + 18} textAnchor="middle" className="axis">{tick(t)}</text>
          ))}
          {geometry.low < 0 && geometry.high > 0 && (
            <line x1={geometry.x(0)} x2={geometry.x(0)} y1={MARGIN.top} y2={height - MARGIN.bottom} stroke="var(--ink)" strokeWidth={2} />
          )}
          {marks.map((m, i) => (
            <g key={m.id}>
              <line
                x1={geometry.x(m.value)} x2={geometry.x(m.value)} y1={MARGIN.top + 6} y2={height - MARGIN.bottom}
                stroke="var(--ochre)" strokeWidth={2} strokeDasharray="5 4"
              />
              <text
                x={geometry.x(m.value)} y={MARGIN.top - (i === 1 ? 10 : 0)} textAnchor="middle" className="axis mark-label"
              >{m.label} {signedPct(m.value)}</text>
            </g>
          ))}
          {geometry.low < 0 && geometry.high > 0 && (
            <text x={geometry.x(0)} y={height - 8} textAnchor="middle" className="direction">← pérdida · ganancia →</text>
          )}
        </svg>
      )}
    </div>
  )
}
