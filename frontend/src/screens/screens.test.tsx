import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen } from '@testing-library/react'
import { MemoryRouter } from 'react-router-dom'
import { describe, expect, it } from 'vitest'
import { DataSourceProvider } from '../api/context.tsx'
import type { DataSource } from '../api/source.ts'
import type { CashSegment, HorizonComparison, Instrument, Trade, TradeAlternatives, TradeComparison } from '../api/types.ts'
import { PortfolioProvider } from '../state/portfolio.tsx'
import Comparador from './Comparador.tsx'
import Efectivo from './Efectivo.tsx'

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
