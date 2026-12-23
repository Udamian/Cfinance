import { describe, expect, it } from 'vitest'
import { nearestIndex } from './useCursor.ts'

describe('nearestIndex', () => {
  it('devuelve la posición más cercana, también fuera de los extremos', () => {
    const positions = [10, 20, 40, 80]
    expect(nearestIndex(positions, 0)).toBe(0)
    expect(nearestIndex(positions, 24)).toBe(1)
    expect(nearestIndex(positions, 31)).toBe(2)
    expect(nearestIndex(positions, 500)).toBe(3)
  })

  it('en el punto medio se queda con la anterior y sin posiciones no elige ninguna', () => {
    expect(nearestIndex([10, 20], 15)).toBe(0)
    expect(nearestIndex([], 15)).toBe(-1)
  })
})
