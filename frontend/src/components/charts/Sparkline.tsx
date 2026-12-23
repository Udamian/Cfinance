import { linePath, linear } from '../../lib/scale.ts'

interface Props {
  values: number[]
  /** Si se indica, ese valor entra en la escala y se dibuja como línea de referencia (por ejemplo, el 0 %). */
  zero?: number
  width?: number
  height?: number
}

/** Minigráfico de las pestañas: trazo de 1,6 px con el color del texto. Decorativo (las cifras van al lado). */
export function Sparkline({ values, zero, width = 120, height = 24 }: Props) {
  if (values.length < 2) return <svg className="sparkline" width="100%" height={height} aria-hidden="true" />
  const all = zero === undefined ? values : [...values, zero]
  const min = Math.min(...all)
  const max = Math.max(...all)
  const x = linear(0, values.length - 1, 1, width - 1)
  const y = linear(min, max === min ? min + 1 : max, height - 2, 2)
  const path = linePath(values.map((v, i) => [x(i), y(v)] as const))
  return (
    <svg className="sparkline" width="100%" height={height} viewBox={`0 0 ${width} ${height}`} preserveAspectRatio="none" aria-hidden="true">
      {zero !== undefined && <line x1={0} x2={width} y1={y(zero)} y2={y(zero)} className="sparkline-zero" vectorEffect="non-scaling-stroke" />}
      <path d={path} fill="none" stroke="currentColor" strokeWidth={1.6} strokeLinejoin="round" vectorEffect="non-scaling-stroke" />
    </svg>
  )
}
