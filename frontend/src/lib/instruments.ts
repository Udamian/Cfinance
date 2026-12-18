import type { Instrument } from '../api/types.ts'

/** Código corto de un instrumento para pestañas y chips: el símbolo de referencia sin el sufijo del mercado. */
export function codeOf(instrument: Instrument | undefined, fallback: string): string {
  const reference = instrument?.listings.find((listing) => listing.role === 'referencia')
  return reference ? reference.symbol.replace(/\.[A-Z]+$/, '') : fallback
}

export function indexByIsin(instruments: Instrument[] | undefined): Map<string, Instrument> {
  return new Map((instruments ?? []).map((instrument) => [instrument.isin, instrument]))
}
