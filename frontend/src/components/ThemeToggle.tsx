import { setTheme, useResolvedTheme } from '../lib/theme.ts'

/** Cambia entre claro y oscuro. La opción «según el sistema» está en Ajustes. */
export function ThemeToggle() {
  const theme = useResolvedTheme()
  const next = theme === 'dark' ? 'light' : 'dark'
  const label = next === 'dark' ? 'Usar el tema oscuro' : 'Usar el tema claro'
  return (
    <button type="button" className="theme-toggle theme-plate" aria-label={label} title={label} onClick={() => setTheme(next)}>
      <svg width="18" height="18" viewBox="0 0 18 18" aria-hidden="true">
        <circle cx="9" cy="9" r="7.5" fill="none" stroke="currentColor" strokeWidth="1.5" />
        <path d="M9 1.5a7.5 7.5 0 0 1 0 15z" fill="currentColor" />
      </svg>
    </button>
  )
}
