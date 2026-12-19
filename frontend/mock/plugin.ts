import type { IncomingMessage, ServerResponse } from 'node:http'
import type { Plugin } from 'vite'
import type { CashRequest, InstrumentRequest, SettingsRequest, Trade, TradeRequest, ValidationIssue } from '../src/api/types.ts'
import { alternatives, inProgress, scenarios, compare, evolution, history, initialState, positions, priceStatus, review, TODAY, type State } from './engine.ts'

/**
 * Atiende `/api/*` con datos de pruebas (ver engine.ts). Imita los códigos y el formato de errores del backend
 * (`{"errors":[{code, field, message}]}` con 422/409) solo en lo necesario para probar las pantallas.
 */
export function mockApi(): Plugin {
  let state: State = initialState()

  async function body(req: IncomingMessage): Promise<unknown> {
    const chunks: Buffer[] = []
    for await (const chunk of req) chunks.push(chunk as Buffer)
    const text = Buffer.concat(chunks).toString('utf-8')
    return text === '' ? undefined : JSON.parse(text)
  }

  function send(res: ServerResponse, status: number, payload?: unknown) {
    res.statusCode = status
    if (payload === undefined) return res.end()
    res.setHeader('Content-Type', 'application/json')
    res.end(JSON.stringify(payload))
  }

  const rejected = (res: ServerResponse, status: number, ...issues: ValidationIssue[]) => send(res, status, { errors: issues })

  function checkTrade(request: TradeRequest): ValidationIssue[] {
    const issues: ValidationIssue[] = []
    if (!state.instruments.some((i) => i.isin === request.isin)) {
      issues.push({ code: 'ISIN_DESCONOCIDO', field: 'isin', message: 'Ese ISIN no está en el catálogo de instrumentos.' })
    }
    if (!request.date) issues.push({ code: 'FECHA_OBLIGATORIA', field: 'date', message: 'La fecha es obligatoria.' })
    else if (request.date > TODAY) issues.push({ code: 'FECHA_FUTURA', field: 'date', message: 'La fecha no puede ser futura.' })
    if (!(request.quantity > 0)) issues.push({ code: 'CANTIDAD_NO_POSITIVA', field: 'quantity', message: 'La cantidad debe ser mayor que cero.' })
    if (!(request.price > 0)) issues.push({ code: 'PRECIO_NO_POSITIVO', field: 'price', message: 'El precio debe ser mayor que cero.' })
    return issues
  }

  function toTrade(id: number, request: TradeRequest, previous?: Trade): Trade {
    return {
      id, portfolioId: request.portfolioId, isin: request.isin, date: request.date,
      type: request.type === 'buy' ? 'BUY' : 'SELL', quantity: request.quantity, price: request.price,
      commission: request.commission, amountEur: request.amountEur ?? Math.round(request.quantity * request.price * 100) / 100,
      motive: request.motive, motiveNotedAt: request.motive ? (previous?.motiveNotedAt ?? new Date().toISOString()) : null,
    }
  }

  async function handle(req: IncomingMessage, res: ServerResponse) {
    const url = new URL(req.url ?? '/', 'http://mock')
    const path = url.pathname.replace(/\/$/, '')
    const method = req.method ?? 'GET'
    const q = url.searchParams
    const portfolioId = Number(q.get('portfolioId'))
    let m: RegExpMatchArray | null

    if (path === '/carteras' && method === 'GET') return send(res, 200, state.portfolios)
    if (path === '/carteras' && method === 'POST') {
      const request = (await body(req)) as { name: string; demo: boolean }
      const created = { id: state.portfolios.length + 1, name: request.name, demo: request.demo }
      state.portfolios.push(created)
      return send(res, 201, created)
    }

    if (path === '/instruments' && method === 'GET') return send(res, 200, state.instruments)
    if (path === '/instruments' && method === 'POST') {
      const r = (await body(req)) as InstrumentRequest
      if (state.instruments.some((i) => i.isin === r.isin)) {
        return rejected(res, 409, { code: 'ISIN_DUPLICADO', field: 'isin', message: 'Ese ISIN ya existe.' })
      }
      const created = {
        isin: r.isin!, name: r.name, launchDate: r.launchDate, inCatalog: false,
        listings: [
          { role: 'referencia' as const, market: 'XETRA', symbol: r.referenceSymbol },
          ...(r.backupSymbol ? [{ role: 'respaldo' as const, market: 'MILAN', symbol: r.backupSymbol }] : []),
        ],
      }
      state.instruments.push(created)
      return send(res, 201, created)
    }
    if ((m = path.match(/^\/instruments\/([A-Z0-9]+)\/history$/)) && method === 'GET') {
      const result = history(state, m[1], q.get('portfolioId') ? portfolioId : null, q.get('from'))
      return result ? send(res, 200, result) : send(res, 404)
    }
    if (path === '/prices/status') return send(res, 200, priceStatus(state))

    if (path === '/trades' && method === 'GET') {
      return send(res, 200, state.trades.filter((t) => t.portfolioId === portfolioId).sort((a, b) => a.date.localeCompare(b.date) || a.id - b.id))
    }
    if (path === '/trades' && method === 'POST') {
      const request = (await body(req)) as TradeRequest
      const issues = checkTrade(request)
      if (issues.length > 0) return rejected(res, 422, ...issues)
      const trade = toTrade(state.nextTradeId++, request)
      state.trades.push(trade)
      const warnings: ValidationIssue[] = request.motive ? [] : [
        { code: 'MOTIVO_VACIO', field: 'motive', message: 'Sin motivo: más adelante no podrás comparar con lo que pensabas.' },
      ]
      return send(res, 201, { trade, warnings })
    }
    if ((m = path.match(/^\/trades\/(\d+)$/))) {
      const id = Number(m[1])
      const index = state.trades.findIndex((t) => t.id === id)
      if (index < 0) return send(res, 404)
      if (method === 'GET') return send(res, 200, state.trades[index])
      if (method === 'DELETE') { state.trades.splice(index, 1); return send(res, 204) }
      if (method === 'PUT') {
        const request = (await body(req)) as TradeRequest
        const issues = checkTrade(request)
        if (issues.length > 0) return rejected(res, 422, ...issues)
        state.trades[index] = toTrade(id, request, state.trades[index])
        return send(res, 200, { trade: state.trades[index], warnings: [] })
      }
    }
    if ((m = path.match(/^\/trades\/(\d+)\/review$/))) {
      const result = review(state, Number(m[1]))
      return result ? send(res, 200, result) : send(res, 404)
    }
    if ((m = path.match(/^\/trades\/(\d+)\/alternatives$/))) {
      const result = alternatives(state, Number(m[1]))
      if (result === null) return send(res, 404)
      if ('error' in result) return rejected(res, 422, { code: result.error, field: null, message: result.error })
      return send(res, 200, result)
    }
    if ((m = path.match(/^\/trades\/(\d+)\/compare$/))) {
      const result = compare(state, Number(m[1]), q.get('alt'))
      if (result === null) return send(res, 404)
      if ('error' in result) return rejected(res, 422, { code: result.error, field: null, message: result.error })
      return send(res, 200, result)
    }

    if (path === '/scenarios') {
      const months = Number(q.get('horizon'))
      if (![1, 3, 6, 12, 24, 36, 60].includes(months)) return rejected(res, 422, { code: 'HORIZONTE_NO_VALIDO', field: 'horizon', message: 'El horizonte debe ser uno de [1, 3, 6, 12, 24, 36, 60] meses.' })
      const result = scenarios(state, q.get('isin') ?? '', months)
      return result === null ? send(res, 404) : send(res, 200, result)
    }
    if (path === '/scenarios/in-progress') return send(res, 200, inProgress(state, portfolioId))
    if (path === '/positions') return send(res, 200, positions(state, portfolioId))
    if (path === '/portfolio/evolution') return send(res, 200, evolution(state, portfolioId, q.get('isin') ?? undefined))

    if (path === '/cash' && method === 'GET') return send(res, 200, state.cash.filter((c) => c.portfolioId === portfolioId))
    if (path === '/cash' && method === 'POST') {
      const r = (await body(req)) as CashRequest
      if (!r.name?.trim()) return rejected(res, 422, { code: 'NOMBRE_OBLIGATORIO', field: 'name', message: 'El nombre es obligatorio.' })
      const created = { id: state.nextCashId++, ...r }
      state.cash.push(created)
      return send(res, 201, created)
    }
    if ((m = path.match(/^\/cash\/(\d+)$/))) {
      const id = Number(m[1])
      const index = state.cash.findIndex((c) => c.id === id)
      if (index < 0) return send(res, 404)
      if (method === 'DELETE') { state.cash.splice(index, 1); return send(res, 204) }
      if (method === 'PUT') {
        state.cash[index] = { id, ...((await body(req)) as CashRequest) }
        return send(res, 200, state.cash[index])
      }
    }

    if (path === '/settings' && method === 'GET') return send(res, 200, state.settings)
    if (path === '/settings' && method === 'PUT') {
      const r = (await body(req)) as SettingsRequest
      if (!(r.staleDays >= 1 && r.staleDays <= 365)) {
        return rejected(res, 422, { code: 'DIAS_DATO_ANTIGUO_FUERA_DE_RANGO', field: 'staleDays', message: 'Entre 1 y 365 días.' })
      }
      state.settings = { portfolioId: state.settings.portfolioId, ...r }
      return send(res, 200, state.settings)
    }

    if (path === '/backup' && method === 'GET') {
      return send(res, 200, {
        format: 'cfinance-backup', version: 1, exportedAt: new Date().toISOString(),
        portfolio: { name: state.portfolios[0].name, demo: true },
        settings: { defaultAlternative: state.settings.defaultAlternative, staleDays: state.settings.staleDays, priceDeviationPct: state.settings.priceDeviationPct },
        trades: state.trades, cash: state.cash,
      })
    }
    if (path === '/backup/restore' && method === 'POST') {
      const file = (await body(req)) as { format?: string; trades?: unknown[]; cash?: unknown[] }
      if (file.format !== 'cfinance-backup') return rejected(res, 422, { code: 'FORMATO_DESCONOCIDO', field: 'format', message: 'No es una copia de CFinance.' })
      const created = { id: state.portfolios.length + 1, name: 'Cartera restaurada', demo: false }
      state.portfolios.push(created)
      return send(res, 201, { portfolio: created, trades: file.trades?.length ?? 0, cash: file.cash?.length ?? 0, warnings: [] })
    }

    return send(res, 404)
  }

  return {
    name: 'cfinance-mock-api',
    configureServer(server) {
      server.middlewares.use('/api', (req, res, next) => {
        handle(req, res).catch(next)
      })
    },
  }
}
