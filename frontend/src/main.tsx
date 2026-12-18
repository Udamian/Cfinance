import { StrictMode } from 'react'
import { createRoot } from 'react-dom/client'
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { HashRouter } from 'react-router-dom'
import './index.css'
import { DataSourceProvider } from './api/context.tsx'
import { httpSource } from './api/http.ts'
import App from './App.tsx'
import { PortfolioProvider } from './state/portfolio.tsx'

const queryClient = new QueryClient({
  defaultOptions: { queries: { staleTime: 30_000, retry: false, refetchOnWindowFocus: false } },
})

createRoot(document.getElementById('root')!).render(
  <StrictMode>
    <DataSourceProvider source={httpSource(import.meta.env.VITE_API_BASE ?? '/api')}>
      <QueryClientProvider client={queryClient}>
        <HashRouter>
          <PortfolioProvider>
            <App />
          </PortfolioProvider>
        </HashRouter>
      </QueryClientProvider>
    </DataSourceProvider>
  </StrictMode>,
)
