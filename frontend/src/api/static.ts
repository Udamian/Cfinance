/**
 * Los datos de la demo pública: ficheros JSON que genera `cfinance-demo` con las respuestas del backend
 * (documento v2.0, sección 15). Mismo contrato que la API, sin servidor y de solo lectura.
 */
import { ApiError, type DataSource, type DemoMeta } from './source.ts'
import type {
  CashSegment, Evolution, InProgress, Instrument, Portfolio, PriceHistory, PriceStatus, Positions, Review, Scenario,
  Settings, Trade, TradeAlternatives, TradeComparison, ValidationIssue,
} from './types.ts'

/** Lo que el exportador guarda cuando la API rechazó la consulta: la demo lo enseña igual. */
interface Rejection {
  apiError: { status: number; errors: ValidationIssue[] }
}

const isRejection = (body: unknown): body is Rejection =>
  typeof body === 'object' && body !== null && 'apiError' in body

const notExported = () => new ApiError(404, [], 'La demo no incluye este dato.')

function unwrap<T>(body: T | Rejection): T {
  if (isRejection(body)) throw new ApiError(body.apiError.status, body.apiError.errors)
  return body
}

export function staticSource(base: string): DataSource {
  async function read<T>(name: string): Promise<T> {
    let response: Response
    try {
      response = await fetch(`${base}/${name}.json`)
    } catch {
      throw new ApiError(0, [], 'No se han podido cargar los datos de la demo. Comprueba tu conexión.')
    }
    if (response.status === 404) throw notExported()
    if (!response.ok) throw new ApiError(response.status, [], `No se han podido cargar los datos (${response.status}).`)
    return unwrap((await response.json()) as T | Rejection)
  }

  const readOnly = <T>(): Promise<T> =>
    Promise.reject(new ApiError(405, [], 'La demo pública es de solo lectura.'))

  return {
    readOnly: true,
    demo: () => read<DemoMeta>('meta'),

    portfolios: () => read<Portfolio[]>('carteras'),
    createPortfolio: readOnly,

    instruments: () => read<Instrument[]>('instruments'),
    createInstrument: readOnly,
    updateInstrument: readOnly,
    priceHistory: async (isin, { from }) => {
      const history = await read<PriceHistory>(`instruments/${isin}/history`)
      return from ? { ...history, points: history.points.filter((point) => point.date >= from) } : history
    },
    priceStatus: () => read<PriceStatus[]>('prices-status'),

    trades: () => read<Trade[]>('trades'),
    createTrade: readOnly,
    updateTrade: readOnly,
    deleteTrade: readOnly,
    review: (tradeId) => read<Review>(`trades/${tradeId}/review`),
    compare: async (tradeId, alternativeIsin) => {
      if (alternativeIsin === undefined) return read<TradeComparison>(`trades/${tradeId}/compare`)
      const all = await read<TradeAlternatives>(`trades/${tradeId}/alternatives`)
      const chosen = all.alternatives.find((comparison) => comparison.alternativeIsin === alternativeIsin)
      if (!chosen) throw notExported()
      return chosen
    },
    alternatives: (tradeId) => read<TradeAlternatives>(`trades/${tradeId}/alternatives`),
    scenarios: async (isin, horizonMonths) => {
      const byHorizon = await read<Record<string, Scenario | Rejection>>(`scenarios/${isin}`)
      const scenario = byHorizon[String(horizonMonths)]
      if (!scenario) throw notExported()
      return unwrap<Scenario>(scenario)
    },
    inProgress: () => read<InProgress[]>('scenarios-in-progress'),

    positions: () => read<Positions>('positions'),
    evolution: (_portfolioId, isin) => read<Evolution>(isin ? `portfolio/evolution-${isin}` : 'portfolio/evolution'),

    cash: () => read<CashSegment[]>('cash'),
    createCash: readOnly,
    updateCash: readOnly,
    deleteCash: readOnly,

    settings: () => read<Settings>('settings'),
    updateSettings: readOnly,

    exportBackup: readOnly,
    restoreBackup: readOnly,
  }
}
