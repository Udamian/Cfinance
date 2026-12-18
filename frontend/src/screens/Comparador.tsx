import { useState } from 'react'
import { useSearchParams } from 'react-router-dom'
import { useAlternatives, useInstruments, useTrades } from '../api/hooks.ts'
import type { Instrument, TradeAlternatives, TradeComparison, Trade } from '../api/types.ts'
import { AlternativesChart, type AlternativeSeries } from '../components/charts/AlternativesChart.tsx'
import { Empty, ErrorNote, Loading } from '../components/states.tsx'
import { date, eur, months, signedEur, signedPct, signedPoints } from '../lib/format.ts'
import { codeOf, indexByIsin } from '../lib/instruments.ts'
import { usePortfolio } from '../state/portfolio.tsx'

const HORIZONS = [1, 3, 12]
const COLORS = ['var(--series-4)', 'var(--series-2)', 'var(--series-5)', 'var(--series-3)']
const CHART_ALTERNATIVES = 4

export default function Comparador() {
  const { portfolio } = usePortfolio()
  const trades = useTrades(portfolio.id)
  const instruments = useInstruments()
  const [params, setParams] = useSearchParams()

  if (trades.isPending || instruments.isPending) return <main className="page"><Loading /></main>
  if (trades.isError) return <main className="page"><ErrorNote error={trades.error} /></main>
  if (instruments.isError) return <main className="page"><ErrorNote error={instruments.error} /></main>

  const byIsin = indexByIsin(instruments.data)
  const buys = trades.data.filter((t) => t.type === 'BUY')
  const selected = buys.find((t) => t.id === Number(params.get('op'))) ?? buys[buys.length - 1] ?? null

  return (
    <main className="page">
      <h1 className="serif title">Comparador de inversiones</h1>
      <p className="lead">¿Y si hubieras comprado otro activo ese día? El mismo dinero, el mismo cierre de Xetra.</p>
      {selected === null ? <Empty>Aún no hay compras que comparar.</Empty> : (
        <div className="analysis-columns">
          <nav aria-label="Compras">
            <h2 className="h2">Compras</h2>
            <ul className="trade-list">
              {buys.map((t) => (
                <li key={t.id}>
                  <button type="button" className="trade-item lift" aria-pressed={selected.id === t.id}
                    onClick={() => setParams({ op: String(t.id) }, { replace: true })}>
                    <span className="chip-code">{codeOf(byIsin.get(t.isin), t.isin)}</span>
                    <span>{date(t.date)}</span>
                  </button>
                </li>
              ))}
            </ul>
          </nav>
          <Comparison key={selected.id} trade={selected} byIsin={byIsin} />
        </div>
      )}
    </main>
  )
}

function Comparison({ trade, byIsin }: { trade: Trade; byIsin: Map<string, Instrument> }) {
  const result = useAlternatives(trade.id)
  const [months12, setMonths] = useState(12)

  if (result.isPending) return <section><Loading /></section>
  if (result.isError) return <section><ErrorNote error={result.error} /></section>
  const data = result.data
  const own = codeOf(byIsin.get(trade.isin), trade.isin)
  if (data.alternatives.length === 0) {
    return (
      <section>
        <h2 className="h2">{eur(data.capitalEur)} el {date(trade.date)}</h2>
        <Empty>No hay otro instrumento del catálogo con precios ese día.</Empty>
        <Skipped data={data} />
      </section>
    )
  }

  const verdict = verdictAt(data.alternatives, 12)
  const ranked = rankAt(data.alternatives, 12)
  const chosen = ranked.slice(0, CHART_ALTERNATIVES)
  const series = buildSeries(data, own, chosen, byIsin)

  return (
    <section>
      <h2 className="h2">{eur(data.capitalEur)} el {date(trade.date)}</h2>
      <p className="muted small">
        Tu compra de {own} frente a {data.alternatives.length} ETF de acumulación del catálogo. Todo en euros, sin efecto de divisa.
      </p>
      {verdict && <p className="finding finding-top"><strong>Lo más llamativo:</strong> {verdict}</p>}
      <AlternativesChart
        series={series} capital={data.capitalEur} height={320}
        description={`Valor de ${eur(data.capitalEur)} en ${own} y en las alternativas a lo largo de 12 meses.`}
      />
      <p className="note">
        Línea gruesa: tu compra. Discontinua: lo que pagaste. Se muestran {chosen.length + 1} de los {data.alternatives.length + 1} activos
        (los de mejor resultado); la tabla los recoge todos. Solo hay datos a 0, 1, 3 y 12 meses.
      </p>

      <div className="table-head">
        <h3 className="h2">Resultado por plazo</h3>
        <div className="segmented" role="group" aria-label="Plazo">
          {HORIZONS.map((m) => (
            <button key={m} type="button" aria-pressed={months12 === m} onClick={() => setMonths(m)}>{months(m)}</button>
          ))}
        </div>
      </div>
      <ResultTable data={data} own={own} months={months12} byIsin={byIsin} />
      <p className="note">Las barras parten de 0 %: un resultado negativo se dibujaría hacia la izquierda, con su signo en el texto. Es historia, no una predicción.</p>
      <Skipped data={data} />
    </section>
  )
}

function Skipped({ data }: { data: TradeAlternatives }) {
  if (data.skipped.length === 0) return null
  return <p className="note">Sin comparar: {data.skipped.map((s) => `${s.name} (${s.reason})`).join(' ')}</p>
}

function horizon(c: TradeComparison, months: number) {
  return c.horizons.find((h) => h.months === months && h.available)
}

/** Alternativas ordenadas por su resultado en el plazo (las que no tienen dato, al final). */
function rankAt(list: TradeComparison[], months: number): TradeComparison[] {
  return [...list].sort((a, b) => (horizon(b, months)?.altReturn ?? -Infinity) - (horizon(a, months)?.altReturn ?? -Infinity))
}

function verdictAt(list: TradeComparison[], months: number): string | null {
  const known = list.filter((c) => horizon(c, months))
  if (known.length === 0) return null
  const above = known.filter((c) => (horizon(c, months)?.differencePoints ?? 0) > 0).length
  const plural = (n: number, one: string, many: string) => (n === 1 ? one : many)
  return `a ${months} meses, ${above} de las ${known.length} alternativas del catálogo ${plural(above, 'superó', 'superaron')} a tu compra y ${known.length - above} ${plural(known.length - above, 'quedó', 'quedaron')} por debajo.`
}

function buildSeries(data: TradeAlternatives, own: string, chosen: TradeComparison[], byIsin: Map<string, Instrument>): AlternativeSeries[] {
  const first = data.alternatives[0]
  const ownPoints = [{ month: 0, value: data.capitalEur }, ...first.horizons
    .filter((h) => h.available && h.ownValueEur !== null).map((h) => ({ month: h.months, value: h.ownValueEur as number }))]
  const result: AlternativeSeries[] = [{ id: 'own', label: own, points: ownPoints, own: true, color: 'var(--series-1)' }]
  chosen.forEach((c, i) => result.push({
    id: c.alternativeIsin, label: codeOf(byIsin.get(c.alternativeIsin), c.alternativeIsin), color: COLORS[i % COLORS.length],
    points: [{ month: 0, value: data.capitalEur }, ...c.horizons
      .filter((h) => h.available && h.altValueEur !== null).map((h) => ({ month: h.months, value: h.altValueEur as number }))],
  }))
  return result
}

function ResultTable({ data, own, months: m, byIsin }: { data: TradeAlternatives; own: string; months: number; byIsin: Map<string, Instrument> }) {
  const ownResult = horizon(data.alternatives[0], m)
  const rows = rankAt(data.alternatives, m).map((c) => ({ c, h: horizon(c, m) }))
  const all = [ownResult?.ownReturn ?? 0, ...rows.map((r) => r.h?.altReturn ?? 0)]
  const top = Math.max(0.0001, ...all.map((v) => Math.max(0, v)))

  return (
    <table className="table result-table">
      <thead>
        <tr>
          <th>Activo</th><th>Resultado a {months(m)}</th><th className="num">Resultado</th>
          <th className="num">Valor de {eur(data.capitalEur, { round: true })} a {months(m)}</th><th className="num">Frente a tu compra</th>
        </tr>
      </thead>
      <tbody>
        <tr>
          <td><strong>{own}</strong> <span className="muted">· tu compra</span><br /><span className="muted">{byIsin.get(data.trade.isin)?.name ?? ''}</span></td>
          <td><Bar fraction={ownResult?.ownReturn ?? null} top={top} own /></td>
          <td className="num strong">{signedPct(ownResult?.ownReturn)}</td>
          <td className="num strong">{ownResult?.ownValueEur != null ? eur(ownResult.ownValueEur) : '\u2014'}</td>
          <td className="num">{'\u2014'}</td>
        </tr>
        {rows.map(({ c, h }) => (
          <tr key={c.alternativeIsin}>
            <td>
              <strong>{codeOf(byIsin.get(c.alternativeIsin), c.alternativeIsin)}</strong>
              {c.alternativeIsin === data.defaultAlternative && <span className="muted"> · por defecto</span>}
              <br /><span className="muted">{c.alternativeName}</span>
            </td>
            <td><Bar fraction={h?.altReturn ?? null} top={top} /></td>
            <td className="num strong">{signedPct(h?.altReturn)}</td>
            <td className="num strong">{h?.altValueEur != null ? eur(h.altValueEur) : '\u2014'}</td>
            <td className="num">{h ? `${signedPoints(h.differencePoints)} · ${signedEur(h.differenceEur)}` : '\u2014'}</td>
          </tr>
        ))}
      </tbody>
    </table>
  )
}

/** Barra que parte de 0 %: solo crece hacia la derecha; el signo va en el texto de la celda de al lado. */
function Bar({ fraction, top, own = false }: { fraction: number | null; top: number; own?: boolean }) {
  if (fraction === null) return <span className="muted">{'\u2014'}</span>
  const width = Math.max(0, fraction) / top * 100
  return <span className={`bar${own ? ' own' : ''}`} style={{ width: `${width}%` }} aria-hidden="true" />
}
