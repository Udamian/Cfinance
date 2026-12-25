import { useState, type FormEvent } from 'react'
import { Link } from 'react-router-dom'
import { useDeleteTrade, useInstruments, useSaveInstrument, useSaveTrade, useTrades } from '../api/hooks.ts'
import { useDataSource } from '../api/context.tsx'
import { ApiError } from '../api/source.ts'
import type { Instrument, Trade, TradeCreated, TradeRequest, ValidationIssue } from '../api/types.ts'
import { Field } from '../components/Field.tsx'
import { PageHeader } from '../components/Page.tsx'
import { Empty, ErrorNote, Loading } from '../components/states.tsx'
import { date, eur, parseDecimal, price as priceText, quantity } from '../lib/format.ts'
import { codeOf, indexByIsin } from '../lib/instruments.ts'
import { usePortfolio } from '../state/portfolio.tsx'

const MOTIVE_MAX = 2000

interface FormState {
  type: 'buy' | 'sell'
  isin: string
  date: string
  quantity: string
  price: string
  commission: string
  amount: string
  motive: string
}

const EMPTY_FORM: FormState = { type: 'buy', isin: '', date: '', quantity: '', price: '', commission: '', amount: '', motive: '' }

const text = (n: number | null) => (n === null ? '' : String(n).replace('.', ','))

function fromTrade(trade: Trade): FormState {
  return {
    type: trade.type === 'BUY' ? 'buy' : 'sell', isin: trade.isin, date: trade.date, quantity: text(trade.quantity),
    price: text(trade.price), commission: text(trade.commission), amount: text(trade.amountEur), motive: trade.motive ?? '',
  }
}

export default function Operaciones() {
  const { portfolio } = usePortfolio()
  const trades = useTrades(portfolio.id)
  const instruments = useInstruments()
  const [editing, setEditing] = useState<Trade | null>(null)
  const { readOnly } = useDataSource()

  if (trades.isPending || instruments.isPending) return <main className="page"><Loading /></main>
  if (trades.isError) return <main className="page"><ErrorNote error={trades.error} /></main>
  if (instruments.isError) return <main className="page"><ErrorNote error={instruments.error} /></main>

  if (readOnly) {
    return (
      <main className="page narrow">
        <PageHeader title="Operaciones" lead="Lo que se decidió en esta cartera ficticia y lo que se escribió al hacerlo." />
        <div className="ops-readonly">
          <TradeList trades={trades.data} instruments={instruments.data} readOnly />
        </div>
      </main>
    )
  }

  return (
    <main className="page">
      <PageHeader
        title={editing ? 'Corregir una operación' : 'Registrar una operación'}
        lead="¿Qué decidiste y por qué? Apúntalo hoy: dentro de un año podrás contrastarlo con lo que ocurrió."
      />
      <div className="ops-columns">
        <TradeForm
          key={editing?.id ?? 'new'}
          portfolioId={portfolio.id}
          instruments={instruments.data}
          editing={editing}
          onDone={() => setEditing(null)}
        />
        <TradeList
          trades={trades.data}
          instruments={instruments.data}
          editingId={editing?.id ?? null}
          onEdit={(trade) => { setEditing(trade); window.scrollTo({ top: 0, behavior: 'smooth' }) }}
          onDeleted={(id) => { if (editing?.id === id) setEditing(null) }}
        />
      </div>
    </main>
  )
}

// --- formulario -----------------------------------------------------------------------------------

function TradeForm({ portfolioId, instruments, editing, onDone }: {
  portfolioId: number; instruments: Instrument[]; editing: Trade | null; onDone: () => void
}) {
  const [form, setForm] = useState<FormState>(editing ? fromTrade(editing) : EMPTY_FORM)
  const [problems, setProblems] = useState<Record<string, string[]>>({})
  const [saved, setSaved] = useState<TradeCreated | null>(null)
  const [addingInstrument, setAddingInstrument] = useState(false)
  const save = useSaveTrade()

  const set = (patch: Partial<FormState>) => { setForm((f) => ({ ...f, ...patch })); setSaved(null) }
  const sorted = [...instruments].sort((a, b) => codeOf(a, a.isin).localeCompare(codeOf(b, b.isin)))

  function submit(event: FormEvent) {
    event.preventDefault()
    const local: Record<string, string[]> = {}
    const number = (field: keyof FormState, label: string, required: boolean) => {
      const value = parseDecimal(form[field])
      if (form[field].trim() !== '' && value === null) local[field] = [`${label}: escribe un número.`]
      else if (required && value === null) local[field] = [`${label} es ${label.startsWith('El ') ? 'obligatorio' : 'obligatoria'}.`]
      return value
    }
    if (form.isin === '') local.isin = ['Elige un instrumento.']
    if (form.date === '') local.date = ['La fecha es obligatoria.']
    const qty = number('quantity', 'La cantidad', true)
    const price = number('price', 'El precio', true)
    const commission = number('commission', 'La comisión', false)
    const amount = number('amount', 'El importe', false)
    setProblems(local)
    if (Object.keys(local).length > 0 || qty === null || price === null) return

    const request: TradeRequest = {
      portfolioId, isin: form.isin, date: form.date, type: form.type, quantity: qty, price, commission, amountEur: amount,
      motive: form.motive.trim() === '' ? null : form.motive,
    }
    save.mutate({ id: editing?.id ?? null, request }, {
      onSuccess: (result) => {
        setProblems({})
        if (editing) { onDone(); return }
        setSaved(result)
        setForm({ ...EMPTY_FORM, type: form.type, isin: form.isin })
      },
      onError: (error) => setProblems(error instanceof ApiError ? error.byField() : { '': [String(error)] }),
    })
  }

  const placed = new Set([...Object.keys(form), 'amountEur'])
  const unplaced = Object.entries(problems).filter(([field]) => !placed.has(field)).flatMap(([, messages]) => messages)

  return (
    <form className="form" onSubmit={submit} noValidate>
      <div className="field">
        <span id="type-label">Tipo de operación</span>
        <div className="segmented" role="group" aria-labelledby="type-label">
          <button type="button" aria-pressed={form.type === 'buy'} onClick={() => set({ type: 'buy' })}>Compra</button>
          <button type="button" aria-pressed={form.type === 'sell'} onClick={() => set({ type: 'sell' })}>Venta</button>
        </div>
      </div>

      <Field label="Instrumento" problems={problems.isin} hint={
        <>Solo ETF de acumulación que cotizan en euros.{' '}
          <button type="button" className="text-button accent" onClick={() => setAddingInstrument((v) => !v)}>
            ¿No está? Dar de alta un instrumento
          </button></>
      }>
        <select value={form.isin} onChange={(e) => set({ isin: e.target.value })} aria-invalid={!!problems.isin}>
          <option value="">Elige un instrumento</option>
          {sorted.map((i) => <option key={i.isin} value={i.isin}>{codeOf(i, i.isin)} · {i.name} · {i.isin}</option>)}
        </select>
      </Field>
      {addingInstrument && (
        <InstrumentPanel onCreated={(isin) => { set({ isin }); setAddingInstrument(false) }} onCancel={() => setAddingInstrument(false)} />
      )}

      <div className="form-row">
        <Field label="Fecha" problems={problems.date}>
          <input type="date" value={form.date} onChange={(e) => set({ date: e.target.value })} aria-invalid={!!problems.date} />
        </Field>
        <Field label="Cantidad" problems={problems.quantity}>
          <input inputMode="decimal" value={form.quantity} onChange={(e) => set({ quantity: e.target.value })} aria-invalid={!!problems.quantity} />
        </Field>
      </div>
      <div className="form-row">
        <Field label="Precio unitario (€)" problems={problems.price}>
          <input inputMode="decimal" value={form.price} onChange={(e) => set({ price: e.target.value })} aria-invalid={!!problems.price} />
        </Field>
        <Field label="Comisión (€) · opcional" problems={problems.commission}>
          <input inputMode="decimal" value={form.commission} onChange={(e) => set({ commission: e.target.value })} aria-invalid={!!problems.commission} />
        </Field>
      </div>
      <Field label="Importe pagado en euros · opcional" problems={problems.amountEur ?? problems.amount} hint="Con la comisión incluida. Si lo rellenas, es la base del coste.">
        <input inputMode="decimal" value={form.amount} onChange={(e) => set({ amount: e.target.value })} />
      </Field>
      <Field label="Tu motivo · opcional" problems={problems.motive} hint={
        <span className="motive-hint">
          <span>Se guarda con la fecha en que lo escribes, para contrastar lo que pensabas entonces con lo que pasó.</span>
          <span>{quantity(form.motive.length)} / {MOTIVE_MAX.toLocaleString('es-ES', { useGrouping: true })}</span>
        </span>
      }>
        <textarea value={form.motive} onChange={(e) => set({ motive: e.target.value })} aria-invalid={!!problems.motive} />
      </Field>

      {unplaced.length > 0 && <ul className="warnings error" role="alert">{unplaced.map((m) => <li key={m}>{m}</li>)}</ul>}
      {saved && <SavedNotice result={saved} />}

      <div className="form-actions">
        <button type="submit" className="action" disabled={save.isPending}>
          {editing ? 'Guardar cambios' : 'Guardar operación'}
        </button>
        {editing && <button type="button" className="text-button" onClick={onDone}>Cancelar</button>}
      </div>
    </form>
  )
}

function SavedNotice({ result }: { result: TradeCreated }) {
  const warnings: ValidationIssue[] = result.warnings
  return (
    <div className="notice" role="status">
      <p><strong>Operación guardada.</strong></p>
      {warnings.length > 0 && (
        <>
          <p><strong>Avisos, no impiden guardar:</strong></p>
          <ul>{warnings.map((w) => <li key={w.code + w.message}>{w.message}</li>)}</ul>
        </>
      )}
    </div>
  )
}

// --- alta de instrumento ---------------------------------------------------------------------------

function InstrumentPanel({ onCreated, onCancel }: { onCreated: (isin: string) => void; onCancel: () => void }) {
  const [isin, setIsin] = useState('')
  const [name, setName] = useState('')
  const [reference, setReference] = useState('')
  const [backup, setBackup] = useState('')
  const [launch, setLaunch] = useState('')
  const [problems, setProblems] = useState<Record<string, string[]>>({})
  const save = useSaveInstrument()

  function submit(event: { preventDefault(): void; stopPropagation(): void }) {
    event.preventDefault()
    event.stopPropagation()
    save.mutate({
      isin: null,
      request: {
        isin: isin.trim(), name: name.trim(), accumulating: true, launchDate: launch === '' ? null : launch,
        referenceSymbol: reference.trim(), backupSymbol: backup.trim() === '' ? null : backup.trim(),
      },
    }, {
      onSuccess: (created) => onCreated(created.isin),
      onError: (error) => setProblems(error instanceof ApiError ? error.byField() : { '': [String(error)] }),
    })
  }

  return (
    <fieldset
      className="panel-box"
      onKeyDown={(event) => {
        // Intro dentro de este panel da de alta el instrumento, no envía el formulario de la operación.
        if (event.key === 'Enter' && event.target instanceof HTMLInputElement) submit(event)
      }}
    >
      <legend className="h4">Nuevo instrumento</legend>
      <p className="small muted">Solo ETF de acumulación en euros. El símbolo es el de Yahoo Finance (Xetra termina en .DE, Milán en .MI).</p>
      <div className="form-row">
        <Field label="ISIN" problems={problems.isin}><input value={isin} onChange={(e) => setIsin(e.target.value)} maxLength={12} /></Field>
        <Field label="Símbolo Xetra" problems={problems.referenceSymbol}><input value={reference} onChange={(e) => setReference(e.target.value)} placeholder="VUAA.DE" /></Field>
      </div>
      <Field label="Nombre" problems={problems.name}><input value={name} onChange={(e) => setName(e.target.value)} /></Field>
      <div className="form-row">
        <Field label="Símbolo de respaldo · opcional" problems={problems.backupSymbol}><input value={backup} onChange={(e) => setBackup(e.target.value)} placeholder="VUAA.MI" /></Field>
        <Field label="Fecha de lanzamiento · opcional" problems={problems.launchDate}><input type="date" value={launch} onChange={(e) => setLaunch(e.target.value)} /></Field>
      </div>
      {problems['']?.map((m) => <p key={m} className="problem">{m}</p>)}
      {problems.accumulating?.map((m) => <p key={m} className="problem">{m}</p>)}
      <div className="form-actions">
        <button type="button" className="action" disabled={save.isPending} onClick={submit}>Dar de alta</button>
        <button type="button" className="text-button" onClick={onCancel}>Cancelar</button>
      </div>
    </fieldset>
  )
}

// --- cuaderno de operaciones -----------------------------------------------------------------------

/** Las operaciones de más reciente a más antigua, con lo que se escribió al hacerlas. */
function TradeList({ trades, instruments, readOnly = false, editingId = null, onEdit, onDeleted }: {
  trades: Trade[]; instruments: Instrument[]; readOnly?: boolean
  editingId?: number | null; onEdit?: (t: Trade) => void; onDeleted?: (id: number) => void
}) {
  const byIsin = indexByIsin(instruments)
  const remove = useDeleteTrade()
  const [confirming, setConfirming] = useState<number | null>(null)

  return (
    <section>
      <h2 className="h2">{readOnly ? 'El cuaderno de operaciones' : 'Tu cuaderno de operaciones'}</h2>
      {trades.length === 0 ? <Empty>Aún no hay operaciones. La primera que guardes aparecerá aquí.</Empty> : (
        <>
          <p className="muted small">
            {trades.length} {trades.length === 1 ? 'operación' : 'operaciones'}, del {date(trades[0].date)} al {date(trades[trades.length - 1].date)}.
          </p>
          <ul className="journal">
            {[...trades].reverse().map((t) => {
              const code = codeOf(byIsin.get(t.isin), t.isin)
              return (
                <li key={t.id} className="entry" aria-current={editingId === t.id ? 'true' : undefined}>
                  <div className="entry-head">
                    <span className="entry-code">{code}</span>
                    <span className="entry-kind">{t.type === 'BUY' ? 'Compra' : 'Venta'} del {date(t.date)}</span>
                    <span className="entry-amount">{eur(t.amountEur ?? t.quantity * t.price)}</span>
                  </div>
                  {t.motive
                    ? <p className="entry-motive serif">«{t.motive}»</p>
                    : <p className="entry-motive none">Sin motivo anotado.</p>}
                  <div className="entry-foot">
                    <span>{quantity(t.quantity)} participaciones a {priceText(t.price)} €</span>
                    <span className="entry-actions">
                      {confirming === t.id ? (
                        <>
                          <span>¿Borrar?</span>
                          <button type="button" className="text-button danger" disabled={remove.isPending}
                            onClick={() => remove.mutate(t.id, { onSuccess: () => { setConfirming(null); onDeleted?.(t.id) } })}>Sí, borrar</button>
                          <button type="button" className="text-button" onClick={() => setConfirming(null)}>No</button>
                        </>
                      ) : (
                        <>
                          <Link to={`/analisis?op=${t.id}`} className="text-button" aria-label={`Ver el análisis de la operación del ${date(t.date)}`}>Ver el Corte</Link>
                          {!readOnly && (
                            <>
                              <button type="button" className="text-button" onClick={() => onEdit?.(t)} aria-label={`Editar la operación del ${date(t.date)}`}>Editar</button>
                              <button type="button" className="text-button" onClick={() => setConfirming(t.id)} aria-label={`Borrar la operación del ${date(t.date)}`}>Borrar</button>
                            </>
                          )}
                        </>
                      )}
                    </span>
                  </div>
                </li>
              )
            })}
          </ul>
          {remove.isError && <ErrorNote error={remove.error} />}
          {!readOnly && (
            <p className="muted small note-below">
              Corregir o borrar una compra recalcula los lotes y los análisis de ese ETF. Se rechaza si deja sin cobertura una venta posterior.
            </p>
          )}
        </>
      )}
    </section>
  )
}
