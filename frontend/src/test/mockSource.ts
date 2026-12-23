import * as engine from '../../mock/engine.ts'
import { ApiError, type DataSource } from '../api/source.ts'

/**
 * Los datos de pruebas (`mock/engine.ts`) detrás de la misma interfaz que usan las pantallas, sin servidor. Solo
 * responde a las lecturas; cada prueba sustituye con `overrides` las escrituras que quiera observar.
 */
export function mockSource(overrides: Partial<DataSource> = {}, state: engine.State = engine.initialState()): DataSource {
  const found = <T>(value: T | { error: string } | null): T => {
    if (value === null) throw new ApiError(404, [], 'No encontrado')
    if (typeof value === 'object' && 'error' in (value as object)) {
      const { error } = value as { error: string }
      throw new ApiError(422, [{ code: error, field: null, message: error }])
    }
    return value as T
  }
  const reads: Partial<DataSource> = {
    readOnly: false,
    portfolios: async () => state.portfolios,
    instruments: async () => state.instruments,
    trades: async (portfolioId) => state.trades.filter((t) => t.portfolioId === portfolioId),
    review: async (tradeId) => found(engine.review(state, tradeId)),
    compare: async (tradeId, alternative) => found(engine.compare(state, tradeId, alternative ?? null)),
    alternatives: async (tradeId) => found(engine.alternatives(state, tradeId)),
    priceHistory: async (isin, { portfolioId, from }) => found(engine.history(state, isin, portfolioId ?? null, from ?? null)),
    priceStatus: async () => engine.priceStatus(state),
    positions: async (portfolioId) => engine.positions(state, portfolioId),
    evolution: async (portfolioId, isin) => engine.evolution(state, portfolioId, isin),
    cash: async (portfolioId) => state.cash.filter((c) => c.portfolioId === portfolioId),
    settings: async () => state.settings,
  }
  return { ...reads, ...overrides } as DataSource
}
