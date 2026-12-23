import { useMemo } from 'react'
import { date, longDate, price } from '../../lib/format.ts'
import { dayNumber, linePath, linear } from '../../lib/scale.ts'
import { useWidth } from '../../lib/useWidth.ts'
import { ChartTip, type Tip } from './ChartTip.tsx'
import { useCursor } from './useCursor.ts'

interface Props {
  points: { date: string; close: number }[]
  /** Día de la entrada, que se destaca en ocre. */
  entryDate: string
  mean: number | null
  description: string
}

const HEIGHT = 108
const MARGIN = { top: 12, right: 44, bottom: 20, left: 8 }

/** Los cierres del mes de la compra: tu día en ocre y la media del mes discontinua. */
export function MonthStrip({ points, entryDate, mean, description }: Props) {
  const [ref, width] = useWidth<HTMLDivElement>()

  const geometry = useMemo(() => {
    if (points.length < 2 || width === 0) return null
    const closes = points.map((p) => p.close).concat(mean === null ? [] : [mean])
    const min = Math.min(...closes)
    const max = Math.max(...closes)
    const x = linear(dayNumber(points[0].date), dayNumber(points[points.length - 1].date), MARGIN.left, width - MARGIN.right)
    const y = linear(min, max === min ? min + 1 : max, HEIGHT - MARGIN.bottom - 4, MARGIN.top)
    const xy = points.map((p) => [x(dayNumber(p.date)), y(p.close)] as const)
    let entry = -1
    for (let i = 0; i < points.length && points[i].date <= entryDate; i++) entry = i
    return { x, y, xy, entry, xs: xy.map((p) => p[0]) }
  }, [points, entryDate, mean, width])

  const cursor = useCursor(geometry?.xs ?? [])
  let tip: Tip | null = null
  if (geometry && cursor.index !== null) {
    const at = points[cursor.index]
    tip = {
      x: geometry.xs[cursor.index], title: longDate(at.date),
      rows: [{ label: cursor.index === geometry.entry ? 'Tu entrada' : 'Cierre', value: `${price(at.close)} €` }],
    }
  }

  return (
    <div ref={ref} className="chart" style={{ height: HEIGHT }} {...cursor.pointer}>
      {geometry && (
        <>
          <svg width={width} height={HEIGHT} role="img" aria-label={description} className="chart-surface" {...cursor.keyboard}>
            {mean !== null && (
              <>
                <line x1={MARGIN.left} x2={width - MARGIN.right} y1={geometry.y(mean)} y2={geometry.y(mean)} stroke="var(--cost)" strokeWidth={1.6} strokeDasharray="6 5" />
                <text x={width - MARGIN.right + 6} y={geometry.y(mean)} dy="0.32em" className="axis">media</text>
              </>
            )}
            <path d={linePath(geometry.xy)} fill="none" stroke="var(--grid)" strokeWidth={1.5} />
            {geometry.xy.map(([x, y], i) => (
              <circle key={points[i].date} cx={x} cy={y} r={cursor.index === i ? 4.5 : 3} fill="var(--ink)" />
            ))}
            {geometry.entry >= 0 && (
              <circle cx={geometry.xy[geometry.entry][0]} cy={geometry.xy[geometry.entry][1]} r={6.5} fill="var(--ochre)" stroke="var(--ink)" strokeWidth={2} />
            )}
            <text x={MARGIN.left} y={HEIGHT - 4} className="axis">{date(points[0].date).slice(0, 5)}</text>
            <text x={width - MARGIN.right} y={HEIGHT - 4} textAnchor="end" className="axis">{date(points[points.length - 1].date).slice(0, 5)}</text>
          </svg>
          <ChartTip tip={tip} width={width} />
        </>
      )}
    </div>
  )
}
