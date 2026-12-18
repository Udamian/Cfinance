/**
 * Formato de cifras y fechas del diseño (design.md, sección 9): español de España, millares siempre agrupados,
 * menos tipográfico (U+2212) y el signo en el texto, nunca en el color. Un dato ausente sale como una raya.
 */

const MINUS = '\u2212'
const THIN_NBSP = '\u202F'
export const EMPTY = '\u2014'

const euro = new Intl.NumberFormat('es-ES', {
  style: 'currency',
  currency: 'EUR',
  useGrouping: 'always',
})
const euroRound = new Intl.NumberFormat('es-ES', {
  style: 'currency',
  currency: 'EUR',
  useGrouping: 'always',
  minimumFractionDigits: 0,
  maximumFractionDigits: 0,
})

function decimals(digits: number, min = digits): Intl.NumberFormat {
  return new Intl.NumberFormat('es-ES', {
    useGrouping: 'always',
    minimumFractionDigits: min,
    maximumFractionDigits: digits,
  })
}

const FORMATS = new Map<string, Intl.NumberFormat>()
function number(value: number, digits: number, min = digits): string {
  const key = `${digits}/${min}`
  let format = FORMATS.get(key)
  if (format === undefined) {
    format = decimals(digits, min)
    FORMATS.set(key, format)
  }
  return format.format(value)
}

function present(value: number | null | undefined): value is number {
  return value !== null && value !== undefined && Number.isFinite(value)
}

function withSign(text: string, value: number): string {
  if (value > 0) return `+${text}`
  // Un valor que redondea a cero no lleva signo.
  if (value < 0 && /[1-9]/.test(text)) return `${MINUS}${text.replace('-', '')}`
  return text.replace('-', '')
}

/** `10.975,77 €`; `1.500 €` con `round`. */
export function eur(value: number | null | undefined, options: { round?: boolean } = {}): string {
  if (!present(value)) return EMPTY
  return (options.round ? euroRound : euro).format(value).replace('-', MINUS)
}

/** `+1.815,95 €`, `−12,00 €`. */
export function signedEur(value: number | null | undefined): string {
  if (!present(value)) return EMPTY
  return withSign(euro.format(value), value)
}

/** Fracción a porcentaje con un decimal: `0,198` → `19,8 %` (espacio fino no separable). */
export function pct(fraction: number | null | undefined, digits = 1): string {
  if (!present(fraction)) return EMPTY
  return `${number(fraction * 100, digits)}${THIN_NBSP}%`.replace('-', MINUS)
}

/** `+19,8 %`, `−0,3 %`. */
export function signedPct(fraction: number | null | undefined, digits = 1): string {
  if (!present(fraction)) return EMPTY
  return withSign(`${number(fraction * 100, digits)}${THIN_NBSP}%`, roundedSign(fraction * 100, digits))
}

/** Diferencia de rentabilidades en puntos porcentuales: `+2,1 pp`. */
export function signedPoints(fraction: number | null | undefined, digits = 1): string {
  if (!present(fraction)) return EMPTY
  return withSign(`${number(fraction * 100, digits)}${THIN_NBSP}pp`, roundedSign(fraction * 100, digits))
}

function roundedSign(value: number, digits: number): number {
  const factor = 10 ** digits
  return Math.round(value * factor) === 0 ? 0 : value
}

/** Cantidad de participaciones: sin ceros sobrantes, hasta 6 decimales. */
export function quantity(value: number | null | undefined): string {
  if (!present(value)) return EMPTY
  return number(value, 6, 0)
}

/** Precio por participación o cierre: dos decimales como mínimo, hasta cuatro. */
export function price(value: number | null | undefined): string {
  if (!present(value)) return EMPTY
  return number(value, 4, 2)
}

/** Número con los decimales indicados (cifras sueltas: `0,42`). */
export function plain(value: number | null | undefined, digits = 2): string {
  if (!present(value)) return EMPTY
  return number(value, digits).replace('-', MINUS)
}

// --- fechas ---------------------------------------------------------------------------------------

const MONTHS_LONG = [
  'enero', 'febrero', 'marzo', 'abril', 'mayo', 'junio',
  'julio', 'agosto', 'septiembre', 'octubre', 'noviembre', 'diciembre',
]
const MONTHS_SHORT = ['ene', 'feb', 'mar', 'abr', 'may', 'jun', 'jul', 'ago', 'sep', 'oct', 'nov', 'dic']

function parts(iso: string): [number, number, number] {
  const [year, month, day] = iso.slice(0, 10).split('-').map(Number)
  return [year, month, day]
}

/** `2025-04-08` → `08/04/2025`. */
export function date(iso: string | null | undefined): string {
  if (!iso) return EMPTY
  const [year, month, day] = parts(iso)
  return `${String(day).padStart(2, '0')}/${String(month).padStart(2, '0')}/${year}`
}

/** `2026-12-04` → `4 de diciembre de 2026`. */
export function longDate(iso: string | null | undefined): string {
  if (!iso) return EMPTY
  const [year, month, day] = parts(iso)
  return `${day} de ${MONTHS_LONG[month - 1]} de ${year}`
}

/** `2025-01-14` → `ene 25` (eje de los gráficos). */
export function axisDate(iso: string): string {
  const [year, month] = parts(iso)
  return `${MONTHS_SHORT[month - 1]} ${String(year % 100).padStart(2, '0')}`
}

/** `2025-06` → `junio de 2025`. */
export function monthName(yearMonth: string): string {
  const [year, month] = yearMonth.split('-').map(Number)
  return `${MONTHS_LONG[month - 1]} de ${year}`
}

/** `2025-10` → `octubre` (para frases como «Días de octubre»). */
export function monthWord(yearMonth: string): string {
  return MONTHS_LONG[Number(yearMonth.slice(5, 7)) - 1]
}

/** Plazo en meses como en las tablas: `1 mes`, `3 meses`, `12 meses`. */
export function months(count: number): string {
  return count === 1 ? '1 mes' : `${count} meses`
}

// --- lectura de formularios -----------------------------------------------------------------------

/**
 * Lee un decimal escrito a la española (`1.234,56`, `96,7`) o con punto (`96.7`). Devuelve `null` si está vacío
 * o no es un número.
 */
export function parseDecimal(text: string): number | null {
  const trimmed = text.trim().replace(/\s/g, '')
  if (trimmed === '') return null
  let normalized = trimmed
  if (trimmed.includes(',')) {
    normalized = trimmed.replace(/\./g, '').replace(',', '.')
  } else if ((trimmed.match(/\./g) ?? []).length > 1) {
    normalized = trimmed.replace(/\./g, '')
  }
  if (!/^-?\d+(\.\d+)?$/.test(normalized)) return null
  return Number(normalized)
}
