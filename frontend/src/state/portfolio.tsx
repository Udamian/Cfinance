import { createContext, useCallback, useContext, useMemo, useState, type FormEvent, type ReactNode } from 'react'
import { useCreatePortfolio, usePortfolios } from '../api/hooks.ts'
import type { Portfolio } from '../api/types.ts'
import { Loading, ErrorNote } from '../components/states.tsx'

const STORAGE_KEY = 'cfinance.portfolio'

interface PortfolioState {
  portfolio: Portfolio
  portfolios: Portfolio[]
  select(id: number): void
}

const Context = createContext<PortfolioState | null>(null)

function remembered(): number | null {
  try {
    const value = window.localStorage.getItem(STORAGE_KEY)
    return value === null ? null : Number(value)
  } catch {
    return null
  }
}

function remember(id: number): void {
  try {
    window.localStorage.setItem(STORAGE_KEY, String(id))
  } catch {
    // Sin almacenamiento (ventana privada): la elección dura lo que dure la sesión.
  }
}

/**
 * Elige la cartera con la que trabaja la aplicación. Si todavía no hay ninguna, pide un nombre y la crea:
 * todas las pantallas necesitan una cartera.
 */
export function PortfolioProvider({ children }: { children: ReactNode }) {
  const portfolios = usePortfolios()
  const [chosen, setChosen] = useState<number | null>(remembered)

  const select = useCallback((id: number) => {
    remember(id)
    setChosen(id)
  }, [])

  const value = useMemo<PortfolioState | null>(() => {
    const list = portfolios.data
    if (!list || list.length === 0) return null
    const portfolio = list.find((p) => p.id === chosen) ?? list[0]
    return { portfolio, portfolios: list, select }
  }, [portfolios.data, chosen, select])

  if (portfolios.isPending) return <Loading />
  if (portfolios.isError) return <ErrorNote error={portfolios.error} />
  if (value === null) return <FirstPortfolio />
  return <Context.Provider value={value}>{children}</Context.Provider>
}

export function usePortfolio(): PortfolioState {
  const value = useContext(Context)
  if (value === null) throw new Error('Falta PortfolioProvider')
  return value
}

function FirstPortfolio() {
  const create = useCreatePortfolio()
  const [name, setName] = useState('Mi cartera')

  function submit(event: FormEvent) {
    event.preventDefault()
    create.mutate(name.trim())
  }

  return (
    <main className="page narrow">
      <h1 className="serif title">Empecemos por tu cartera</h1>
      <p className="muted">Aún no hay ninguna. Ponle un nombre; podrás cambiarlo más adelante.</p>
      <form onSubmit={submit} className="form">
        <label className="field">
          <span>Nombre</span>
          <input value={name} onChange={(event) => setName(event.target.value)} maxLength={80} required />
        </label>
        {create.isError && <ErrorNote error={create.error} />}
        <button type="submit" className="action" disabled={create.isPending || name.trim() === ''}>
          Crear cartera
        </button>
      </form>
    </main>
  )
}
