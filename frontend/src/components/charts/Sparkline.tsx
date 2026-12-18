import { linePath, linear } from '../../lib/scale.ts'

/** Minigráfico de las pestañas: 20 px de alto, trazo de 1,6 px con el color del texto. Decorativo. */
export function Sparkline({ values, width = 120, height = 20 }: { values: number[]; width?: number; height?: number }) {
  if (values.length < 2) return <svg width="100%" height={height} aria-hidden="true" />
  const min = Math.min(...values)
  const max = Math.max(...values)
  const x = linear(0, values.length - 1, 1, width - 1)
  const y = linear(min, max === min ? min + 1 : max, height - 2, 2)
  const path = linePath(values.map((v, i) => [x(i), y(v)] as const))
  return (
    <svg width="100%" height={height} viewBox={`0 0 ${width} ${height}`} preserveAspectRatio="none" aria-hidden="true">
      <path d={path} fill="none" stroke="currentColor" strokeWidth={1.6} strokeLinejoin="round" vectorEffect="non-scaling-stroke" />
    </svg>
  )
}
