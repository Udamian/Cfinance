import { createContext, useContext, type ReactNode } from 'react'
import type { DataSource } from './source.ts'

const Context = createContext<DataSource | null>(null)

export function DataSourceProvider({ source, children }: { source: DataSource; children: ReactNode }) {
  return <Context.Provider value={source}>{children}</Context.Provider>
}

export function useDataSource(): DataSource {
  const source = useContext(Context)
  if (source === null) throw new Error('Falta DataSourceProvider')
  return source
}
