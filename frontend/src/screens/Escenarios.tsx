import { useState } from 'react'
import { useInProgress, useInstruments, useScenario } from '../api/hooks.ts'
import type { InProgress, Instrument, Scenario } from '../api/types.ts'
import { HistogramChart } from '../components/charts/HistogramChart.tsx'
import { Finding, PageHeader } from '../components/Page.tsx'
import { Empty, ErrorNote, Loading } from '../components/states.tsx'
import { date, months, pct, plain, signedPct } from '../lib/format.ts'
import { codeOf, indexByIsin } from '../lib/instruments.ts'
import { usePortfolio } from '../state/portfolio.tsx'

const HORIZONS: [number, string][] = [
  [1, '1 mes'], [3, '3 meses'], [6, '6 meses'], [12, '12 meses'], [24, '2 años'], [36, '3 años'], [60, '5 años'],
]
const WARNING = 'el catálogo son ETF elegidos y el periodo puede no incluir mercados bajistas largos. Es historia, no una predicción.'

export default function Escenarios() {
  const instruments = useInstruments()
  const [chosen, setChosen] = useState<string | null>(null)
  const [horizon, setHorizon] = useState(12)

  if (instruments.isPending) return <main className="page"><Loading /></main>
  if (instruments.isError) return <main className="page"><ErrorNote error={instruments.error} /></main>

  const catalog = instruments.data.filter((i) => i.inCatalog)
  const isin = chosen ?? catalog[0]?.isin ?? null
  const byIsin = indexByIsin(instruments.data)

  return (
    <main className="page">
      <PageHeader title="Explorar escenarios" lead="Qué resultados dio este activo, en todos los días posibles de compra. Solo hacia atrás." />
      {isin === null ? <Empty>Aún no hay instrumentos en el catálogo.</Empty> : (
        <>
          <div className="scenario-controls">
            <label className="field">
              <span>Activo</span>
              <select value={isin} onChange={(e) => setChosen(e.target.value)}>
                {catalog.map((i) => <option key={i.isin} value={i.isin}>{codeOf(i, i.isin)} · {i.name}</option>)}
              </select>
            </label>
            <div className="field">
              <span>Horizonte</span>
              <div className="segmented" role="group" aria-label="Horizonte">
                {HORIZONS.map(([m, label]) => (
                  <button key={m} type="button" aria-pressed={horizon === m} onClick={() => setHorizon(m)}>{label}</button>
                ))}
              </div>
            </div>
          </div>
          <Selected isin={isin} horizon={horizon} instrument={byIsin.get(isin)} />
        </>
      )}
      <InProgressTable byIsin={byIsin} />
    </main>
  )
}

function Selected({ isin, horizon, instrument }: { isin: string; horizon: number; instrument: Instrument | undefined }) {
  const result = useScenario(isin, horizon)
  if (result.isPending) return <Loading />
  if (result.isError) return <ErrorNote error={result.error} />
  const data = result.data
  const code = codeOf(instrument, isin)
  const stats = data.scenarios
  const label = HORIZONS.find(([m]) => m === horizon)?.[1] ?? months(horizon)

  return (
    <>
      {stats.distribution && (
        <Finding>
          en ventanas de {label} de {code}, el {pct(stats.distribution.negativeShare, 0)} terminó
          en negativo y la mediana fue {signedPct(stats.distribution.median)}.
        </Finding>
      )}
      <div className="two-columns scenario-columns">
        <section>
          <h2 className="h2">Resultados a {label}</h2>
          <p className="muted small">Cada barra agrupa las ventanas que terminaron en ese rango. Una ventana es una compra hipotética un día concreto.</p>
          {stats.distribution ? (
            <HistogramChart
              distribution={stats.distribution}
              description={`Histograma de los resultados a ${label} de ${code}: mediana ${signedPct(stats.distribution.median)}.`}
            />
          ) : (
            <p className="notice">
              Solo hay {stats.windows} ventanas de {label} y hacen falta al menos 250 para mostrar la distribución. Prueba con un
              horizonte más corto.
            </p>
          )}
          <p className="notice"><strong>Aviso fijo:</strong> {WARNING}</p>
        </section>
        <aside className="stack">
          {stats.distribution && <Distribution stats={stats.distribution} />}
          {stats.risk && (
            <section>
              <h2 className="h2">Riesgo del activo</h2>
              <dl className="facts">
                <div><dt>Volatilidad anualizada</dt><dd>{pct(stats.risk.annualVolatility)}</dd></div>
                <div><dt>Peor caída histórica</dt><dd>{signedPct(stats.risk.worstDrawdown)}</dd></div>
              </dl>
            </section>
          )}
          <Quality data={data} />
        </aside>
      </div>
    </>
  )
}

function Distribution({ stats }: { stats: NonNullable<Scenario['scenarios']['distribution']> }) {
  return (
    <section>
      <h2 className="h2">Distribución</h2>
      <dl className="facts">
        <div><dt>Mínimo</dt><dd>{signedPct(stats.min)}</dd></div>
        <div><dt>Percentil 10</dt><dd>{signedPct(stats.p10)}</dd></div>
        <div><dt>Mediana</dt><dd>{signedPct(stats.median)}</dd></div>
        <div><dt>Percentil 90</dt><dd>{signedPct(stats.p90)}</dd></div>
        <div><dt>Máximo</dt><dd>{signedPct(stats.max)}</dd></div>
        <div><dt>Terminaron en negativo</dt><dd>{pct(stats.negativeShare, 0)}</dd></div>
      </dl>
    </section>
  )
}

function Quality({ data }: { data: Scenario }) {
  const stats = data.scenarios
  return (
    <section>
      <h2 className="h2">Calidad de la muestra</h2>
      <dl className="facts">
        <div><dt>Años de histórico</dt><dd>{plain(stats.yearsOfHistory, 1)}{stats.shortHistory && <span className="tag">histórico corto</span>}</dd></div>
        <div><dt>Ventanas</dt><dd>{plain(stats.windows, 0)}</dd></div>
        <div><dt>Ventanas independientes</dt><dd>≈ {stats.independentWindows}</dd></div>
      </dl>
      <p className="note">
        Las ventanas de un día a otro se solapan, por eso las independientes son pocas. Con menos de 250 ventanas no se muestra la
        distribución; con menos de 5 años lleva la etiqueta «histórico corto».
      </p>
    </section>
  )
}

function InProgressTable({ byIsin }: { byIsin: Map<string, Instrument> }) {
  const { portfolio } = usePortfolio()
  const rows = useInProgress(portfolio.id)
  // Si todas las filas tienen histórico corto, se dice una vez bajo la tabla en lugar de repetirlo en cada fila.
  const allShort = (rows.data?.length ?? 0) > 0 && rows.data!.every((r) => r.shortHistory)
  return (
    <section className="in-progress">
      <h2 className="h2">En marcha</h2>
      <p className="muted small">Tus posiciones abiertas, situadas dentro de lo que pasó históricamente al mismo plazo transcurrido.</p>
      {rows.isPending ? <Loading /> : rows.isError ? <ErrorNote error={rows.error} /> : rows.data.length === 0 ? (
        <Empty>No tienes compras abiertas.</Empty>
      ) : (
        <div className="table-scroll">
          <table className="table">
            <thead>
              <tr>
                <th>Compra</th><th>Activo</th><th>Plazo transcurrido</th><th className="num">Retorno desde la entrada</th>
                <th className="hide-narrow">Posición en la distribución</th><th className="num">Percentil</th>
              </tr>
            </thead>
            <tbody>
              {rows.data.map((r) => <Row key={r.purchaseId} row={r} instrument={byIsin.get(r.isin)} showTag={!allShort} />)}
            </tbody>
          </table>
        </div>
      )}
      <p className="note">El percentil indica en qué punto de lo ocurrido a ese plazo queda tu resultado. No es una probabilidad ni dice qué pasará después.</p>
      {allShort && <p className="note">Todos estos activos tienen histórico corto (menos de 5 años): la comparación descansa sobre pocos años.</p>}
    </section>
  )
}

function Row({ row, instrument, showTag }: { row: InProgress; instrument: Instrument | undefined; showTag: boolean }) {
  return (
    <tr>
      <td>{date(row.date)}</td>
      <td className="strong">{codeOf(instrument, row.isin)}{showTag && row.shortHistory && row.elapsedMonths > 0 && <span className="tag">histórico corto</span>}</td>
      <td>{row.elapsedMonths > 0 ? months(row.elapsedMonths) : 'menos de 1 mes'}</td>
      <td className="num strong">{signedPct(row.returnFraction)}</td>
      <td className="hide-narrow">
        {row.percentile === null ? <span className="muted">{row.elapsedMonths > 0 ? `${row.windows} ventanas, pocas para situarla` : '\u2014'}</span> : (
          <span className="rank" aria-hidden="true"><span className="rank-mark" style={{ left: `${row.percentile}%` }} /></span>
        )}
      </td>
      <td className="num">{row.percentile === null ? '\u2014' : `p${row.percentile}`}</td>
    </tr>
  )
}
