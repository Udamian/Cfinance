import { useMemo, useState, type FormEvent } from 'react'
import { useCash, useDeleteCash, usePositions, useSaveCash } from '../api/hooks.ts'
import { ApiError } from '../api/source.ts'
import type { CashSegment } from '../api/types.ts'
import { ValueCostChart, type ChartMark } from '../components/charts/ValueCostChart.tsx'
import { Field } from '../components/Field.tsx'
import { Finding, PageHeader } from '../components/Page.tsx'
import { Empty, ErrorNote, Loading } from '../components/states.tsx'
import { cashOn, cashSeries, currentSegments, segmentValue } from '../lib/cash.ts'
import { date, eur, longDate, parseDecimal, pct } from '../lib/format.ts'
import { useDataSource } from '../api/context.tsx'
import { usePortfolio } from '../state/portfolio.tsx'

interface FormState { name: string; since: string; balance: string; tae: string }

function today(): string {
  return new Date().toISOString().slice(0, 10)
}

/** Texto de «Lo más llamativo»: la TAE vigente de una cuenta frente a la de su primer tramo, si cambió. */
function cashFinding(segments: CashSegment[], on: string): string | null {
  const byName = new Map<string, CashSegment[]>()
  for (const s of segments) byName.set(s.name, [...(byName.get(s.name) ?? []), s].sort((a, b) => a.since.localeCompare(b.since)))
  for (const [name, list] of byName) {
    const first = list[0]
    const current = currentSegments(list, on)[0]
    if (list.length > 1 && current && first.tae !== null && current.tae !== null && first.tae !== current.tae) {
      return `el tramo vigente de ${name} paga un ${pct(current.tae, 2)} TAE; el primero pagaba un ${pct(first.tae, 2)}.`
    }
  }
  return null
}

export default function Efectivo() {
  const { portfolio } = usePortfolio()
  const { readOnly } = useDataSource()
  const cash = useCash(portfolio.id)
  const positions = usePositions(portfolio.id)
  const [editing, setEditing] = useState<CashSegment | null>(null)

  const segments = useMemo(() => cash.data ?? [], [cash.data])
  const end = positions.data?.valuationDate ?? today()
  const series = useMemo(() => cashSeries(segments, end), [segments, end])
  const marks: ChartMark[] = useMemo(
    () => segments.filter((s) => s.since <= end).map((s) => ({
      id: s.id, type: 'buy' as const, date: s.since, label: `Inicio del tramo de ${s.name} el ${date(s.since)}`,
    })),
    [segments, end],
  )

  if (cash.isPending) return <main className="page"><Loading /></main>
  if (cash.isError) return <main className="page"><ErrorNote error={cash.error} /></main>

  const current = currentSegments(segments, end)
  const total = cashOn(segments, end)
  const startBalance = current.reduce((sum, s) => sum + s.balance, 0)
  const interest = current.reduce((sum, s) => sum + segmentValue(s, end) - s.balance, 0)
  const withTae = current.filter((s) => s.tae !== null && s.balance > 0)
  const weighted = withTae.length === 0 ? null : withTae.reduce((sum, s) => sum + s.balance * (s.tae as number), 0) / withTae.reduce((sum, s) => sum + s.balance, 0)
  const finding = cashFinding(segments, end)

  return (
    <main className="page">
      <PageHeader title="Efectivo" lead="¿Cuánto tienes en liquidez y cuánto rinde?" />
      {finding && <Finding>{finding}</Finding>}

      <div className="two-columns">
        <section>
          <h2 className="h2">Saldo a lo largo del tiempo</h2>
          <p className="muted small">Cada círculo es el inicio de un tramo. Dentro de un tramo, el saldo crece con la TAE.</p>
          {series.length < 2 ? <Empty>Aún no hay tramos con los que dibujar el saldo.</Empty> : (
            <ValueCostChart
              points={series} marks={marks} height={280} valueLabel="Saldo"
              description={`Saldo de efectivo de ${date(series[0].date)} a ${date(series[series.length - 1].date)}; ahora ${eur(total)}.`}
            />
          )}
        </section>
        <aside>
          <p className="wealth-label serif">Efectivo a {longDate(end)}</p>
          <p className="wealth-figure serif cash-figure">{eur(total)}</p>
          <dl className="facts">
            <div><dt>TAE del tramo vigente</dt><dd>{pct(weighted, 2)}</dd></div>
            <div><dt>Saldo al empezar el tramo</dt><dd>{eur(startBalance)}</dd></div>
            <div><dt>Intereses estimados del tramo</dt><dd>{eur(interest)}</dd></div>
          </dl>
          <p className="note">Es una aproximación: los intereses reales se abonan periódicamente.</p>
          <p className="note">El efectivo es independiente de las operaciones: comprar un ETF no lo descuenta. Los cambios de saldo se apuntan a mano.</p>
        </aside>
      </div>

      <div className="two-columns">
        <SegmentTable segments={segments} end={end} readOnly={readOnly} editingId={editing?.id ?? null} onEdit={setEditing} />
        {!readOnly && (
          <SegmentForm
            key={editing?.id ?? 'new'} portfolioId={portfolio.id} editing={editing} segments={segments}
            defaults={{ since: end, balance: total }} onDone={() => setEditing(null)}
          />
        )}
      </div>
    </main>
  )
}

function SegmentTable({ segments, end, readOnly, editingId, onEdit }: {
  segments: CashSegment[]; end: string; readOnly: boolean; editingId: number | null; onEdit: (s: CashSegment) => void
}) {
  const remove = useDeleteCash()
  const [confirming, setConfirming] = useState<number | null>(null)
  const currentIds = new Set(currentSegments(segments, end).map((s) => s.id))
  const sorted = [...segments].sort((a, b) => a.since.localeCompare(b.since) || a.id - b.id)

  return (
    <section>
      <h2 className="h2">Tramos</h2>
      <p className="muted small">Un cambio de saldo o de TAE crea un tramo nuevo.</p>
      {sorted.length === 0 ? <Empty>Aún no hay tramos de efectivo.</Empty> : (
        <div className="table-scroll">
        <table className="table">
          <thead>
            <tr><th>Cuenta</th><th>Desde</th><th className="num">Saldo</th><th className="num">TAE</th><th>Estado</th>{!readOnly && <th />}</tr>
          </thead>
          <tbody>
            {sorted.map((s) => (
              <tr key={s.id} aria-selected={editingId === s.id}>
                <td className="strong">{s.name}</td>
                <td>{date(s.since)}</td>
                <td className="num">{eur(s.balance)}</td>
                <td className="num">{s.tae === null ? '\u2014' : pct(s.tae, 2)}</td>
                <td>{s.since > end ? 'Futuro' : currentIds.has(s.id) ? 'Vigente' : 'Cerrado'}</td>
                {!readOnly && (
                  <td className="actions">
                    {confirming === s.id ? (
                      <>
                        <span className="small">¿Borrar?</span>{' '}
                        <button type="button" className="text-button danger" disabled={remove.isPending}
                          onClick={() => remove.mutate(s.id, { onSuccess: () => setConfirming(null) })}>Sí, borrar</button>{' '}
                        <button type="button" className="text-button" onClick={() => setConfirming(null)}>No</button>
                      </>
                    ) : (
                      <>
                        <button type="button" className="text-button" onClick={() => onEdit(s)} aria-label={`Editar el tramo del ${date(s.since)}`}>Editar</button>{' '}
                        <button type="button" className="text-button" onClick={() => setConfirming(s.id)} aria-label={`Borrar el tramo del ${date(s.since)}`}>Borrar</button>
                      </>
                    )}
                  </td>
                )}
              </tr>
            ))}
          </tbody>
        </table>
        </div>
      )}
      {remove.isError && <ErrorNote error={remove.error} />}
    </section>
  )
}

function SegmentForm({ portfolioId, editing, segments, defaults, onDone }: {
  portfolioId: number; editing: CashSegment | null; segments: CashSegment[]; defaults: { since: string; balance: number }; onDone: () => void
}) {
  const names = [...new Set(segments.map((s) => s.name))]
  const [form, setForm] = useState<FormState>(editing
    ? { name: editing.name, since: editing.since, balance: String(editing.balance).replace('.', ','), tae: editing.tae === null ? '' : String(+(editing.tae * 100).toFixed(4)).replace('.', ',') }
    : { name: names[0] ?? 'Cuenta remunerada', since: defaults.since, balance: String(Math.round(defaults.balance * 100) / 100).replace('.', ','), tae: '' })
  const [problems, setProblems] = useState<Record<string, string[]>>({})
  const save = useSaveCash()
  const set = (patch: Partial<FormState>) => setForm((f) => ({ ...f, ...patch }))

  function submit(event: FormEvent) {
    event.preventDefault()
    const local: Record<string, string[]> = {}
    const balance = parseDecimal(form.balance)
    const taePct = form.tae.trim() === '' ? null : parseDecimal(form.tae)
    if (form.name.trim() === '') local.name = ['El nombre de la cuenta es obligatorio.']
    if (form.since === '') local.since = ['La fecha es obligatoria.']
    if (balance === null) local.balance = ['El saldo es obligatorio.']
    else if (balance < 0) local.balance = ['El saldo no puede ser negativo.']
    if (form.tae.trim() !== '' && taePct === null) local.tae = ['La TAE debe ser un número.']
    setProblems(local)
    if (Object.keys(local).length > 0 || balance === null) return
    save.mutate({
      id: editing?.id ?? null,
      request: { portfolioId, name: form.name.trim(), since: form.since, balance, tae: taePct === null ? null : taePct / 100 },
    }, {
      onSuccess: () => { setProblems({}); if (editing) onDone(); else set({ tae: '' }) },
      onError: (error) => setProblems(error instanceof ApiError ? error.byField() : { '': [String(error)] }),
    })
  }

  return (
    <form className="form" onSubmit={submit} noValidate>
      <h2 className="h2">{editing ? 'Corregir un tramo' : 'Añadir un tramo'}</h2>
      <Field label="Cuenta" problems={problems.name}>
        <input list="cash-names" value={form.name} onChange={(e) => set({ name: e.target.value })} aria-invalid={!!problems.name} />
      </Field>
      <datalist id="cash-names">{names.map((n) => <option key={n} value={n} />)}</datalist>
      <div className="form-row">
        <Field label="Desde" problems={problems.since}>
          <input type="date" value={form.since} onChange={(e) => set({ since: e.target.value })} aria-invalid={!!problems.since} />
        </Field>
        <Field label="Saldo (€)" problems={problems.balance}>
          <input inputMode="decimal" value={form.balance} onChange={(e) => set({ balance: e.target.value })} aria-invalid={!!problems.balance} />
        </Field>
      </div>
      <Field label="TAE (%) · opcional" problems={problems.tae} hint="Déjala vacía si la cuenta no remunera.">
        <input inputMode="decimal" value={form.tae} onChange={(e) => set({ tae: e.target.value })} aria-invalid={!!problems.tae} />
      </Field>
      {problems['']?.map((m) => <p key={m} className="problem">{m}</p>)}
      <div className="form-actions">
        <button type="submit" className="action" disabled={save.isPending}>{editing ? 'Guardar cambios' : 'Añadir tramo'}</button>
        {editing && <button type="button" className="text-button" onClick={onDone}>Cancelar</button>}
      </div>
    </form>
  )
}
