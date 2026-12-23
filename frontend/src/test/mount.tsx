import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render } from '@testing-library/react'
import type { ReactNode } from 'react'
import { MemoryRouter } from 'react-router-dom'
import { DataSourceProvider } from '../api/context.tsx'
import type { DataSource } from '../api/source.ts'
import { PortfolioProvider } from '../state/portfolio.tsx'

/** Monta una pantalla con los mismos proveedores que la aplicación y sin reintentos. */
export function mount(ui: ReactNode, source: DataSource, url = '/') {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  return render(
    <DataSourceProvider source={source}>
      <QueryClientProvider client={client}>
        <MemoryRouter initialEntries={[url]}>
          <PortfolioProvider>{ui}</PortfolioProvider>
        </MemoryRouter>
      </QueryClientProvider>
    </DataSourceProvider>,
  )
}
