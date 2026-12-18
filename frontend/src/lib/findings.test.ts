import { describe, expect, it } from 'vitest'
import type { PurchaseReview } from '../api/types.ts'
import { highestEntryFinding } from './findings.ts'

function review(id: number, day: string, distanceToMax: number | null, complete = true): PurchaseReview {
  return {
    trade: { id, portfolioId: 1, isin: 'X', date: day, type: 'BUY', quantity: 1, price: 1, commission: null, amountEur: null, motive: null, motiveNotedAt: null },
    valuationDate: '2026-12-04', entryClose: 1, entryCloseDate: day,
    context: distanceToMax === null ? null : { positionVsMean: 0, positionInRange: 1, distanceToMax, months: complete ? 12 : 6, complete },
    horizons: [], worstDrawdown: { fraction: null, complete: false }, timing: null, notes: [],
  }
}

describe('highestEntryFinding', () => {
  it('elige la compra más cercana a su máximo', () => {
    const text = highestEntryFinding([
      { review: review(1, '2025-01-14', -0.08), code: 'VUAA' },
      { review: review(2, '2025-10-14', -0.003), code: 'EUNL' },
    ])
    expect(text).toBe('La compra de EUNL del 14/10/2025 entró a un 0,3\u202F% de su máximo de 12 meses.')
  })

  it('dice "en su máximo" cuando la distancia es cero', () => {
    expect(highestEntryFinding([{ review: review(1, '2025-01-14', 0), code: 'VUAA' }]))
      .toBe('La compra de VUAA del 14/01/2025 entró en su máximo de 12 meses.')
  })

  it('ignora las compras sin contexto o con histórico parcial', () => {
    expect(highestEntryFinding([
      { review: review(1, '2025-01-14', null), code: 'A' },
      { review: review(2, '2025-02-14', -0.01, false), code: 'B' },
    ])).toBeNull()
  })

  it('sin compras no hay hallazgo', () => {
    expect(highestEntryFinding([])).toBeNull()
  })
})
