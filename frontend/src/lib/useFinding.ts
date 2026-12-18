import { useMemo } from 'react'
import { useReviews } from '../api/hooks.ts'
import { isSaleReview, type Instrument, type Trade } from '../api/types.ts'
import { highestEntryFinding } from './findings.ts'
import { codeOf } from './instruments.ts'

/** El hallazgo de Inicio y Análisis: pide la revisión de cada compra (cacheada) y busca la más llamativa. */
export function useHighestEntryFinding(trades: Trade[] | undefined, byIsin: Map<string, Instrument>): string | null {
  const purchases = useMemo(() => (trades ?? []).filter((t) => t.type === 'BUY'), [trades])
  const reviews = useReviews(purchases.map((t) => t.id))
  const inputs = reviews.flatMap((query, i) => {
    const review = query.data
    if (review === undefined || isSaleReview(review)) return []
    return [{ review, code: codeOf(byIsin.get(purchases[i].isin), purchases[i].isin) }]
  })
  return highestEntryFinding(inputs)
}
