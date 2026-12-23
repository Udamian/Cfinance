/** Apoyos visuales de una sola cifra. Son decorativos: el número, con su signo, va siempre al lado. */

/** Dónde queda un valor entre el mínimo (0) y el máximo (1) del periodo. */
export function RangeGauge({ position }: { position: number }) {
  const clamped = Math.max(0, Math.min(1, position))
  return (
    <span className="gauge" aria-hidden="true">
      <span className="gauge-dot" style={{ left: `${clamped * 100}%` }} />
    </span>
  )
}

/** Barra desde cero: a la derecha si es positivo, a la izquierda si es negativo, sobre la escala `max`. */
export function DivergingBar({ value, max }: { value: number | null; max: number }) {
  if (value === null || max <= 0) return <span className="diverge empty" aria-hidden="true" />
  const size = Math.min(1, Math.abs(value) / max) * 50
  return (
    <span className="diverge" aria-hidden="true">
      <span className="diverge-bar" style={{ width: `${size}%`, left: value >= 0 ? '50%' : `${50 - size}%` }} />
    </span>
  )
}
