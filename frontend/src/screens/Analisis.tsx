import { useMemo } from 'react'
import { useSearchParams } from 'react-router-dom'
import { useComparison, useInstruments, usePriceHistory, useReview, useTrades } from '../api/hooks.ts'
import { ApiError } from '../api/source.ts'
import { isSaleReview, type Instrument, type Trade } from '../api/types.ts'
import { MonthStrip } from '../components/charts/MonthStrip.tsx'
import { Finding, PageHeader } from '../components/Page.tsx'
import { Empty, ErrorNote, Loading } from '../components/states.tsx'
import { TradeCut } from '../components/TradeCut.tsx'
import { TradePicker } from '../components/TradePicker.tsx'
import { addMonths } from '../lib/dates.ts'
import { eur, monthWord, months, pct, signedPct, signedPoints } from '../lib/format.ts'
import { codeOf, indexByIsin } from '../lib/instruments.ts'
import { useHighestEntryFinding } from '../lib/useFinding.ts'
import { usePortfolio } from '../state/portfolio.tsx'

export default function Analisis() {
  const { portfolio } = usePortfolio()
  const trades = useTrades(portfolio.id)
  const instruments = useInstruments()
  const [params, setParams] = useSearchParams()
  const byIsin = indexByIsin(instruments.data)
  const finding = useHighestEntryFinding(trades.data, byIsin)

  if (trades.isPending || instruments.isPending) return <main className="page"><Loading /></main>
  if (trades.isError) return <main className="page"><ErrorNote error={trades.error} /></main>
  if (instruments.isError) return <main className="page"><ErrorNote error={instruments.error} /></main>

  const list = trades.data
  const requested = Number(params.get('op'))
  const selected = list.find((t) => t.id === requested) ?? defaultTrade(list)

  return (
    <main className="page">
      <PageHeader title="Análisis de operaciones" lead="¿Qué sabías ese día y qué pasó después? Se describe, no se valora." />
      {finding && <Finding>{finding}</Finding>}
      {selected === null ? <Empty>Aún no hay operaciones que analizar.</Empty> : (
        <div className="analysis-columns">
          <TradePicker
            title="Operaciones" trades={list} selectedId={selected.id} byIsin={byIsin}
            onSelect={(id) => setParams({ op: String(id) }, { replace: true })}
          />
          <section>
            <TradeCut key={selected.id} tradeId={selected.id} portfolioId={portfolio.id} chartHeight={360} full>
              {selected.type === 'BUY' && <SameMoney tradeId={selected.id} ownCode={codeOf(byIsin.get(selected.isin), selected.isin)} byIsin={byIsin} />}
              {selected.type === 'BUY' && <MonthTiming trade={selected} portfolioId={portfolio.id} />}
            </TradeCut>
          </section>
        </div>
      )}
    </main>
  )
}

/** Sin elección en la URL se abre la última compra: es la que el usuario suele querer revisar. */
function defaultTrade(trades: Trade[]): Trade | null {
  const buys = trades.filter((t) => t.type === 'BUY')
  const pool = buys.length > 0 ? buys : trades
  return pool.length === 0 ? null : pool[pool.length - 1]
}

/** «El mismo dinero en X»: lo que habría dado la alternativa elegida en Ajustes (sección 11.4). */
function SameMoney({ tradeId, ownCode, byIsin }: { tradeId: number; ownCode: string; byIsin: Map<string, Instrument> }) {
  const comparison = useComparison(tradeId)
  if (comparison.isPending) return <section><Loading /></section>
  if (comparison.isError) {
    const error = comparison.error
    return (
      <section>
        <h4 className="h3">El mismo dinero en otro activo</h4>
        {error instanceof ApiError && error.status === 409 ? <p className="note">{error.message}</p> : <ErrorNote error={error} />}
      </section>
    )
  }
  const data = comparison.data
  const altCode = codeOf(byIsin.get(data.alternativeIsin), data.alternativeIsin)
  const last = [...data.horizons].reverse().find((h) => h.available)
  return (
    <section>
      <h4 className="h3">El mismo dinero en {altCode}</h4>
      <div className="table-scroll">
        <table className="table compare-table">
          <thead>
            <tr><th>Plazo</th><th className="num">{ownCode}</th><th className="num">{altCode}</th><th className="num">Diferencia</th></tr>
          </thead>
          <tbody>
            {data.horizons.map((h) => (
              <tr key={h.months}>
                <td>{months(h.months)}</td>
                <td className="num">{signedPct(h.ownReturn)}</td>
                <td className="num">{signedPct(h.altReturn)}</td>
                <td className="num strong">{signedPoints(h.differencePoints)}</td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>
      <p className="note">
        {last && last.differenceEur !== null
          ? `${eur(data.capitalEur)} en ${altCode} ese día habrían dado ${eur(Math.abs(last.differenceEur))} ${last.differenceEur >= 0 ? 'más' : 'menos'} a ${months(last.months)}. `
          : 'Aún no ha pasado el primer plazo. '}
        Alternativa elegida en Ajustes; todo en euros.
      </p>
    </section>
  )
}

/** «Tu entrada dentro del mes»: el cierre de entrada frente a los cierres de su mes (sección 11.7). */
function MonthTiming({ trade, portfolioId }: { trade: Trade; portfolioId: number }) {
  const review = useReview(trade.id)
  // Misma consulta que la del gráfico del Corte: comparten caché.
  const history = usePriceHistory(trade.isin, portfolioId, addMonths(trade.date, -12))
  const monthPoints = useMemo(
    () => (history.data?.points ?? []).filter((p) => p.date.slice(0, 7) === trade.date.slice(0, 7)),
    [history.data, trade.date],
  )

  if (!review.data || isSaleReview(review.data) || !review.data.timing) return null
  const timing = review.data.timing
  const month = monthWord(timing.month)
  const mean = timing.available && monthPoints.length > 0
    ? monthPoints.reduce((sum, p) => sum + p.close, 0) / monthPoints.length
    : null
  return (
    <section>
      <h4 className="h3">Tu entrada dentro del mes</h4>
      {monthPoints.length > 1 && (
        <MonthStrip points={monthPoints} entryDate={trade.date} mean={mean} description={`Cierres de ${month}, con tu día de compra destacado`} />
      )}
      {timing.available ? (
        <>
          <dl className="facts">
            <div><dt>Días de {month} con cierre más alto</dt><dd>{pct(timing.percentileHigher, 0)}</dd></div>
            <div><dt>Frente a la media del mes</dt><dd>{signedPct(timing.differenceFromMean)}</dd></div>
          </dl>
          <p className="note">
            Medida posterior al hecho, con unos {timing.tradingDays} días de muestra. Un percentil no distingue habilidad de suerte.
          </p>
        </>
      ) : (
        <p className="note">Aún no ha terminado {month}: se calculará cuando termine el mes.</p>
      )}
    </section>
  )
}
