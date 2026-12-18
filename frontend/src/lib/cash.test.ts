import { describe, expect, it } from 'vitest'
import type { CashSegment } from '../api/types.ts'
import { cashOn, cashSeries, currentSegments, segmentValue } from './cash.ts'

const seg = (id: number, name: string, since: string, balance: number, tae: number | null): CashSegment =>
  ({ id, portfolioId: 1, name, since, balance, tae })

describe('efectivo', () => {
  it('sin TAE el saldo no crece', () => expect(segmentValue(seg(1, 'A', '2025-01-01', 1000, null), '2026-01-01')).toBe(1000))
  it('con TAE crece de forma compuesta a 365 días', () => {
    expect(segmentValue(seg(1, 'A', '2025-01-01', 1000, 0.02), '2026-01-01')).toBeCloseTo(1020, 6)
  })
  it('el mismo día vale el saldo', () => expect(segmentValue(seg(1, 'A', '2025-01-01', 1000, 0.5), '2025-01-01')).toBe(1000))
  it('cuenta el último tramo empezado de cada cuenta', () => {
    const all = [seg(1, 'A', '2025-01-01', 100, null), seg(2, 'A', '2025-06-01', 300, null), seg(3, 'B', '2026-01-01', 50, null)]
    expect(currentSegments(all, '2025-07-01').map((s) => s.id)).toEqual([2])
    expect(cashOn(all, '2026-02-01')).toBe(350)
    expect(cashOn(all, '2024-12-31')).toBe(0)
  })
  it('la serie incluye el inicio de cada tramo y el final', () => {
    const series = cashSeries([seg(1, 'A', '2025-01-01', 100, null), seg(2, 'A', '2025-01-20', 200, null)], '2025-02-01')
    expect(series[0]).toEqual({ date: '2025-01-01', value: 100 })
    expect(series.find((p) => p.date === '2025-01-20')?.value).toBe(200)
    expect(series[series.length - 1]).toEqual({ date: '2025-02-01', value: 200 })
  })
})
