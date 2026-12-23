/**
 * Datos de pruebas del front: una cartera ficticia como la del diseño y los cálculos mínimos para responder
 * con el mismo formato que el backend. Es solo para desarrollo (`npm run dev:mock`) y capturas; la lógica de
 * verdad vive en el backend y la demo pública saldrá de su exportador.
 */
import type {
  CashSegment, Evolution, EvolutionPoint, Instrument, Portfolio, PriceHistory, PriceStatus, Positions, Position,
  PurchaseReview, SaleReview, Settings, Trade, InProgress, Scenario, ScenarioStats, TradeAlternatives, TradeComparison, HorizonComparison, HorizonResult, Review,
} from '../src/api/types.ts'

export const TODAY = '2026-12-07'
export const VALUATION = '2026-12-04'

// --- fechas ---------------------------------------------------------------------------------------

const toDate = (iso: string) => new Date(`${iso}T00:00:00Z`)
const toIso = (d: Date) => d.toISOString().slice(0, 10)

export function addDays(iso: string, days: number): string {
  const d = toDate(iso)
  d.setUTCDate(d.getUTCDate() + days)
  return toIso(d)
}

export function addMonths(iso: string, months: number): string {
  const d = toDate(iso)
  const day = d.getUTCDate()
  d.setUTCDate(1)
  d.setUTCMonth(d.getUTCMonth() + months)
  const last = new Date(Date.UTC(d.getUTCFullYear(), d.getUTCMonth() + 1, 0)).getUTCDate()
  d.setUTCDate(Math.min(day, last))
  return toIso(d)
}

function endOfMonth(yearMonth: string): string {
  const [y, m] = yearMonth.split('-').map(Number)
  return toIso(new Date(Date.UTC(y, m, 0)))
}

// --- instrumentos y precios -----------------------------------------------------------------------

interface Asset { isin: string; symbol: string; name: string; drift: number; beta: number; vol: number; start: number }

const ASSETS: Asset[] = [
  { isin: 'IE00DEMO0001', symbol: 'VUAA', name: 'Vanguard S&P 500 UCITS ETF (acc)', drift: 0.00045, beta: 1.0, vol: 0.004, start: 66 },
  { isin: 'IE00DEMO0002', symbol: 'EXUS', name: 'Xtrackers MSCI World ex USA (acc)', drift: 0.0003, beta: 0.8, vol: 0.005, start: 30 },
  { isin: 'IE00DEMO0003', symbol: 'IUSN', name: 'iShares MSCI World Small Cap (acc)', drift: 0.0003, beta: 1.05, vol: 0.006, start: 5.2 },
  { isin: 'IE00DEMO0004', symbol: 'EUNL', name: 'iShares Core MSCI World (acc)', drift: 0.0004, beta: 0.95, vol: 0.004, start: 76 },
  { isin: 'IE00DEMO0005', symbol: 'VWCE', name: 'Vanguard FTSE All-World (acc)', drift: 0.0004, beta: 0.93, vol: 0.004, start: 108 },
  { isin: 'IE00DEMO0006', symbol: 'SXR8', name: 'iShares Core S&P 500 (acc)', drift: 0.00045, beta: 1.0, vol: 0.004, start: 480 },
  { isin: 'IE00DEMO0007', symbol: 'IUSQ', name: 'iShares MSCI ACWI (acc)', drift: 0.00038, beta: 0.94, vol: 0.004, start: 77 },
  { isin: 'IE00DEMO0008', symbol: 'XDWD', name: 'Xtrackers MSCI World (acc)', drift: 0.0004, beta: 0.95, vol: 0.004, start: 100 },
  { isin: 'IE00DEMO0009', symbol: 'XMME', name: 'Xtrackers MSCI Emerging Markets (acc)', drift: 0.0002, beta: 0.85, vol: 0.006, start: 44 },
]

function mulberry32(seed: number) {
  let a = seed
  return () => {
    a |= 0
    a = (a + 0x6d2b79f5) | 0
    let t = Math.imul(a ^ (a >>> 15), 1 | a)
    t = (t + Math.imul(t ^ (t >>> 7), 61 | t)) ^ t
    return ((t ^ (t >>> 14)) >>> 0) / 4294967296
  }
}

function gaussian(rand: () => number): number {
  return Math.sqrt(-2 * Math.log(1 - rand())) * Math.cos(2 * Math.PI * rand())
}

/** Días hábiles (lunes a viernes) entre dos fechas, ambas incluidas. */
function businessDays(from: string, to: string): string[] {
  const days: string[] = []
  for (let d = from; d <= to; d = addDays(d, 1)) {
    const weekday = toDate(d).getUTCDay()
    if (weekday !== 0 && weekday !== 6) days.push(d)
  }
  return days
}

const DAYS = businessDays('2024-01-02', VALUATION)

interface Series { dates: string[]; closes: number[] }

function buildSeries(): Map<string, Series> {
  const market = mulberry32(7)
  const factor: number[] = []
  for (const day of DAYS) {
    let shock = 0
    // Una caída fuerte a finales de marzo y principios de abril de 2025, y rebote después.
    if (day >= '2025-03-24' && day <= '2025-04-08') shock = -0.0085
    if (day >= '2025-04-09' && day <= '2025-05-09') shock = 0.0042
    factor.push(gaussian(market) * 0.0065 + shock)
  }
  const result = new Map<string, Series>()
  ASSETS.forEach((asset, index) => {
    const own = mulberry32(100 + index)
    let close = asset.start
    const closes = DAYS.map((_, i) => {
      close *= 1 + asset.drift + asset.beta * factor[i] + gaussian(own) * asset.vol
      return close
    })
    result.set(asset.isin, { dates: DAYS, closes })
  })
  // VUAA cierra a 89,00 € el 08/04/2025, como en el diseño.
  const vuaa = result.get('IE00DEMO0001')!
  const k = 89 / vuaa.closes[vuaa.dates.indexOf('2025-04-08')]
  vuaa.closes = vuaa.closes.map((c) => c * k)
  for (const [isin, series] of result) {
    result.set(isin, { dates: series.dates, closes: series.closes.map((c) => Math.round(c * 100) / 100) })
  }
  return result
}

const SERIES = buildSeries()

function closeOnOrBefore(isin: string, date: string): { close: number; date: string } | null {
  const s = SERIES.get(isin)!
  let lo = 0
  let hi = s.dates.length - 1
  let found = -1
  while (lo <= hi) {
    const mid = (lo + hi) >> 1
    if (s.dates[mid] <= date) { found = mid; lo = mid + 1 } else hi = mid - 1
  }
  return found < 0 ? null : { close: s.closes[found], date: s.dates[found] }
}

function closesBetween(isin: string, from: string, to: string): { date: string; close: number }[] {
  const s = SERIES.get(isin)!
  const out: { date: string; close: number }[] = []
  s.dates.forEach((d, i) => { if (d >= from && d <= to) out.push({ date: d, close: s.closes[i] }) })
  return out
}

const round = (n: number, digits = 6) => Math.round(n * 10 ** digits) / 10 ** digits

// --- estado (en memoria) --------------------------------------------------------------------------

export interface State {
  portfolios: Portfolio[]
  instruments: Instrument[]
  trades: Trade[]
  cash: CashSegment[]
  settings: Settings
  nextTradeId: number
  nextCashId: number
}

export function initialState(): State {
  const instruments: Instrument[] = ASSETS.map((a) => ({
    isin: a.isin, name: a.name, launchDate: null, inCatalog: true,
    listings: [
      { role: 'referencia', market: 'XETRA', symbol: `${a.symbol}.DE` },
      { role: 'respaldo', market: 'MILAN', symbol: `${a.symbol}.MI` },
    ],
  }))
  const state: State = {
    portfolios: [{ id: 1, name: 'Cartera de demostración', demo: true }],
    instruments,
    trades: [],
    cash: [
      { id: 1, portfolioId: 1, name: 'Cuenta remunerada', since: '2025-01-02', balance: 3000, tae: 0.02 },
      { id: 2, portfolioId: 1, name: 'Cuenta remunerada', since: '2025-09-01', balance: 3050.4, tae: 0.02 },
    ],
    settings: { portfolioId: 1, defaultAlternative: 'IE00DEMO0005', staleDays: 5, priceDeviationPct: 5 },
    nextTradeId: 1,
    nextCashId: 3,
  }
  const plan: [string, string, 'buy' | 'sell', number, string | null][] = [
    ['2025-01-14', 'IE00DEMO0001', 'buy', 1000, 'Primera aportación: empiezo por el S&P 500.'],
    ['2025-02-11', 'IE00DEMO0004', 'buy', 1500, 'Quiero un núcleo global y barato.'],
    ['2025-04-08', 'IE00DEMO0001', 'buy', 1500, 'Los mercados cayeron fuerte esa semana. Mi plan era aportar igual, sin esperar al suelo.'],
    ['2025-06-10', 'IE00DEMO0003', 'buy', 1200, 'Algo de empresas pequeñas para diversificar.'],
    ['2025-08-12', 'IE00DEMO0002', 'buy', 1100, 'Mercados desarrollados fuera de EE. UU.'],
    ['2025-10-14', 'IE00DEMO0001', 'buy', 2000, 'Toca la aportación del trimestre. Está cerca de máximos, pero no intento adivinar el momento.'],
    ['2025-11-12', 'IE00DEMO0004', 'sell', 0, 'Reduzco un poco para tener efectivo.'],
  ]
  for (const [date, isin, type, amount, motive] of plan) {
    const close = closeOnOrBefore(isin, date)!.close
    let quantity = Math.round((amount / close) * 10000) / 10000
    if (type === 'sell') quantity = Math.round((held(state.trades, isin, date) / 2) * 10000) / 10000
    state.trades.push({
      id: state.nextTradeId++, portfolioId: 1, isin, date, type: type === 'buy' ? 'BUY' : 'SELL',
      quantity, price: close, commission: 0, amountEur: round(quantity * close, 2),
      motive, motiveNotedAt: motive ? `${date}T20:00:00Z` : null,
    })
  }
  return state
}

// --- FIFO -----------------------------------------------------------------------------------------

interface Lot { tradeId: number; date: string; quantity: number; price: number }

function lotsAt(trades: Trade[], isin: string, date: string): { lots: Lot[]; consumed: Map<number, Lot[]> } {
  const lots: Lot[] = []
  const consumed = new Map<number, Lot[]>()
  const ordered = trades.filter((t) => t.isin === isin && t.date <= date).sort((a, b) => a.date.localeCompare(b.date) || a.id - b.id)
  for (const t of ordered) {
    if (t.type === 'BUY') {
      lots.push({ tradeId: t.id, date: t.date, quantity: t.quantity, price: t.price })
    } else {
      let left = t.quantity
      const taken: Lot[] = []
      for (const lot of lots) {
        if (left <= 0) break
        const q = Math.min(lot.quantity, left)
        taken.push({ ...lot, quantity: q })
        lot.quantity -= q
        left -= q
      }
      consumed.set(t.id, taken)
    }
  }
  return { lots: lots.filter((l) => l.quantity > 1e-9), consumed }
}

function held(trades: Trade[], isin: string, date: string): number {
  return lotsAt(trades, isin, date).lots.reduce((s, l) => s + l.quantity, 0)
}

// --- valoración -----------------------------------------------------------------------------------

export function positions(state: State, portfolioId: number): Positions {
  const own = state.trades.filter((t) => t.portfolioId === portfolioId)
  const isins = [...new Set(own.map((t) => t.isin))]
  const list: Position[] = []
  for (const isin of isins) {
    const { lots } = lotsAt(own, isin, VALUATION)
    const quantity = lots.reduce((s, l) => s + l.quantity, 0)
    if (quantity <= 0) continue
    const close = closeOnOrBefore(isin, VALUATION)!
    const cost = lots.reduce((s, l) => s + l.quantity * l.price, 0)
    const value = quantity * close.close
    list.push({
      isin, name: state.instruments.find((i) => i.isin === isin)!.name, quantity: round(quantity, 8),
      close: close.close, closeDate: close.date, lastPriceDate: close.date,
      value: round(value), cost: round(cost), gain: round(value - cost), returnFraction: round(value / cost - 1, 8),
      previousCloseUsed: false, limitsValuationDate: false,
    })
  }
  const value = list.reduce((s, p) => s + p.value, 0)
  const cost = list.reduce((s, p) => s + p.cost, 0)
  return {
    portfolioId, valuationDate: VALUATION,
    daysSincePrice: Math.round((toDate(TODAY).getTime() - toDate(VALUATION).getTime()) / 86400000),
    stale: false, staleThresholdDays: state.settings.staleDays, positions: list,
    value: round(value), cost: round(cost), gain: round(value - cost),
    returnFraction: cost === 0 ? null : round(value / cost - 1, 8), withoutPrices: [], tradesAfterValuationDate: 0,
  }
}

function cashAt(segments: CashSegment[], date: string): number {
  const byName = new Map<string, CashSegment>()
  for (const s of segments.filter((x) => x.since <= date).sort((a, b) => a.since.localeCompare(b.since))) byName.set(s.name, s)
  let total = 0
  for (const s of byName.values()) {
    const days = (toDate(date).getTime() - toDate(s.since).getTime()) / 86400000
    total += s.balance * Math.pow(1 + (s.tae ?? 0), days / 365)
  }
  return total
}

export function evolution(state: State, portfolioId: number, only?: string): Evolution {
  const own = state.trades.filter((t) => t.portfolioId === portfolioId)
  const cash = only ? [] : state.cash.filter((c) => c.portfolioId === portfolioId)
  const firstDates = [...own.map((t) => t.date), ...cash.map((c) => c.since)].sort()
  const points: EvolutionPoint[] = []
  if (firstDates.length === 0) return { portfolioId, valuationDate: null, points }
  const isins = [...new Set(own.map((t) => t.isin))].filter((isin) => !only || isin === only)
  for (let d = firstDates[0]; d <= VALUATION; d = addDays(d, 1)) {
    let investments = 0
    let cost = 0
    for (const isin of isins) {
      const { lots } = lotsAt(own, isin, d)
      const q = lots.reduce((s, l) => s + l.quantity, 0)
      const c = lots.reduce((s, l) => s + l.quantity * l.price, 0)
      const close = closeOnOrBefore(isin, d)
      investments += close ? q * close.close : c
      cost += c
    }
    const c = cashAt(cash, d)
    points.push({
      date: d, investments: round(investments), cost: round(cost), gain: round(investments - cost),
      cash: round(c), patrimony: round(investments + c),
    })
  }
  return { portfolioId, valuationDate: VALUATION, points }
}

// --- revisión -------------------------------------------------------------------------------------

function horizons(isin: string, date: string, entry: number): HorizonResult[] {
  return [1, 3, 12].map((months) => {
    const target = addMonths(date, months)
    const available = target <= VALUATION
    const close = available ? closeOnOrBefore(isin, target) : null
    return {
      months, targetDate: target, available,
      returnFraction: close ? round(close.close / entry - 1, 8) : null, closeDate: close ? close.date : null,
    }
  })
}

function context(isin: string, date: string, entry: number) {
  const window = closesBetween(isin, addMonths(date, -12), date).map((p) => p.close)
  if (window.length < 60) return null
  const mean = window.reduce((s, c) => s + c, 0) / window.length
  const max = Math.max(...window)
  const min = Math.min(...window)
  return {
    positionVsMean: round(entry / mean - 1, 8),
    positionInRange: max === min ? 0 : round((entry - min) / (max - min), 8),
    distanceToMax: round(entry / max - 1, 8),
    months: 12,
    complete: true,
  }
}

export function review(state: State, id: number): Review | null {
  const trade = state.trades.find((t) => t.id === id)
  if (!trade) return null
  const entry = closeOnOrBefore(trade.isin, trade.date)!
  if (trade.type === 'SELL') {
    const { consumed } = lotsAt(state.trades.filter((t) => t.portfolioId === trade.portfolioId), trade.isin, trade.date)
    const lots = consumed.get(trade.id) ?? []
    const proceeds = trade.quantity * trade.price
    const now = closeOnOrBefore(trade.isin, VALUATION)!
    const ifHeld = trade.quantity * now.close
    const sale: SaleReview = {
      trade, valuationDate: VALUATION, exitClose: entry.close, exitCloseDate: entry.date,
      context: context(trade.isin, trade.date, entry.close), horizons: horizons(trade.isin, trade.date, entry.close),
      realizedGainEur: round(lots.reduce((s, l) => s + l.quantity * (trade.price - l.price), 0)),
      consumedLots: lots.map((l) => ({ purchaseTradeId: l.tradeId, purchaseDate: l.date, quantity: l.quantity, buyPrice: l.price })),
      proceedsEur: round(proceeds), valueIfHeldEur: round(ifHeld), valueIfHeldCloseDate: now.date,
      differenceEur: round(ifHeld - proceeds), notes: [],
    }
    return sale
  }
  const drawdownEnd = addMonths(trade.date, 12)
  const complete = drawdownEnd <= VALUATION
  const lowest = complete ? Math.min(...closesBetween(trade.isin, trade.date, drawdownEnd).map((p) => p.close)) : null
  const month = trade.date.slice(0, 7)
  const closes = closesBetween(trade.isin, `${month}-01`, endOfMonth(month)).map((p) => p.close)
  const available = closes.length > 0 && VALUATION >= endOfMonth(month)
  const mean = closes.reduce((s, c) => s + c, 0) / (closes.length || 1)
  const purchase: PurchaseReview = {
    trade, valuationDate: VALUATION, entryClose: entry.close, entryCloseDate: entry.date,
    context: context(trade.isin, trade.date, entry.close), horizons: horizons(trade.isin, trade.date, entry.close),
    worstDrawdown: { fraction: lowest === null ? null : round(Math.min(0, lowest / entry.close - 1), 8), complete },
    timing: {
      month, available, tradingDays: closes.length,
      percentileHigher: available ? round(closes.filter((c) => c > entry.close).length / closes.length, 8) : null,
      meanClose: available ? round(mean) : null,
      differenceFromMean: available ? round(entry.close / mean - 1, 8) : null,
    },
    notes: [],
  }
  return purchase
}

export function compare(state: State, id: number, alt: string | null): TradeComparison | { error: string } | null {
  const trade = state.trades.find((t) => t.id === id)
  if (!trade) return null
  if (trade.type !== 'BUY') return { error: 'COMPARAR_SOLO_COMPRAS' }
  const catalog = state.instruments.filter((i) => i.inCatalog).map((i) => i.isin).sort()
  const choice = alt ?? (state.settings.defaultAlternative && state.settings.defaultAlternative !== trade.isin
    ? state.settings.defaultAlternative : catalog.find((i) => i !== trade.isin)!)
  const instrument = state.instruments.find((i) => i.isin === choice)
  if (!instrument) return { error: 'ALTERNATIVA_DESCONOCIDA' }
  const own = closeOnOrBefore(trade.isin, trade.date)!
  const other = closeOnOrBefore(choice, trade.date)!
  const capital = trade.amountEur ?? trade.quantity * trade.price
  const list: HorizonComparison[] = [1, 3, 12].map((months) => {
    const target = addMonths(trade.date, months)
    if (target > VALUATION) {
      return { months, targetDate: target, available: false, ownReturn: null, altReturn: null, ownValueEur: null, altValueEur: null, differenceEur: null, differencePoints: null }
    }
    const ownReturn = closeOnOrBefore(trade.isin, target)!.close / own.close - 1
    const altReturn = closeOnOrBefore(choice, target)!.close / other.close - 1
    return {
      months, targetDate: target, available: true, ownReturn: round(ownReturn, 8), altReturn: round(altReturn, 8),
      ownValueEur: round(capital * (1 + ownReturn)), altValueEur: round(capital * (1 + altReturn)),
      differenceEur: round(capital * (altReturn - ownReturn)), differencePoints: round(altReturn - ownReturn, 8),
    }
  })
  return {
    trade, alternativeIsin: choice, alternativeName: instrument.name, capitalEur: round(capital),
    valuationDate: VALUATION, alternativeEntryClose: other.close, alternativeEntryCloseDate: other.date,
    horizons: list, notes: [],
  }
}

export function alternatives(state: State, id: number): TradeAlternatives | { error: string } | null {
  const trade = state.trades.find((t) => t.id === id)
  if (!trade) return null
  if (trade.type !== 'BUY') return { error: 'COMPARAR_SOLO_COMPRAS' }
  const catalog = state.instruments.filter((i) => i.inCatalog).map((i) => i.isin).sort().filter((isin) => isin !== trade.isin)
  const list: TradeComparison[] = []
  for (const isin of catalog) {
    const result = compare(state, id, isin)
    if (result && !('error' in result)) list.push(result)
  }
  const preferred = state.settings.defaultAlternative
  return {
    trade, capitalEur: round(trade.amountEur ?? trade.quantity * trade.price),
    defaultAlternative: list.find((c) => c.alternativeIsin === preferred)?.alternativeIsin ?? list[0]?.alternativeIsin ?? null,
    alternatives: list, skipped: [],
  }
}

// --- escenarios -----------------------------------------------------------------------------------

const MIN_WINDOWS = 250

function windowResults(isin: string, months: number): number[] {
  const s = SERIES.get(isin)!
  const last = s.dates[s.dates.length - 1]
  const results: number[] = []
  for (let i = 0; i < s.dates.length; i++) {
    const target = addMonths(s.dates[i], months)
    if (target > last) break
    results.push(closeOnOrBefore(isin, target)!.close / s.closes[i] - 1)
  }
  return results
}

function quantile(sorted: number[], q: number): number {
  const position = q * (sorted.length - 1)
  const low = Math.floor(position)
  const high = Math.ceil(position)
  return sorted[low] + (sorted[high] - sorted[low]) * (position - low)
}

function bins(sorted: number[]) {
  const min = sorted[0]
  const max = sorted[sorted.length - 1]
  const width = [0.01, 0.02, 0.05, 0.1, 0.2, 0.5, 1].find((w) => (max - min) / w <= 20) ?? 1
  const first = Math.floor(min / width + 1e-9)
  const last = Math.floor(max / width + 1e-9)
  const counts = new Array<number>(last - first + 1).fill(0)
  for (const r of sorted) counts[Math.min(Math.max(Math.floor(r / width + 1e-9) - first, 0), counts.length - 1)]++
  return counts.map((count, i) => ({ from: round((first + i) * width, 8), to: round((first + i + 1) * width, 8), count }))
}

function scenarioStats(isin: string, months: number): ScenarioStats {
  const s = SERIES.get(isin)!
  const results = windowResults(isin, months)
  const years = (toDate(s.dates[s.dates.length - 1]).getTime() - toDate(s.dates[0]).getTime()) / 86400000 / 365.25
  const enough = results.length >= MIN_WINDOWS
  const sorted = [...results].sort((a, b) => a - b)
  let peak = s.closes[0]
  let worst = 0
  const daily: number[] = []
  for (let i = 1; i < s.closes.length; i++) {
    daily.push(s.closes[i] / s.closes[i - 1] - 1)
    peak = Math.max(peak, s.closes[i])
    worst = Math.min(worst, s.closes[i] / peak - 1)
  }
  const mean = daily.reduce((a, b) => a + b, 0) / daily.length
  const variance = daily.reduce((a, b) => a + (b - mean) ** 2, 0) / (daily.length - 1)
  return {
    horizonMonths: months, windows: results.length, yearsOfHistory: round(years, 1),
    independentWindows: Math.floor(years * 12 / months), shortHistory: years < 5, enough,
    distribution: enough ? {
      min: round(sorted[0], 8), p10: round(quantile(sorted, 0.1), 8), median: round(quantile(sorted, 0.5), 8),
      p90: round(quantile(sorted, 0.9), 8), max: round(sorted[sorted.length - 1], 8),
      negativeShare: round(sorted.filter((r) => r < 0).length / sorted.length, 8), bins: bins(sorted),
    } : null,
    risk: { annualVolatility: round(Math.sqrt(variance * 252), 8), worstDrawdown: round(worst, 8) },
  }
}

export function scenarios(state: State, isin: string, months: number): Scenario | null {
  const instrument = state.instruments.find((i) => i.isin === isin)
  if (!instrument || !SERIES.has(isin)) return null
  const s = SERIES.get(isin)!
  return { isin, name: instrument.name, lastPriceDate: s.dates[s.dates.length - 1], scenarios: scenarioStats(isin, months) }
}

export function inProgress(state: State, portfolioId: number): InProgress[] {
  const own = state.trades.filter((t) => t.portfolioId === portfolioId)
  const rows: InProgress[] = []
  for (const isin of new Set(own.map((t) => t.isin))) {
    const name = state.instruments.find((i) => i.isin === isin)?.name ?? isin
    const last = closeOnOrBefore(isin, VALUATION)!
    for (const lot of lotsAt(own, isin, VALUATION).lots) {
      const entry = closeOnOrBefore(isin, lot.date)!
      const result = round(last.close / entry.close - 1, 8)
      const elapsed = monthsBetween(lot.date, last.date)
      if (elapsed < 1) {
        rows.push({ purchaseId: lot.tradeId, isin, name, date: lot.date, elapsedMonths: 0, returnFraction: result, percentile: null, windows: 0, shortHistory: true, available: false })
        continue
      }
      const windows = windowResults(isin, elapsed)
      const stats = scenarioStats(isin, elapsed)
      const percentile = stats.enough ? Math.floor(windows.filter((r) => r <= result).length * 100 / windows.length) : null
      rows.push({ purchaseId: lot.tradeId, isin, name, date: lot.date, elapsedMonths: elapsed, returnFraction: result, percentile, windows: windows.length, shortHistory: stats.shortHistory, available: stats.enough })
    }
  }
  return rows.sort((a, b) => a.date.localeCompare(b.date) || a.purchaseId - b.purchaseId)
}

/** Meses completos entre dos fechas (como `ChronoUnit.MONTHS.between`). */
function monthsBetween(from: string, to: string): number {
  const a = toDate(from)
  const b = toDate(to)
  let months = (b.getUTCFullYear() - a.getUTCFullYear()) * 12 + b.getUTCMonth() - a.getUTCMonth()
  if (b.getUTCDate() < a.getUTCDate()) months--
  return months
}

// --- precios --------------------------------------------------------------------------------------

export function history(state: State, isin: string, portfolioId: number | null, from: string | null): PriceHistory | null {
  const instrument = state.instruments.find((i) => i.isin === isin)
  if (!instrument) return null
  const points = closesBetween(isin, from ?? '0000-01-01', VALUATION).map((p) => ({ ...p, backup: false }))
  const trades = portfolioId === null ? [] : state.trades
    .filter((t) => t.portfolioId === portfolioId && t.isin === isin)
    .map((t) => ({ id: t.id, date: t.date, type: t.type === 'BUY' ? ('buy' as const) : ('sell' as const), quantity: t.quantity, price: t.price }))
  return { isin, name: instrument.name, points, trades }
}

export function priceStatus(state: State): PriceStatus[] {
  const rows: PriceStatus[] = []
  for (const i of state.instruments) {
    const s = SERIES.get(i.isin)!
    for (const l of i.listings) {
      const reference = l.role === 'referencia'
      rows.push({
        isin: i.isin, name: i.name, role: l.role, market: l.market, symbol: l.symbol,
        firstDate: reference ? s.dates[0] : null, lastDate: reference ? VALUATION : null,
        ageDays: reference ? 3 : null, lastDownloadAt: reference ? `${TODAY}T07:30:00Z` : null, lastError: null,
        backupDeviation: reference ? null : 0.0031,
      })
    }
  }
  return rows
}
