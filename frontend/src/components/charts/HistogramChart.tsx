import { useMemo } from 'react'
import type { ScenarioDistribution } from '../../api/types.ts'
import { pct, plain, signedPct } from '../../lib/format.ts'
import { linear } from '../../lib/scale.ts'
import { useWidth } from '../../lib/useWidth.ts'
import { ChartTip, type Tip } from './ChartTip.tsx'
import { useCursor } from './useCursor.ts'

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
    const step = STEPS.find((s) => (high - low) / s <= (width < 480 ? 4 : 8)) ?? 1
    const ticks: number[] = []
    for (let v = Math.ceil(low / step - 1e-9) * step; v <= high + 1e-9; v += step) ticks.push(Math.round(v * 1e6) / 1e6)
    const total = bins.reduce((sum, b) => sum + b.count, 0)
    return { bins, x, y, ticks, low, high, total, xs: bins.map((b) => x((b.from + b.to) / 2)) }
  }, [distribution, width, height])

  const cursor = useCursor(geometry?.xs ?? [])
  let tip: Tip | null = null
  if (geometry && cursor.index !== null) {
    const bin = geometry.bins[cursor.index]
    tip = {
      x: geometry.xs[cursor.index],
      title: `De ${tick(bin.from)} a ${tick(bin.to)}`,
      rows: [
        { label: 'Ventanas', value: plain(bin.count, 0) },
        { label: 'Del total', value: pct(geometry.total === 0 ? null : bin.count / geometry.total) },
      ],
    }
  }

  const marks = [
    { id: 'p10', label: 'P10', value: distribution.p10 },
    { id: 'median', label: 'Mediana', value: distribution.median },
    { id: 'p90', label: 'P90', value: distribution.p90 },
  ]

  return (
    <div ref={ref} className="chart" style={{ height }} {...cursor.pointer}>
      {geometry && (
        <>
          <svg width={width} height={height} role="img" aria-label={description} className="chart-surface" {...cursor.keyboard}>
            {geometry.bins.map((b, i) => (
              <rect
                key={b.from} x={geometry.x(b.from) + 1} width={Math.max(1, geometry.x(b.to) - geometry.x(b.from) - 2)}
                y={geometry.y(b.count)} height={height - MARGIN.bottom - geometry.y(b.count)} fill="var(--series-1)"
                opacity={cursor.index === null || cursor.index === i ? 1 : 0.5}
              />
            ))}
            <line x1={MARGIN.left} x2={width - MARGIN.right} y1={height - MARGIN.bottom} y2={height - MARGIN.bottom} stroke="var(--ink)" />
            {geometry.ticks.map((t) => (
              <text key={t} x={geometry.x(t)} y={height - MARGIN.bottom + 18} textAnchor="middle" className="axis">{tick(t)}</text>
            ))}
            {geometry.low < 0 && geometry.high > 0 && (
              <line x1={geometry.x(0)} x2={geometry.x(0)} y1={MARGIN.top} y2={height - MARGIN.bottom} stroke="var(--ink)" strokeWidth={2} />
            )}
            {marks.map((m, i) => {
              // Si P10 y P90 quedan juntos, sus rótulos se abren hacia fuera para no pisarse.
              const tight = geometry.x(distribution.p90) - geometry.x(distribution.p10) < 160
              const anchor = tight && i !== 1 ? (i === 0 ? 'end' : 'start') : 'middle'
              const at = geometry.x(m.value)
              const half = 46
              const labelX = anchor === 'middle' ? Math.min(Math.max(at, half), width - half) : at
              return (
                <g key={m.id}>
                  <line x1={at} x2={at} y1={MARGIN.top + 6} y2={height - MARGIN.bottom} stroke="var(--ochre)" strokeWidth={2} strokeDasharray="5 4" />
                  <text x={labelX} y={MARGIN.top - (i === 1 ? 14 : 0)} textAnchor={anchor} className="mark-label">
                    {m.label} {signedPct(m.value)}
                  </text>
                </g>
              )
            })}
            {geometry.low < 0 && geometry.high > 0 && (
              <text x={Math.min(Math.max(geometry.x(0), 82), width - 82)} y={height - 8} textAnchor="middle" className="direction">← pérdida · ganancia →</text>
            )}
          </svg>
          <ChartTip tip={tip} width={width} top={48} />
        </>
      )}
    </div>
  )
}
