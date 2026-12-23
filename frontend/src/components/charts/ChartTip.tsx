export interface TipRow {
  label: string
  value: string
  /** Color de la serie, para identificarla junto al texto (el texto va siempre en tinta). */
  color?: string
}

export interface Tip {
  /** Posición horizontal del cursor dentro del gráfico, en píxeles. */
  x: number
  title: string
  rows: TipRow[]
}

/**
 * Ficha plana con las cifras del punto señalado. La región `aria-live` está siempre presente para que un lector de
 * pantalla anuncie el punto al moverse con las flechas. La ficha se coloca al lado del cursor con más sitio.
 */
export function ChartTip({ tip, width, top = 4 }: { tip: Tip | null; width: number; top?: number }) {
  const onLeft = tip !== null && tip.x > width / 2
  return (
    <div aria-live="polite">
      {tip && (
        <div className="tip" style={{ left: tip.x, top, transform: onLeft ? 'translateX(calc(-100% - 12px))' : 'translateX(12px)' }}>
          <span className="tip-title">{tip.title}</span>
          {tip.rows.map((row) => (
            <span className="tip-row" key={row.label}>
              <span>
                {row.color && <span className="tip-key" style={{ background: row.color }} aria-hidden="true" />}
                {row.label}
              </span>
              <b>{row.value}</b>
            </span>
          ))}
        </div>
      )}
    </div>
  )
}
