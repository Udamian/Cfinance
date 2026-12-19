/**
 * Tipos de la API local. Reflejan los registros Java del backend (paquete com.cfinance.backend).
 * Hasta que se generen desde el OpenAPI (`npm run api:types`, perfil `swagger`), este fichero es la fuente
 * del front y los datos de pruebas (`mock/`) lo respetan, de modo que `tsc` avisa si se desalinean.
 *
 * Convenciones del backend: fechas ISO (`2025-04-08`); importes en euros; rentabilidades como fracción
 * (0,0345 = 3,45 %); `null` cuando el dato no está disponible, nunca un cero inventado.
 */

export type IsoDate = string

export interface ValidationIssue {
  code: string
  field: string | null
  message: string
}

export interface ApiErrors {
  errors: ValidationIssue[]
}

// --- carteras y ajustes -------------------------------------------------------------------------

export interface Portfolio {
  id: number
  name: string
  demo: boolean
}

export interface Settings {
  portfolioId: number
  defaultAlternative: string | null
  staleDays: number
  priceDeviationPct: number
}

export interface SettingsRequest {
  defaultAlternative: string | null
  staleDays: number
  priceDeviationPct: number
}

// --- instrumentos y precios ---------------------------------------------------------------------

export interface Listing {
  role: 'referencia' | 'respaldo'
  market: string
  symbol: string
}

export interface Instrument {
  isin: string
  name: string
  launchDate: IsoDate | null
  inCatalog: boolean
  listings: Listing[]
}

export interface InstrumentRequest {
  isin?: string
  name: string
  accumulating: boolean
  launchDate: IsoDate | null
  referenceSymbol: string
  backupSymbol: string | null
}

export interface PriceStatus {
  isin: string
  name: string
  role: 'referencia' | 'respaldo'
  market: string
  symbol: string
  firstDate: IsoDate | null
  lastDate: IsoDate | null
  ageDays: number | null
  lastDownloadAt: string | null
  lastError: string | null
  backupDeviation: number | null
}

export interface PricePoint {
  date: IsoDate
  close: number
  backup: boolean
}

export interface PriceMark {
  id: number
  date: IsoDate
  type: 'buy' | 'sell'
  quantity: number
  price: number
}

export interface PriceHistory {
  isin: string
  name: string
  points: PricePoint[]
  trades: PriceMark[]
}

// --- operaciones --------------------------------------------------------------------------------

export type TradeType = 'BUY' | 'SELL'

export interface Trade {
  id: number
  portfolioId: number
  isin: string
  date: IsoDate
  type: TradeType
  quantity: number
  price: number
  commission: number | null
  amountEur: number | null
  motive: string | null
  motiveNotedAt: string | null
}

/** Cuerpo de alta y edición. `type` acepta `buy`/`sell` y `compra`/`venta`. */
export interface TradeRequest {
  portfolioId: number
  isin: string
  date: IsoDate
  type: 'buy' | 'sell'
  quantity: number
  price: number
  commission: number | null
  amountEur: number | null
  motive: string | null
}

export interface TradeCreated {
  trade: Trade
  warnings: ValidationIssue[]
}

// --- revisión de operaciones ----------------------------------------------------------------------

export interface ReviewNote {
  code: string
  detail: string | null
}

export interface EntryContext {
  positionVsMean: number
  positionInRange: number
  distanceToMax: number
  months: number
  complete: boolean
}

export interface HorizonResult {
  months: number
  targetDate: IsoDate
  available: boolean
  returnFraction: number | null
  closeDate: IsoDate | null
}

export interface TimingView {
  month: string
  available: boolean
  tradingDays: number
  percentileHigher: number | null
  meanClose: number | null
  differenceFromMean: number | null
}

export interface PurchaseReview {
  trade: Trade
  valuationDate: IsoDate
  entryClose: number
  entryCloseDate: IsoDate
  context: EntryContext | null
  horizons: HorizonResult[]
  worstDrawdown: { fraction: number | null; complete: boolean }
  timing: TimingView | null
  notes: ReviewNote[]
}

export interface ConsumedLot {
  purchaseTradeId: number
  purchaseDate: IsoDate
  quantity: number
  buyPrice: number
}

export interface SaleReview {
  trade: Trade
  valuationDate: IsoDate
  exitClose: number
  exitCloseDate: IsoDate
  context: EntryContext | null
  horizons: HorizonResult[]
  realizedGainEur: number
  consumedLots: ConsumedLot[]
  proceedsEur: number
  valueIfHeldEur: number | null
  valueIfHeldCloseDate: IsoDate | null
  differenceEur: number | null
  notes: ReviewNote[]
}

export type Review = PurchaseReview | SaleReview

export function isSaleReview(review: Review): review is SaleReview {
  return 'exitClose' in review
}

// --- comparador ---------------------------------------------------------------------------------

export interface HorizonComparison {
  months: number
  targetDate: IsoDate
  available: boolean
  ownReturn: number | null
  altReturn: number | null
  ownValueEur: number | null
  altValueEur: number | null
  differenceEur: number | null
  differencePoints: number | null
}

export interface TradeComparison {
  trade: Trade
  alternativeIsin: string
  alternativeName: string
  capitalEur: number
  valuationDate: IsoDate
  alternativeEntryClose: number
  alternativeEntryCloseDate: IsoDate
  horizons: HorizonComparison[]
  notes: ReviewNote[]
}

export interface TradeAlternatives {
  trade: Trade
  capitalEur: number
  /** ISIN de la alternativa de los ajustes (o la siguiente del catálogo); null si ninguna tiene datos. */
  defaultAlternative: string | null
  alternatives: TradeComparison[]
  skipped: { isin: string; name: string; reason: string }[]
}

// --- escenarios ---

export interface ScenarioBin { from: number; to: number; count: number }

export interface ScenarioDistribution {
  min: number; p10: number; median: number; p90: number; max: number
  negativeShare: number
  bins: ScenarioBin[]
}

export interface ScenarioStats {
  horizonMonths: number
  windows: number
  yearsOfHistory: number
  independentWindows: number
  shortHistory: boolean
  /** Hay ventanas suficientes para mostrar la distribución. */
  enough: boolean
  distribution: ScenarioDistribution | null
  risk: { annualVolatility: number; worstDrawdown: number } | null
}

export interface Scenario { isin: string; name: string; lastPriceDate: string; scenarios: ScenarioStats }

export interface InProgress {
  purchaseId: number
  isin: string
  name: string
  date: string
  elapsedMonths: number
  returnFraction: number | null
  percentile: number | null
  windows: number
  shortHistory: boolean
  available: boolean
}

// --- valoración ---------------------------------------------------------------------------------

export interface Position {
  isin: string
  name: string
  quantity: number
  close: number
  closeDate: IsoDate
  lastPriceDate: IsoDate
  value: number
  cost: number
  gain: number
  returnFraction: number | null
  previousCloseUsed: boolean
  limitsValuationDate: boolean
}

export interface Positions {
  portfolioId: number
  valuationDate: IsoDate | null
  daysSincePrice: number | null
  stale: boolean
  staleThresholdDays: number
  positions: Position[]
  value: number
  cost: number
  gain: number
  returnFraction: number | null
  withoutPrices: string[]
  tradesAfterValuationDate: number
}

export interface EvolutionPoint {
  date: IsoDate
  investments: number
  cost: number
  gain: number
  cash: number
  patrimony: number
}

export interface Evolution {
  portfolioId: number
  valuationDate: IsoDate | null
  points: EvolutionPoint[]
}

// --- efectivo -----------------------------------------------------------------------------------

export interface CashSegment {
  id: number
  portfolioId: number
  name: string
  since: IsoDate
  balance: number
  tae: number | null
}

export interface CashRequest {
  portfolioId: number
  name: string
  since: IsoDate
  balance: number
  tae: number | null
}

// --- copia de seguridad -------------------------------------------------------------------------

export interface BackupFile {
  format: string
  version: number
  exportedAt: string
  portfolio: { name: string; demo: boolean }
  settings: { defaultAlternative: string | null; staleDays: number | null; priceDeviationPct: number | null }
  trades: unknown[]
  cash: unknown[]
}

export interface RestoreResult {
  portfolio: Portfolio
  trades: number
  cash: number
  warnings: ValidationIssue[]
}
