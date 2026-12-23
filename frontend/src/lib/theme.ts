import { useSyncExternalStore } from 'react'

export type ThemePreference = 'system' | 'light' | 'dark'

/** Misma clave que lee el script de `index.html` antes de pintar, para que no haya un destello del otro tema. */
export const THEME_KEY = 'cfinance.theme'
const DARK_QUERY = '(prefers-color-scheme: dark)'

const listeners = new Set<() => void>()

function stored(): ThemePreference {
  try {
    const value = window.localStorage.getItem(THEME_KEY)
    return value === 'light' || value === 'dark' ? value : 'system'
  } catch {
    return 'system'
  }
}

let preference: ThemePreference = stored()

function systemIsDark(): boolean {
  return window.matchMedia?.(DARK_QUERY).matches ?? false
}

/** Aplica la elección al documento: sin atributo, manda el sistema (ver tokens.css). */
export function setTheme(next: ThemePreference): void {
  preference = next
  if (next === 'system') delete document.documentElement.dataset.theme
  else document.documentElement.dataset.theme = next
  try {
    if (next === 'system') window.localStorage.removeItem(THEME_KEY)
    else window.localStorage.setItem(THEME_KEY, next)
  } catch {
    // Sin almacenamiento (ventana privada): la elección dura lo que dure la sesión.
  }
  listeners.forEach((listener) => listener())
}

function subscribe(listener: () => void): () => void {
  listeners.add(listener)
  const media = window.matchMedia?.(DARK_QUERY)
  media?.addEventListener('change', listener)
  return () => {
    listeners.delete(listener)
    media?.removeEventListener('change', listener)
  }
}

export function useThemePreference(): ThemePreference {
  return useSyncExternalStore(subscribe, () => preference)
}

/** El tema que se está viendo de verdad, resuelta la opción «sistema». */
export function useResolvedTheme(): 'light' | 'dark' {
  return useSyncExternalStore(subscribe, () => (preference === 'system' ? (systemIsDark() ? 'dark' : 'light') : preference))
}
