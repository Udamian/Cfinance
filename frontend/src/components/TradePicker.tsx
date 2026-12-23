import type { Instrument, Trade } from '../api/types.ts'
import { date } from '../lib/format.ts'
import { codeOf } from '../lib/instruments.ts'

interface Props {
  title: string
  trades: Trade[]
  selectedId: number
  byIsin: Map<string, Instrument>
  onSelect: (id: number) => void
}

/** Lista lateral de operaciones para elegir cuál se examina (Análisis y Comparador). */
export function TradePicker({ title, trades, selectedId, byIsin, onSelect }: Props) {
  return (
    <nav aria-label={title}>
      <h2 className="h2">{title}</h2>
      <ul className="trade-list">
        {trades.map((trade) => (
          <li key={trade.id}>
            <button type="button" className="trade-item lift" aria-pressed={selectedId === trade.id} onClick={() => onSelect(trade.id)}>
              <span className="chip-code">{codeOf(byIsin.get(trade.isin), trade.isin)}{trade.type === 'SELL' ? ' venta' : ''}</span>
              <span>{date(trade.date)}</span>
            </button>
          </li>
        ))}
      </ul>
    </nav>
  )
}
