import { useMemo, type ReactNode } from 'react'
import { useInstruments, usePriceHistory, useReview } from '../api/hooks.ts'
import { isSaleReview, type EntryContext, type HorizonResult, type PurchaseReview, type SaleReview } from '../api/types.ts'
import { addMonths } from '../lib/dates.ts'
import { date, eur, months, price, quantity, signedEur, signedPct } from '../lib/format.ts'
import { codeOf, indexByIsin } from '../lib/instruments.ts'
import { CutChart } from './charts/CutChart.tsx'
import { DivergingBar, RangeGauge } from './Meters.tsx'
import { Empty, ErrorNote, Loading } from './states.tsx'

interface Props {
  tradeId: number
  portfolioId: number
  /** Alto del gráfico: más grande en Análisis que en Inicio. */
  chartHeight?: number
  /** Versión de Análisis: más detalle en la cabecera, marcas de plazo y hueco para más secciones. */
  full?: boolean
  children?: ReactNode
}

/** El Corte de una operación: lo que se sabía ese día frente a lo que pasó después (design.md, 7.7). */
export function TradeCut({ tradeId, portfolioId, chartHeight = 230, full = false, children }: Props) {
  const review = useReview(tradeId)
  const instruments = useInstruments()
  const trade = review.data?.trade
  const from = trade ? addMonths(trade.date, -12) : undefined
  const history = usePriceHistory(trade?.isin ?? null, portfolioId, from)

  const chartPoints = useMemo(() => {
    if (!trade || !history.data) return []
    const end = addMonths(trade.date, 12)
    return history.data.points.filter((p) => p.date <= end).map((p) => ({ date: p.date, close: p.close }))
  }, [trade, history.data])

  if (review.isPending) return <Loading />
  if (review.isError) return <ErrorNote error={review.error} />
  const data = review.data
  const instrument = indexByIsin(instruments.data).get(data.trade.isin)
  const code = codeOf(instrument, data.trade.isin)
  const sale = isSaleReview(data)
  const amount = data.trade.amountEur ?? data.trade.quantity * data.trade.price
  const others = (history.data?.trades ?? []).filter((t) => t.id !== data.trade.id).map((t) => t.date)

  return (
    <div className="cut">
      <h3 className="h3">{sale ? 'Venta' : 'Compra'} del {date(data.trade.date)} · {code}</h3>
      <p className="small muted">
        {full
          ? `${quantity(data.trade.quantity)} participaciones a ${price(data.trade.price)} · ${eur(amount)} ${sale ? 'cobrados' : 'pagados'} · listado de referencia`
          : `${eur(amount, { round: Number.isInteger(amount) })} a ${price(data.trade.price)} por participación`}
      </p>
      {data.trade.motive ? (
        <p className="quote serif">«{data.trade.motive}» <span className="quote-tag">tu motivo{full && data.trade.motiveNotedAt ? ` · escrito el ${date(data.trade.motiveNotedAt)}` : ''}</span></p>
      ) : (
        <p className="quote muted">Sin motivo anotado.</p>
      )}
      {history.isPending ? <Loading /> : history.isError ? <ErrorNote error={history.error} /> : chartPoints.length < 2 ? (
        <Empty>Sin precios para dibujar este periodo.</Empty>
      ) : (
        <CutChart
          points={chartPoints}
          cutDate={data.trade.date}
          otherDates={others}
          horizons={full ? data.horizons.filter((h) => h.available).map((h) => ({ label: `${h.months} m`, date: h.targetDate })) : []}
          height={chartHeight}
          description={`Precio de ${code} alrededor del ${date(data.trade.date)}`}
        />
      )}
      <div className="cut-tables">
        <Known context={data.context} sale={sale} notes={data.notes.map((n) => n.code)} />
        <Afterwards review={data} />
      </div>
      {children && <div className="cut-extra">{children}</div>}
      {full && <p className="legend muted">Tramo gris: lo que se sabía. Tramo oscuro: lo que pasó. Círculos: otras operaciones de {code}. Marcas de 1, 3 y 12 meses sobre el eje.</p>}
    </div>
  )
}

function Row({ label, children, hint }: { label: string; children: ReactNode; hint?: string }) {
  return (
    <div title={hint}>
      <dt>{label}</dt>
      <dd>{children}</dd>
    </div>
  )
}

function Known({ context, sale, notes }: { context: EntryContext | null; sale: boolean; notes: string[] }) {
  const span = context ? `${context.months} meses` : '12 meses'
  return (
    <section className="cut-before">
      <h4 className="h4">Lo que se sabía {sale ? 'al vender' : 'ese día'}</h4>
      <dl className="facts">
        <Row label={`Frente al máximo de ${span}`}>{signedPct(context?.distanceToMax)}</Row>
        <Row label={`Frente a la media de ${span}`}>{signedPct(context?.positionVsMean)}</Row>
        <Row label="Posición en el rango">
          {context ? <><RangeGauge position={context.positionInRange} />{Math.round(context.positionInRange * 100)} de 100</> : '\u2014'}
        </Row>
      </dl>
      {notes.includes('CONTEXTO_OMITIDO') && <p className="note">Histórico corto: menos de 3 meses, sin contexto.</p>}
      {notes.includes('CONTEXTO_PARCIAL') && <p className="note">Histórico corto: el contexto usa menos de 12 meses.</p>}
    </section>
  )
}

function horizonRow(h: HorizonResult, scale: number) {
  return (
    <Row key={h.months} label={`A ${months(h.months)}`} hint={h.available ? undefined : `Aún no ha pasado ${months(h.months)}`}>
      <DivergingBar value={h.available ? h.returnFraction : null} max={scale} />
      <span className="fact-number">{h.available ? signedPct(h.returnFraction) : '\u2014'}</span>
    </Row>
  )
}

function Afterwards({ review }: { review: PurchaseReview | SaleReview }) {
  // Todas las barras comparten escala para que se comparen de un vistazo.
  const scale = Math.max(0.1, ...review.horizons.map((h) => (h.available ? Math.abs(h.returnFraction ?? 0) : 0)))
  const horizons = review.horizons.map((h) => horizonRow(h, scale))
  if (isSaleReview(review)) {
    return (
      <section className="cut-after">
        <h4 className="h4">Lo que pasó después</h4>
        <dl className="facts">
          {horizons}
          <Row label="Cobraste">{eur(review.proceedsEur)}</Row>
          <Row label={`Valdrían a ${date(review.valueIfHeldCloseDate)}`}>{eur(review.valueIfHeldEur)}</Row>
          <Row label="Diferencia">{signedEur(review.differenceEur)}</Row>
        </dl>
      </section>
    )
  }
  return (
    <section className="cut-after">
      <h4 className="h4">Lo que pasó después</h4>
      <dl className="facts">
        {horizons}
        <Row label="Peor caída en el año siguiente" hint={review.worstDrawdown.complete ? undefined : 'Aún no han pasado 12 meses'}>
          {review.worstDrawdown.complete ? signedPct(review.worstDrawdown.fraction) : '\u2014'}
        </Row>
      </dl>
    </section>
  )
}
