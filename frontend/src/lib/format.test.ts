import { describe, expect, it } from 'vitest'
import {
  axisDate, date, eur, longDate, months, monthName, parseDecimal, pct, plain, price, quantity,
  signedEur, signedPct, signedPoints,
} from './format.ts'

const nb = '\u00A0'
const thin = '\u202F'

describe('importes', () => {
  it('agrupa los millares también con cuatro cifras', () => {
    expect(eur(1201.38)).toBe(`1.201,38${nb}€`)
    expect(eur(10975.77)).toBe(`10.975,77${nb}€`)
  })

  it('quita los decimales solo si se pide', () => {
    expect(eur(1500, { round: true })).toBe(`1.500${nb}€`)
  })

  it('pone el signo en el texto con el menos tipográfico', () => {
    expect(signedEur(1815.95)).toBe(`+1.815,95${nb}€`)
    expect(signedEur(-12)).toBe(`\u221212,00${nb}€`)
    expect(eur(-3)).toBe(`\u22123,00${nb}€`)
  })

  it('un valor que redondea a cero no lleva signo', () => {
    expect(signedEur(-0.001)).toBe(`0,00${nb}€`)
    expect(signedPct(-0.00001)).toBe(`0,0${thin}%`)
  })

  it('un dato ausente sale como una raya, nunca como cero', () => {
    expect(eur(null)).toBe('\u2014')
    expect(signedEur(undefined)).toBe('\u2014')
    expect(pct(null)).toBe('\u2014')
    expect(quantity(Number.NaN)).toBe('\u2014')
  })
})

describe('porcentajes', () => {
  it('convierte la fracción a un decimal con espacio fino', () => {
    expect(pct(0.198)).toBe(`19,8${thin}%`)
    expect(pct(0.00296)).toBe(`0,3${thin}%`)
  })

  it('lleva signo en la variante con signo', () => {
    expect(signedPct(0.198)).toBe(`+19,8${thin}%`)
    expect(signedPct(-0.003)).toBe(`\u22120,3${thin}%`)
  })

  it('las diferencias van en puntos', () => {
    expect(signedPoints(0.021)).toBe(`+2,1${thin}pp`)
    expect(signedPoints(-0.005)).toBe(`\u22120,5${thin}pp`)
  })
})

describe('cantidades y precios', () => {
  it('la cantidad no arrastra ceros sobrantes', () => {
    expect(quantity(25.1892)).toBe('25,1892')
    expect(quantity(20)).toBe('20')
  })

  it('el precio lleva al menos dos decimales', () => {
    expect(price(89)).toBe('89,00')
    expect(price(89.1234)).toBe('89,1234')
  })

  it('plain respeta los decimales pedidos', () => {
    expect(plain(0.4237, 2)).toBe('0,42')
    expect(plain(-2.5, 1)).toBe('\u22122,5')
  })
})

describe('fechas', () => {
  it('formatos de tabla, frase y eje', () => {
    expect(date('2025-04-08')).toBe('08/04/2025')
    expect(longDate('2026-12-04')).toBe('4 de diciembre de 2026')
    expect(axisDate('2025-01-14')).toBe('ene 25')
    expect(monthName('2025-06')).toBe('junio de 2025')
    expect(date(null)).toBe('\u2014')
  })

  it('plazos en singular y plural', () => {
    expect(months(1)).toBe('1 mes')
    expect(months(12)).toBe('12 meses')
  })
})

describe('lectura de decimales', () => {
  it('acepta coma, punto y millares', () => {
    expect(parseDecimal('96,7')).toBe(96.7)
    expect(parseDecimal('96.7')).toBe(96.7)
    expect(parseDecimal('1.234,56')).toBe(1234.56)
    expect(parseDecimal('1.234.567')).toBe(1234567)
    expect(parseDecimal(' 12 ')).toBe(12)
  })

  it('rechaza lo que no es un número', () => {
    expect(parseDecimal('')).toBeNull()
    expect(parseDecimal('abc')).toBeNull()
    expect(parseDecimal('1,2,3')).toBeNull()
  })
})
