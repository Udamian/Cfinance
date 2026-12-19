import { ApiError, type DataSource } from './source.ts'
import type { ApiErrors, ValidationIssue } from './types.ts'

/** Dirección de la API. En desarrollo Vite la reenvía al backend (`/api` → `http://127.0.0.1:8080`). */
const DEFAULT_BASE = '/api'

function query(params: Record<string, string | number | undefined>): string {
  const search = new URLSearchParams()
  for (const [key, value] of Object.entries(params)) {
    if (value !== undefined) search.set(key, String(value))
  }
  const text = search.toString()
  return text === '' ? '' : `?${text}`
}

async function failure(response: Response): Promise<ApiError> {
  let issues: ValidationIssue[] = []
  try {
    const body = (await response.json()) as Partial<ApiErrors>
    issues = body.errors ?? []
  } catch {
    // Sin cuerpo JSON (404, 500): se usa el estado.
  }
  const message = issues.length === 0 ? `El servidor respondió ${response.status}.` : undefined
  return new ApiError(response.status, issues, message)
}

export function httpSource(base: string = DEFAULT_BASE): DataSource {
  async function request<T>(method: string, path: string, body?: unknown): Promise<T> {
    let response: Response
    try {
      response = await fetch(`${base}${path}`, {
        method,
        headers: body === undefined ? undefined : { 'Content-Type': 'application/json' },
        body: body === undefined ? undefined : JSON.stringify(body),
      })
    } catch {
      throw new ApiError(0, [], 'No se puede conectar con el servidor local. ¿Está arrancado el backend?')
    }
    if (!response.ok) throw await failure(response)
    if (response.status === 204) return undefined as T
    return (await response.json()) as T
  }

  const get = <T>(path: string) => request<T>('GET', path)

  return {
    readOnly: false,

    portfolios: () => get('/carteras'),
    createPortfolio: (name) => request('POST', '/carteras', { name, demo: false }),

    instruments: () => get('/instruments'),
    createInstrument: (body) => request('POST', '/instruments', body),
    updateInstrument: (isin, body) => request('PUT', `/instruments/${isin}`, body),
    priceHistory: (isin, { portfolioId, from }) =>
      get(`/instruments/${isin}/history${query({ portfolioId, from })}`),
    priceStatus: () => get('/prices/status'),

    trades: (portfolioId) => get(`/trades${query({ portfolioId })}`),
    createTrade: (body) => request('POST', '/trades', body),
    updateTrade: (id, body) => request('PUT', `/trades/${id}`, body),
    deleteTrade: (id) => request('DELETE', `/trades/${id}`),
    review: (tradeId) => get(`/trades/${tradeId}/review`),
    scenarios: (isin, horizon) => get(`/scenarios?isin=${encodeURIComponent(isin)}&horizon=${horizon}`),
    inProgress: (portfolioId) => get(`/scenarios/in-progress?portfolioId=${portfolioId}`),
    alternatives: (tradeId) => get(`/trades/${tradeId}/alternatives`),
    compare: (tradeId, alt) => get(`/trades/${tradeId}/compare${query({ alt })}`),

    positions: (portfolioId) => get(`/positions${query({ portfolioId })}`),
    evolution: (portfolioId, isin) => get(`/portfolio/evolution${query({ portfolioId, isin })}`),

    cash: (portfolioId) => get(`/cash${query({ portfolioId })}`),
    createCash: (body) => request('POST', '/cash', body),
    updateCash: (id, body) => request('PUT', `/cash/${id}`, body),
    deleteCash: (id) => request('DELETE', `/cash/${id}`),

    settings: (portfolioId) => get(`/settings${query({ portfolioId })}`),
    updateSettings: (portfolioId, body) => request('PUT', `/settings${query({ portfolioId })}`, body),

    exportBackup: (portfolioId) => get(`/backup${query({ portfolioId })}`),
    restoreBackup: (file) => request('POST', '/backup/restore', file),
  }
}
