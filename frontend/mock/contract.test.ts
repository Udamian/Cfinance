// @vitest-environment node
import { readdirSync, readFileSync } from 'node:fs'
import { join } from 'node:path'
import { fileURLToPath } from 'node:url'
import { describe, expect, it } from 'vitest'

/**
 * Contrato entre el backend y el front: cada interfaz de `src/api/types.ts` tiene que tener los mismos campos, y del
 * mismo tipo básico, que el registro Java que viaja en la API. Es una comprobación sobre el código fuente: no
 * necesita arrancar nada, así que CI la pasa junto a las demás pruebas del front.
 */

/** Interfaz del front → `Fichero.Registro` de Java. */
const PAIRS: Record<string, string> = {
  ValidationIssue: 'ValidationIssue',
  ApiErrors: 'ApiErrors',
  Portfolio: 'PortfolioView',
  Settings: 'SettingsView',
  SettingsRequest: 'SettingsRequest',
  Listing: 'InstrumentView.ListingView',
  Instrument: 'InstrumentView',
  InstrumentRequest: 'InstrumentRequest',
  PriceStatus: 'PriceStatusView',
  PricePoint: 'PriceHistoryView.Point',
  PriceMark: 'PriceHistoryView.Mark',
  PriceHistory: 'PriceHistoryView',
  Trade: 'TradeView',
  TradeRequest: 'TradeRequest',
  TradeCreated: 'TradeCreated',
  ReviewNote: 'TradeReview.NoteView',
  EntryContext: 'TradeReview.ContextView',
  HorizonResult: 'TradeReview.HorizonView',
  TimingView: 'TradeReview.TimingView',
  PurchaseReview: 'TradeReview',
  ConsumedLot: 'SaleReview.ConsumedLotView',
  SaleReview: 'SaleReview',
  HorizonComparison: 'HorizonComparison',
  TradeComparison: 'TradeComparison',
  TradeAlternatives: 'TradeAlternatives',
  ScenarioBin: 'ScenarioStats.Bin',
  ScenarioDistribution: 'ScenarioStats.Distribution',
  ScenarioStats: 'ScenarioStats',
  Scenario: 'ScenarioView',
  InProgress: 'InProgressView',
  Position: 'Valuation.Position',
  Positions: 'PositionsView',
  EvolutionPoint: 'EvolutionCalculator.Point',
  Evolution: 'EvolutionView',
  CashSegment: 'CashView',
  CashRequest: 'CashRequest',
  BackupFile: 'BackupFile',
  RestoreResult: 'RestoreResult',
}

type Kind = 'number' | 'string' | 'boolean' | 'array' | 'object'
type Shape = Record<string, Kind>

const root = (path: string) => fileURLToPath(new URL(path, import.meta.url))

const stripComments = (source: string) => source.replace(/\/\*[\s\S]*?\*\//g, '').replace(/\/\/[^\n]*/g, '')

/** Parte un texto por un separador sin cortar dentro de `<>`, `()` ni `{}`. */
function split(body: string, separators: string): string[] {
  const parts: string[] = []
  let depth = 0
  let current = ''
  for (const char of body) {
    if ('<({'.includes(char)) depth++
    if ('>)}'.includes(char)) depth--
    if (depth === 0 && separators.includes(char)) {
      parts.push(current)
      current = ''
    } else current += char
  }
  parts.push(current)
  return parts.map((p) => p.trim()).filter((p) => p !== '')
}

/** El texto entre el delimitador de apertura en `open` y su pareja. */
function enclosed(source: string, open: number, opening: string, closing: string): string {
  let depth = 0
  for (let i = open; i < source.length; i++) {
    if (source[i] === opening) depth++
    if (source[i] === closing && --depth === 0) return source.slice(open + 1, i)
  }
  throw new Error(`Falta ${closing}`)
}

function javaKind(type: string): Kind {
  if (/^(int|long|double|Integer|Long|Double|BigDecimal)$/.test(type)) return 'number'
  if (/^(boolean|Boolean)$/.test(type)) return 'boolean'
  if (/^(List|Set)</.test(type)) return 'array'
  // Fechas, instantes y enumerados viajan como texto.
  if (/^(String|LocalDate|Instant|OffsetDateTime|TradeType)$/.test(type)) return 'string'
  return 'object'
}

function javaRecords(): Map<string, Shape> {
  const records = new Map<string, Shape>()
  const base = root('../../backend/src/main/java/com/cfinance/backend/')
  for (const file of readdirSync(base, { recursive: true, encoding: 'utf8' })) {
    if (!file.endsWith('.java')) continue
    const source = stripComments(readFileSync(join(base, file), 'utf8'))
    const outer = file.split(/[\\/]/).pop()!.replace('.java', '')
    for (const match of source.matchAll(/\brecord\s+(\w+)\s*(?:<[^>]*>)?\s*\(/g)) {
      const components = split(enclosed(source, match.index + match[0].length - 1, '(', ')'), ',')
      const shape: Shape = {}
      for (const component of components) {
        const words = component.replace(/@\w+(\([^)]*\))?\s*/g, '').split(/\s+/)
        const name = words.pop()!
        shape[name] = javaKind(words.join(''))
      }
      records.set(match[1] === outer ? outer : `${outer}.${match[1]}`, shape)
    }
  }
  return records
}

function tsKind(type: string): Kind {
  const main = type.split('|').map((t) => t.trim()).filter((t) => t !== 'null')[0]
  if (main.endsWith('[]')) return 'array'
  if (main === 'number') return 'number'
  if (main === 'boolean') return 'boolean'
  if (main === 'string' || main === 'IsoDate' || main === 'TradeType' || main.startsWith("'")) return 'string'
  return 'object'
}

function tsInterfaces(): Map<string, Shape> {
  const source = stripComments(readFileSync(root('../src/api/types.ts'), 'utf8'))
  const interfaces = new Map<string, Shape>()
  for (const match of source.matchAll(/export interface (\w+)\s*\{/g)) {
    const shape: Shape = {}
    for (const member of split(enclosed(source, match.index + match[0].length - 1, '{', '}'), ';\n')) {
      const field = member.match(/^(\w+)\??\s*:\s*([\s\S]+)$/)
      if (field) shape[field[1]] = tsKind(field[2])
    }
    interfaces.set(match[1], shape)
  }
  return interfaces
}

describe('contrato de la API', () => {
  const java = javaRecords()
  const front = tsInterfaces()

  it('todas las interfaces del front están emparejadas con un registro de Java', () => {
    expect([...front.keys()].sort()).toEqual(Object.keys(PAIRS).sort())
  })

  it.each(Object.entries(PAIRS))('%s tiene los mismos campos que %s', (name, record) => {
    expect(java.get(record), `no existe el registro ${record}`).toBeDefined()
    expect(Object.keys(front.get(name)!).length).toBeGreaterThan(0)
    expect(front.get(name)).toEqual(java.get(record))
  })
})
