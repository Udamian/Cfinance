import type {
  BackupFile,
  CashRequest,
  CashSegment,
  Evolution,
  Instrument,
  InstrumentRequest,
  IsoDate,
  Portfolio,
  PriceHistory,
  PriceStatus,
  Positions,
  RestoreResult,
  Review,
  Settings,
  SettingsRequest,
  Trade,
  InProgress,
  Scenario,
  TradeAlternatives,
  TradeComparison,
  TradeCreated,
  TradeRequest,
  ValidationIssue,
} from './types.ts'

/**
 * Todo lo que el front necesita de los datos (documento v2.0, sección 6.2). Hay dos implementaciones:
 * la API REST local (`HttpSource`) y, en la demo, ficheros JSON precalculados. Las pantallas no saben cuál usan.
 * Las operaciones de escritura solo existen en modo local; en la demo `readOnly` es verdadero.
 */
export interface DataSource {
  readonly readOnly: boolean
  /** Solo en la demo pública: de cuándo son los datos. */
  demo?(): Promise<DemoMeta>

  portfolios(): Promise<Portfolio[]>
  createPortfolio(name: string): Promise<Portfolio>

  instruments(): Promise<Instrument[]>
  createInstrument(request: InstrumentRequest): Promise<Instrument>
  updateInstrument(isin: string, request: InstrumentRequest): Promise<Instrument>
  priceHistory(isin: string, options: { portfolioId?: number; from?: IsoDate }): Promise<PriceHistory>
  priceStatus(): Promise<PriceStatus[]>

  trades(portfolioId: number): Promise<Trade[]>
  createTrade(request: TradeRequest): Promise<TradeCreated>
  updateTrade(id: number, request: TradeRequest): Promise<TradeCreated>
  deleteTrade(id: number): Promise<void>
  review(tradeId: number): Promise<Review>
  compare(tradeId: number, alternativeIsin?: string): Promise<TradeComparison>
  /** La compra frente a todo el catálogo: es lo que usa el Comparador (y el fichero `compare.json` de la demo). */
  alternatives(tradeId: number): Promise<TradeAlternatives>
  /** Lo que dio un activo en todos los días posibles de compra, solo hacia atrás. */
  scenarios(isin: string, horizonMonths: number): Promise<Scenario>
  /** Las compras abiertas de la cartera situadas en la historia del mismo activo al mismo plazo. */
  inProgress(portfolioId: number): Promise<InProgress[]>

  positions(portfolioId: number): Promise<Positions>
  /** Con `isin`, solo ese instrumento (sin efectivo); sin él, toda la cartera. */
  evolution(portfolioId: number, isin?: string): Promise<Evolution>

  cash(portfolioId: number): Promise<CashSegment[]>
  createCash(request: CashRequest): Promise<CashSegment>
  updateCash(id: number, request: CashRequest): Promise<CashSegment>
  deleteCash(id: number): Promise<void>

  settings(portfolioId: number): Promise<Settings>
  updateSettings(portfolioId: number, request: SettingsRequest): Promise<Settings>

  exportBackup(portfolioId: number): Promise<BackupFile>
  restoreBackup(file: unknown): Promise<RestoreResult>
}

/** Cabecera de los datos de la demo pública (`meta.json`). */
export interface DemoMeta {
  cutOffDate: IsoDate
  generatedOn: IsoDate
  source: string
  portfolioNotice: string
}

/** Error de la API con los avisos de validación que devolvió el backend (`{"errors": [...]}`). */
export class ApiError extends Error {
  readonly status: number
  readonly issues: ValidationIssue[]

  constructor(status: number, issues: ValidationIssue[], message?: string) {
    super(message ?? issues.map((issue) => issue.message).join(' ') ?? `Error ${status}`)
    this.name = 'ApiError'
    this.status = status
    this.issues = issues
  }

  /** Mensajes por campo, para pintarlos junto al control. Los que no tienen campo van con la clave `''`. */
  byField(): Record<string, string[]> {
    const result: Record<string, string[]> = {}
    for (const issue of this.issues) {
      const key = issue.field ?? ''
      ;(result[key] ??= []).push(issue.message)
    }
    return result
  }
}
