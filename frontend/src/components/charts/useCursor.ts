import { useState, type KeyboardEvent, type PointerEvent } from 'react'

/** Índice de la posición más cercana a `x` en una lista ordenada de menor a mayor; -1 si está vacía. */
export function nearestIndex(positions: readonly number[], x: number): number {
  if (positions.length === 0) return -1
  let low = 0
  let high = positions.length - 1
  while (low < high) {
    const mid = (low + high) >> 1
    if (positions[mid] < x) low = mid + 1
    else high = mid
  }
  return low > 0 && x - positions[low - 1] <= positions[low] - x ? low - 1 : low
}

/**
 * Cursor de un gráfico: sigue al puntero y también se mueve con el teclado (flechas, Inicio, Fin y Escape), para que
 * las cifras de cada punto no dependan de tener ratón.
 */
export function useCursor(positions: readonly number[]) {
  const [index, setIndex] = useState<number | null>(null)
  const last = positions.length - 1
  const active = index === null || last < 0 ? null : Math.min(index, last)

  function follow(event: PointerEvent<HTMLElement>) {
    const x = event.clientX - event.currentTarget.getBoundingClientRect().left
    const nearest = nearestIndex(positions, x)
    setIndex(nearest < 0 ? null : nearest)
  }

  return {
    index: active,
    /** Para el contenedor del gráfico. */
    pointer: {
      // `down` además de `move`: un toque en pantalla no genera movimiento.
      onPointerDown: follow,
      onPointerMove: follow,
      // Al levantar el dedo el puntero «sale» del gráfico: el detalle se queda hasta tocar en otro sitio.
      onPointerLeave(event: PointerEvent<HTMLElement>) { if (event.pointerType !== 'touch') setIndex(null) },
      // El gesto era para desplazar la página.
      onPointerCancel() { setIndex(null) },
    },
    /** Para el elemento que recibe el foco (el `svg`). */
    keyboard: {
      tabIndex: 0,
      onBlur() { setIndex(null) },
      onKeyDown(event: KeyboardEvent<SVGSVGElement>) {
        const from = active ?? last
        const stride = event.shiftKey ? 10 : 1
        const next = event.key === 'ArrowLeft' ? from - (active === null ? 0 : stride)
          : event.key === 'ArrowRight' ? from + stride
          : event.key === 'Home' ? 0
          : event.key === 'End' ? last
          : event.key === 'Escape' ? null
          : undefined
        if (next === undefined || last < 0) return
        event.preventDefault()
        setIndex(next === null ? null : Math.max(0, Math.min(last, next)))
      },
    },
  }
}
