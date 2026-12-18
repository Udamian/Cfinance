/** Fecha ISO desplazada `count` meses, ajustando el día al fin de mes si hace falta (como `plusMonths` de Java). */
export function addMonths(iso: string, count: number): string {
  const year = Number(iso.slice(0, 4))
  const month = Number(iso.slice(5, 7)) - 1
  const day = Number(iso.slice(8, 10))
  const target = new Date(Date.UTC(year, month + count, 1))
  const last = new Date(Date.UTC(target.getUTCFullYear(), target.getUTCMonth() + 1, 0)).getUTCDate()
  target.setUTCDate(Math.min(day, last))
  return target.toISOString().slice(0, 10)
}

/** Primer y último día de un periodo a contar desde la fecha de valoración; `null` = todo el histórico. */
export function periodStart(valuationDate: string, months: number | null): string | null {
  return months === null ? null : addMonths(valuationDate, -months)
}
