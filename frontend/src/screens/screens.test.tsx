import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen } from '@testing-library/react'
import { MemoryRouter } from 'react-router-dom'
import { describe, expect, it } from 'vitest'
import { DataSourceProvider } from '../api/context.tsx'
import type { DataSource } from '../api/source.ts'
import type { CashSegment, InProgress, Scenario, HorizonComparison, Instrument, Trade, TradeAlternatives, TradeComparison } from '../api/types.ts'
import { PortfolioProvider } from '../state/portfolio.tsx'
import Comparador from './Comparador.tsx'
import Efectivo from './Efectivo.tsx'
import Escenarios from './Escenarios.tsx'

function instrument(isin: string, symbol: string, name: string): Instrument {
  return { isin, name, launchDate: null, inCatalog: true, listings: [{ role: 'referencia', market: 'XETRA', symbol: `${symbol}.DE` }] }
}

const trade: Trade = {
  id: 1, portfolioId: 1, isin: 'AAA', date: '2025-10-14', type: 'BUY', quantity: 10, price: 100, commission: 0,
  amountEur: 1000, motive: null, motiveNotedAt: null,
} as Trade

function horizons(altReturn: number): HorizonComparison[] {
  return [{
    months: 12, targetDate: '2026-10-14', available: true, ownReturn: 0.1, altReturn,
    ownValueEur: 1100, altValueEur: 1000 * (1 + altReturn), differenceEur: 1000 * (altReturn - 0.1), differencePoints: altReturn - 0.1,
  }]
}

function comparison(isin: string, name: string, altReturn: number): TradeComparison {
  return {
    trade, alternativeIsin: isin, alternativeName: name, capitalEur: 1000, valuationDate: '2026-12-04',
    alternativeEntryClose: 50, alternativeEntryCloseDate: '2025-10-14', horizons: horizons(altReturn), notes: [],
  }
}

function source(overrides: Partial<DataSource>): DataSource {
  const base = {
    readOnly: false,
    portfolios: async () => [{ id: 1, name: 'Prueba', demo: true }],
    instruments: async () => [instrument('AAA', 'AAA', 'Activo A'), instrument('BBB', 'BBB', 'Activo B'), instrument('CCC', 'CCC', 'Activo C')],
    trades: async () => [trade],
    positions: async () => ({ valuationDate: '2026-12-04' }),
  }
  return { ...base, ...overrides } as unknown as DataSource
}

function mount(ui: React.ReactNode, dataSource: DataSource) {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  return render(
    <DataSourceProvider source={dataSource}>
      <QueryClientProvider client={client}>
        <MemoryRouter>
          <PortfolioProvider>{ui}</PortfolioProvider>
        </MemoryRouter>
      </QueryClientProvider>
    </DataSourceProvider>,
  )
}

describe('Comparador', () => {
  it('cuenta cuántas alternativas superaron a la compra y las lista todas', async () => {
    const data: TradeAlternatives = {
      trade, capitalEur: 1000, defaultAlternative: 'BBB', skipped: [],
      alternatives: [comparison('BBB', 'Activo B', 0.2), comparison('CCC', 'Activo C', 0.05)],
    }
    mount(<Comparador />, source({ alternatives: async () => data }))
    expect(await screen.findByText(/1 de las 2 alternativas del catálogo superó a tu compra y 1 quedó por debajo/)).toBeInTheDocument()
    expect(screen.getByText('Activo B')).toBeInTheDocument()
    expect(screen.getByText('Activo C')).toBeInTheDocument()
    expect(screen.getByText(/por defecto/)).toBeInTheDocument()
  })

  it('avisa cuando ninguna alternativa tiene precios ese día', async () => {
    const data: TradeAlternatives = { trade, capitalEur: 1000, defaultAlternative: null, skipped: [{ isin: 'BBB', name: 'Activo B', reason: 'No tenía precios.' }], alternatives: [] }
    mount(<Comparador />, source({ alternatives: async () => data }))
    expect(await screen.findByText(/No hay otro instrumento del catálogo/)).toBeInTheDocument()
    expect(screen.getByText(/Sin comparar: Activo B/)).toBeInTheDocument()
  })
})

describe('Efectivo', () => {
  const segments: CashSegment[] = [
    { id: 1, portfolioId: 1, name: 'Cuenta remunerada', since: '2025-01-01', balance: 2000, tae: 0.025 },
    { id: 2, portfolioId: 1, name: 'Cuenta remunerada', since: '2025-06-15', balance: 3000, tae: 0.02 },
  ]

  it('marca el tramo vigente y destaca el cambio de TAE', async () => {
    mount(<Efectivo />, source({ cash: async () => segments }))
    expect(await screen.findByText(/paga un 2,00\s?% TAE; el primero pagaba un 2,50\s?%/)).toBeInTheDocument()
    expect(screen.getByText('Vigente')).toBeInTheDocument()
    expect(screen.getByText('Cerrado')).toBeInTheDocument()
  })

  it('en modo solo lectura no ofrece el formulario ni borrar', async () => {
    mount(<Efectivo />, source({ readOnly: true, cash: async () => segments }))
    await screen.findByText('Vigente')
    expect(screen.queryByRole('button', { name: /Añadir tramo/ })).toBeNull()
    expect(screen.queryByRole('button', { name: /Borrar/ })).toBeNull()
  })
})

describe('Escenarios', () => {
  const stats = (enough: boolean): Scenario => ({
    isin: 'AAA', name: 'Activo A', lastPriceDate: '2026-12-04',
    scenarios: {
      horizonMonths: 12, windows: enough ? 503 : 40, yearsOfHistory: 2.9, independentWindows: 2, shortHistory: true, enough,
      distribution: enough ? {
        min: 0.02, p10: 0.05, median: 0.13, p90: 0.2, max: 0.25, negativeShare: 0.14,
        bins: [{ from: 0, to: 0.1, count: 10 }, { from: 0.1, to: 0.2, count: 30 }, { from: 0.2, to: 0.3, count: 5 }],
      } : null,
      risk: { annualVolatility: 0.117, worstDrawdown: -0.143 },
    },
  })
  const row = (over: Partial<InProgress>): InProgress => ({
    purchaseId: 1, isin: 'AAA', name: 'Activo A', date: '2025-01-14', elapsedMonths: 22, returnFraction: 0.18, percentile: 14,
    windows: 300, shortHistory: true, available: true, ...over,
  })

  it('resume la distribución y sitúa las compras abiertas', async () => {
    mount(<Escenarios />, source({ scenarios: async () => stats(true), inProgress: async () => [row({})] }))
    expect(await screen.findByText(/el 14\s?% terminó\s+en negativo y la mediana fue \+13,0\s?%/)).toBeInTheDocument()
    expect(await screen.findByText('p14')).toBeInTheDocument()
    expect(screen.getByText(/Aviso fijo/)).toBeInTheDocument()
  })

  it('no muestra la distribución con pocas ventanas y lo explica', async () => {
    mount(<Escenarios />, source({ scenarios: async () => stats(false), inProgress: async () => [row({ percentile: null, available: false, windows: 40 })] }))
    expect(await screen.findByText(/Solo hay 40 ventanas de 12 meses y hacen falta al menos 250/)).toBeInTheDocument()
    expect(await screen.findByText(/40 ventanas, pocas para situarla/)).toBeInTheDocument()
  })
})
