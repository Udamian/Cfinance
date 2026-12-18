import { ApiError } from '../api/source.ts'

/** Estados de carga, error y vacío: texto plano y sin dibujos (design.md, sección 14). */

export function Loading({ label = 'Cargando…' }: { label?: string }) {
  return <p className="state muted" role="status">{label}</p>
}

export function Empty({ children }: { children: string }) {
  return <p className="state muted">{children}</p>
}

export function ErrorNote({ error }: { error: unknown }) {
  const message =
    error instanceof ApiError ? error.message : error instanceof Error ? error.message : 'Ha ocurrido un error.'
  return <p className="state error" role="alert">{message}</p>
}
