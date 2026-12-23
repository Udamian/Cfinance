import { useMemo, useState } from 'react'
import { Link } from 'react-router-dom'
import { useCash, useEvolution, useInstruments, usePositions, useTrades } from '../api/hooks.ts'
import type { CashSegment, EvolutionPoint, Instrument, Trade } from '../api/types.ts'
import { Sparkline } from '../components/charts/Sparkline.tsx'
import { ValueCostChart, type ChartMark, type ChartPoint } from '../components/charts/ValueCostChart.tsx'
import { Finding } from '../components/Page.tsx'
import { Empty, ErrorNote, Loading } from '../components/states.tsx'
import { TradeCut } from '../components/TradeCut.tsx'
import { periodStart } from '../lib/dates.ts'
import { date, eur, longDate, pct, signedEur, signedPct } from '../lib/format.ts'
import { codeOf, indexByIsin } from '../lib/instruments.ts'
import { useHighestEntryFinding } from '../lib/useFinding.ts'
import { usePortfolio } from '../state/portfolio.tsx'

type TabId = 'ALL' | 'CASH' | string

const PERIODS: { label: string; months: number | null }[] = [
  { label: '6 meses', months: 6 },
  { label: '1 año', months: 12 },
  { label: 'Todo', months: null },
]

export default function Inicio() {
  const { portfolio } = usePortfolio()
  const pid = portfolio.id
  const positions = usePositions(pid)
  const evolution = useEvolution(pid)
  const trades = useTrades(pid)
  const instruments = useInstruments()
  const cash = useCash(pid)

  const [tab, setTab] = useState<TabId>('ALL')
  const [months, setMonths] = useState<number | null>(null)
  const [chosenTrade, setChosenTrade] = useState<number | null>(null)

  const byIsin = indexByIsin(instruments.data)
  const finding = useHighestEntryFinding(trades.data, byIsin)

  const queries = [positions, evolution, trades, instruments, cash]
  const failed = queries.find((q) => q.isError)
  if (failed?.error) return <main className="page home"><ErrorNote error={failed.error} /></main>
  if (queries.some((q) => q.isPending)) return <main className="page home"><Loading /></main>

  const points = evolution.data!.points
  if (trades.data!.length === 0 || points.length === 0) {
    return (
      <main className="page home">
        <section className="empty-home">
          <h1 className="serif title">Tu cartera está vacía</h1>
          <p className="lead">Registra tu primera operación y aquí verás cómo evoluciona y cómo te fue en cada compra.</p>
          <Link to="/operaciones" className="action as-link">Registrar una operación</Link>
        </section>
      </main>
    )
  }

  const last = points[points.length - 1]
  const valuation = evolution.data!.valuationDate ?? last.date
  const tradeList = trades.data!
  const selectedId = chosenTrade ?? defaultTrade(tradeList)

  return (
    <main className="page home">
      <section className="hero">
        <div className="wealth-plate">
          <div className="wealth">
            <div className="wealth-main">
              <p className="wealth-label serif">Patrimonio a {longDate(valuation)}</p>
              <p className="wealth-figure serif">{eur(last.patrimony)}</p>
            </div>
            <dl className="wealth-summary">
              <div><dt>Invertido hoy vale</dt><dd>{eur(last.investments)}</dd></div>
              <div><dt>Te costó</dt><dd>{eur(last.cost)}</dd></div>
              <div><dt>Diferencia</dt><dd>{signedEur(last.gain)} ({signedPct(last.cost === 0 ? null : last.gain / last.cost)})</dd></div>
              <div><dt>En efectivo</dt><dd>{eur(last.cash)}</dd></div>
            </dl>
          </div>
        </div>
        <AssetTabs
          portfolioId={pid}
          total={points}
          positions={positions.data!.positions}
          byIsin={byIsin}
          cash={cash.data!}
          selected={tab}
          onSelect={setTab}
        />
      </section>

      <div className="home-columns">
        <section className="evolution">
          <EvolutionPanel
            portfolioId={pid}
            tab={tab}
            total={points}
            valuation={valuation}
            months={months}
            onMonths={setMonths}
            trades={tradeList}
            byIsin={byIsin}
            selectedTrade={selectedId}
            onSelectTrade={setChosenTrade}
          />
          <ul className="chips" aria-label="Operaciones">
            {tradeList.map((trade) => (
              <li key={trade.id}>
                <button
                  type="button"
                  className="chip lift"
                  aria-pressed={selectedId === trade.id}
                  onClick={() => setChosenTrade(trade.id)}
                >
                  <span className="chip-code">
                    {codeOf(byIsin.get(trade.isin), trade.isin)}{trade.type === 'SELL' ? ' venta' : ''}
                  </span>
                  <span className="chip-date">{date(trade.date)}</span>
                </button>
              </li>
            ))}
          </ul>
          {finding && <Finding>{finding}</Finding>}
        </section>

        <section className="cut-column">
          {selectedId === null ? <Empty>Elige una operación para ver su Corte.</Empty> : (
            <>
              <TradeCut tradeId={selectedId} portfolioId={pid} />
              <p className="cut-more"><Link to={`/analisis?op=${selectedId}`}>Ver el análisis completo</Link></p>
            </>
          )}
        </section>
      </div>
    </main>
  )
}

function defaultTrade(trades: Trade[]): number | null {
  const buys = trades.filter((t) => t.type === 'BUY')
  const pool = buys.length > 0 ? buys : trades
  return pool.length === 0 ? null : pool[pool.length - 1].id
}

// --- pestañas de activo ---------------------------------------------------------------------------

interface TabsProps {
  portfolioId: number
  total: EvolutionPoint[]
  positions: { isin: string; value: number; returnFraction: number | null }[]
  byIsin: Map<string, Instrument>
  cash: CashSegment[]
  selected: TabId
  onSelect: (id: TabId) => void
}

function AssetTabs({ portfolioId, total, positions, byIsin, cash, selected, onSelect }: TabsProps) {
  const last = total[total.length - 1]
  const sorted = [...positions].sort((a, b) => b.value - a.value)
  return (
    <div className="tabs" style={{ ['--tab-count' as string]: sorted.length + 2 }} role="group" aria-label="Activos">
      <Tab
        id="ALL" selected={selected} onSelect={onSelect} code="Inversiones" variation={signedPct(last.cost === 0 ? null : last.gain / last.cost)}
        amount={eur(last.investments)} values={returnSeries(total)} zero={0}
      />
      {sorted.map((position) => (
        <AssetTab
          key={position.isin} portfolioId={portfolioId} isin={position.isin} selected={selected} onSelect={onSelect}
          code={codeOf(byIsin.get(position.isin), position.isin)} variation={signedPct(position.returnFraction)} amount={eur(position.value)}
        />
      ))}
      <Tab
        id="CASH" selected={selected} onSelect={onSelect} code="Efectivo" variation={weightedTae(cash)}
        amount={eur(last.cash)} values={total.map((p) => p.cash)}
      />
    </div>
  )
}

/** La pestaña de un activo pide su propia evolución para dibujar el minigráfico. */
function AssetTab(props: { portfolioId: number; isin: string; code: string; variation: string; amount: string; selected: TabId; onSelect: (id: TabId) => void }) {
  const evolution = useEvolution(props.portfolioId, props.isin)
  const values = returnSeries(evolution.data?.points ?? [])
  return <Tab id={props.isin} code={props.code} variation={props.variation} amount={props.amount} values={values} zero={0} selected={props.selected} onSelect={props.onSelect} />
}

/**
 * Rentabilidad sobre el coste de cada día. Es lo que se dibuja en las pestañas: el valor en bruto sube a saltos con
 * cada aportación y no dice nada de cómo le ha ido al activo.
 */
function returnSeries(points: EvolutionPoint[]): number[] {
  return points.filter((p) => p.cost > 0).map((p) => p.investments / p.cost - 1)
}

function Tab({ id, code, variation, amount, values, zero, selected, onSelect }: {
  id: TabId; code: string; variation: string; amount: string; values: number[]; zero?: number; selected: TabId; onSelect: (id: TabId) => void
}) {
  return (
    <button type="button" className="tab lift" aria-pressed={selected === id} onClick={() => onSelect(id)}>
      <span className="tab-head"><span className="tab-code">{code}</span><span className="tab-variation">{variation}</span></span>
      <Sparkline values={values} zero={zero} />
      <span className="tab-amount serif">{amount}</span>
    </button>
  )
}

/** TAE medio de los tramos vigentes, ponderado por saldo, para la pestaña de efectivo. */
function weightedTae(segments: CashSegment[]): string {
  const latest = new Map<string, CashSegment>()
  for (const s of [...segments].sort((a, b) => a.since.localeCompare(b.since))) latest.set(s.name, s)
  const current = [...latest.values()].filter((s) => s.tae !== null && s.balance > 0)
  const balance = current.reduce((sum, s) => sum + s.balance, 0)
  if (balance === 0) return '\u2014'
  const tae = current.reduce((sum, s) => sum + s.balance * (s.tae as number), 0) / balance
  return `${pct(tae, 0)} TAE`
}

// --- evolución ------------------------------------------------------------------------------------

interface EvolutionProps {
  portfolioId: number
  tab: TabId
  total: EvolutionPoint[]
  valuation: string
  months: number | null
  onMonths: (months: number | null) => void
  trades: Trade[]
  byIsin: Map<string, Instrument>
  selectedTrade: number | null
  onSelectTrade: (id: number) => void
}

function EvolutionPanel(props: EvolutionProps) {
  const { portfolioId, tab, total, valuation, months, onMonths, trades, byIsin, selectedTrade, onSelectTrade } = props
  const asset = tab !== 'ALL' && tab !== 'CASH' ? tab : undefined
  const single = useEvolution(portfolioId, asset)
  const source = asset ? single.data?.points : total

  const start = periodStart(valuation, months)
  const series: ChartPoint[] = useMemo(() => {
    const raw = source ?? []
    const from = start === null ? raw : raw.filter((p) => p.date >= start)
    return tab === 'CASH'
      ? from.map((p) => ({ date: p.date, value: p.cash }))
      : from.map((p) => ({ date: p.date, value: p.investments, cost: p.cost }))
  }, [source, start, tab])

  const marks: ChartMark[] = useMemo(() => {
    if (tab === 'CASH') return []
    return trades.filter((t) => asset === undefined || t.isin === asset).map((t) => ({
      id: t.id, date: t.date, type: t.type === 'BUY' ? 'buy' : 'sell',
      label: `${t.type === 'BUY' ? 'Compra' : 'Venta'} de ${codeOf(byIsin.get(t.isin), t.isin)} el ${date(t.date)}`,
    }))
  }, [trades, tab, asset, byIsin])

  const first = series[0]
  const end = series[series.length - 1]
  const title = tab === 'CASH' ? 'Saldo del efectivo' : 'Valor frente a lo que te costó'

  return (
    <>
      <div className="panel-head">
        <div>
          <h2 className="h2">{title}</h2>
          {end && (
            <p className="muted small">
              {tab === 'CASH' ? (
                <>Saldo estimado <span className="strong">{eur(end.value)}</span></>
              ) : (
                <>
                  Valor <span className="strong">{eur(end.value)}</span> · diferencia{' '}
                  <span className="strong">{signedEur(end.value - (end.cost ?? 0))}</span> ({signedPct(end.cost ? end.value / end.cost - 1 : null)} sobre el coste)
                </>
              )}
            </p>
          )}
        </div>
        <div className="segmented" role="group" aria-label="Periodo">
          {PERIODS.map((period) => (
            <button key={period.label} type="button" aria-pressed={months === period.months} onClick={() => onMonths(period.months)}>
              {period.label}
            </button>
          ))}
        </div>
      </div>
      {series.length < 2 ? <Empty>Sin datos para este periodo.</Empty> : (
        <ValueCostChart
          points={series}
          marks={marks}
          selectedMarkId={selectedTrade}
          onSelectMark={onSelectTrade}
          valueLabel={tab === 'CASH' ? 'Saldo' : 'Valor'}
          description={`${title}, desde ${first ? longDate(first.date) : ''} hasta ${end ? longDate(end.date) : ''}`}
        />
      )}
      <p className="legend muted">
        {tab === 'CASH' ? 'Línea continua: saldo estimado con el TAE.' : 'Línea continua: valor. Discontinua: coste. Círculos: compras. Rombo: venta. Las pestañas dibujan la rentabilidad sobre el coste.'}
      </p>
    </>
  )
}
