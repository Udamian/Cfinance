import { describe, expect, it } from 'vitest'
import { dayNumber, evenIndexes, linear, linePath, niceTicks, stepPath } from './scale.ts'

describe('niceTicks', () => {
  it('cubre el rango con marcas redondas', () => {
    expect(niceTicks(0, 100, 5)).toEqual([0, 25, 50, 75, 100])
    expect(niceTicks(9159.82, 14092.06, 5)).toEqual([8000, 10000, 12000, 14000, 16000])
  })

  it('no se rompe con un rango de un solo valor', () => {
    const ticks = niceTicks(100, 100)
    expect(ticks.length).toBeGreaterThan(1)
    expect(ticks[0]).toBeLessThan(100)
    expect(ticks[ticks.length - 1]).toBeGreaterThan(100)
  })
})

describe('escalas', () => {
  it('linear mapea los extremos', () => {
    const f = linear(10, 20, 0, 100)
    expect(f(10)).toBe(0)
    expect(f(15)).toBe(50)
    expect(f(20)).toBe(100)
  })

  it('dayNumber avanza un día por día natural', () => {
    expect(dayNumber('2025-03-02') - dayNumber('2025-03-01')).toBe(1)
    expect(dayNumber('2025-01-01') - dayNumber('2024-01-01')).toBe(366)
  })

  it('evenIndexes reparte de forma pareja y no pasa del final', () => {
    expect(evenIndexes(11, 3)).toEqual([0, 5, 10])
    expect(evenIndexes(2, 6)).toEqual([0, 1])
    expect(evenIndexes(1, 6)).toEqual([0])
  })
})

describe('trazados', () => {
  it('la línea recta une los puntos', () => {
    expect(linePath([[0, 10], [5, 20]])).toBe('M0.0 10.0 L5.0 20.0')
  })

  it('el escalón mantiene el valor anterior hasta el instante del cambio', () => {
    expect(stepPath([[0, 10], [5, 20]])).toBe('M0.0 10.0 L5.0 10.0 L5.0 20.0')
  })
})
