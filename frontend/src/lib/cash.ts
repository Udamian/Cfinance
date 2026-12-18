import type { CashSegment } from '../api/types.ts'
import { dayNumber } from './scale.ts'

/** Valor de un tramo en una fecha: saldo × (1 + TAE) ^ (días / 365), igual que `CashCalculator` del backend. */
export function segmentValue(segment: CashSegment, date: string): number {
  if (segment.tae === null || segment.tae === 0) return segment.balance
  const days = dayNumber(date) - dayNumber(segment.since)
  return days <= 0 ? segment.balance : segment.balance * Math.pow(1 + segment.tae, days / 365)
}

/** Último tramo ya empezado de cada cuenta a una fecha. */
export function currentSegments(segments: CashSegment[], date: string): CashSegment[] {
  const best = new Map<string, CashSegment>()
  for (const s of segments) {
    if (s.since > date) continue
    const previous = best.get(s.name)
    if (!previous || s.since > previous.since) best.set(s.name, s)
  }
  return [...best.values()]
}

/** Efectivo total al final de `date` (0 si ningún tramo ha empezado). */
export function cashOn(segments: CashSegment[], date: string): number {
  return currentSegments(segments, date).reduce((sum, s) => sum + segmentValue(s, date), 0)
}

/** Serie de efectivo para el gráfico: un punto cada `step` días desde el primer tramo, más cada inicio de tramo. */
export function cashSeries(segments: CashSegment[], end: string, step = 7): { date: string; value: number }[] {
  if (segments.length === 0) return []
  const start = segments.map((s) => s.since).sort()[0]
  if (start > end) return []
  const dates = new Set<string>([start, end])
  for (const s of segments) if (s.since <= end) dates.add(s.since)
  const first = dayNumber(start)
  for (let d = first + step; d < dayNumber(end); d += step) dates.add(new Date(d * 86_400_000).toISOString().slice(0, 10))
  return [...dates].sort().map((date) => ({ date, value: cashOn(segments, date) }))
}
