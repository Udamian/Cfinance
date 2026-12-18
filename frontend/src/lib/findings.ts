import type { PurchaseReview } from '../api/types.ts'
import { date, pct } from './format.ts'

export interface FindingInput {
  review: PurchaseReview
  code: string
}

/**
 * "Lo más llamativo" de Inicio (design.md, 7.8): la compra que más cerca entró de su máximo de 12 meses. Solo
 * describe un dato; no dice si fue buena o mala compra. Devuelve `null` si ninguna compra tiene contexto completo.
 */
export function highestEntryFinding(inputs: FindingInput[]): string | null {
  const candidates = inputs.filter((i) => i.review.context?.complete === true)
  if (candidates.length === 0) return null
  const best = candidates.reduce((a, b) =>
    Math.abs(b.review.context!.distanceToMax) < Math.abs(a.review.context!.distanceToMax) ? b : a)
  const distance = Math.abs(best.review.context!.distanceToMax)
  const where = distance === 0 ? 'entró en su máximo de 12 meses' : `entró a un ${pct(distance)} de su máximo de 12 meses`
  return `La compra de ${best.code} del ${date(best.review.trade.date)} ${where}.`
}
