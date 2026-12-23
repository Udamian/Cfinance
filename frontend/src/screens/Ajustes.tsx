import { useState, type ChangeEvent, type FormEvent } from 'react'
import { useDataSource } from '../api/context.tsx'
import { useCreatePortfolio, useInstruments, usePriceStatus, useRestoreBackup, useSaveSettings, useSettings } from '../api/hooks.ts'
import { ApiError } from '../api/source.ts'
import type { Instrument, PriceStatus, RestoreResult, Settings } from '../api/types.ts'
import { Field } from '../components/Field.tsx'
import { Finding, PageHeader } from '../components/Page.tsx'
import { ErrorNote, Loading } from '../components/states.tsx'
import { date, parseDecimal, pct } from '../lib/format.ts'
import { codeOf, indexByIsin } from '../lib/instruments.ts'
import { DATA_SOURCE_NOTE, LEGAL } from '../lib/legal.ts'
import { setTheme, useThemePreference, type ThemePreference } from '../lib/theme.ts'
import { usePortfolio } from '../state/portfolio.tsx'

export default function Ajustes() {
  const { portfolio, portfolios, select } = usePortfolio()
  const { readOnly } = useDataSource()
  const settings = useSettings(portfolio.id)
  const instruments = useInstruments()
  const status = usePriceStatus()

  if (settings.isPending || instruments.isPending || status.isPending) return <main className="page"><Loading /></main>
  const failed = [settings, instruments, status].find((q) => q.isError)
  if (failed?.error) return <main className="page"><ErrorNote error={failed.error} /></main>

  const byIsin = indexByIsin(instruments.data)
  const finding = priceFinding(status.data!, settings.data!.staleDays)

  return (
    <main className="page">
      <PageHeader title="Ajustes" lead="¿Cómo quieres que avise y compare la aplicación?" />
      {finding && <Finding>{finding}</Finding>}

      <div className="two-columns settings-columns">
        <div className="stack">
          <SettingsForm key={portfolio.id}
            settings={settings.data!} catalog={instruments.data!.filter((i) => i.inCatalog)} readOnly={readOnly} />
          <Backup portfolioId={portfolio.id} readOnly={readOnly} onRestored={(result) => select(result.portfolio.id)} />
          <Appearance />
        </div>
        <div className="stack">
          <section>
            <h2 className="h2">Cartera</h2>
            <dl className="facts">
              <div><dt>Nombre</dt><dd>{portfolio.name}</dd></div>
              <div><dt>Divisa base</dt><dd>EUR</dd></div>
              <div><dt>Ficticia (demo)</dt><dd>{portfolio.demo ? 'Sí' : 'No'}</dd></div>
            </dl>
            <PortfolioPicker portfolios={portfolios} currentId={portfolio.id} onSelect={select} readOnly={readOnly} />
          </section>
          <PriceStatusTable rows={status.data!} byIsin={byIsin} />
          <section>
            <h2 className="h2">Aviso legal</h2>
            <p className="serif legal-copy">{LEGAL} {DATA_SOURCE_NOTE}{portfolio.demo ? ' La cartera mostrada es ficticia.' : ''}</p>
            {readOnly && <p className="notice">En la demo pública esta pantalla es de solo lectura.</p>}
          </section>
        </div>
      </div>
    </main>
  )
}

/** «Lo más llamativo»: estado de los últimos precios frente al umbral de dato antiguo. */
function priceFinding(rows: PriceStatus[], staleDays: number): string | null {
  const references = rows.filter((r) => r.role === 'referencia' && r.lastDate !== null)
  if (references.length === 0) return null
  const stale = references.filter((r) => r.ageDays !== null && r.ageDays > staleDays)
  if (stale.length > 0) {
    return `${stale.length} de ${references.length} ETF tienen un último precio con más de ${staleDays} días de antigüedad.`
  }
  const latest = references.map((r) => r.lastDate as string).sort().pop() as string
  return `los precios de ${references.length === 1 ? 'tu ETF llegan' : `los ${references.length} ETF llegan`} al ${date(latest)}; con estos umbrales no hay ningún aviso de dato antiguo.`
}

// --- comparador y avisos -----------------------------------------------------------------------------

function SettingsForm({ settings, catalog, readOnly }: { settings: Settings; catalog: Instrument[]; readOnly: boolean }) {
  const [alternative, setAlternative] = useState(settings.defaultAlternative ?? '')
  const [stale, setStale] = useState(String(settings.staleDays))
  const [deviation, setDeviation] = useState(String(settings.priceDeviationPct).replace('.', ','))
  const [problems, setProblems] = useState<Record<string, string[]>>({})
  const [saved, setSaved] = useState(false)
  const save = useSaveSettings(settings.portfolioId)

  function submit(event: FormEvent) {
    event.preventDefault()
    const local: Record<string, string[]> = {}
    const days = parseDecimal(stale)
    const pctValue = parseDecimal(deviation)
    if (days === null || !Number.isInteger(days)) local.staleDays = ['Indica un número entero de días.']
    if (pctValue === null) local.priceDeviationPct = ['Indica la desviación en porcentaje.']
    setProblems(local)
    setSaved(false)
    if (Object.keys(local).length > 0 || days === null || pctValue === null) return
    save.mutate({ defaultAlternative: alternative === '' ? null : alternative, staleDays: days, priceDeviationPct: pctValue }, {
      onSuccess: () => setSaved(true),
      onError: (error) => setProblems(error instanceof ApiError ? error.byField() : { '': [String(error)] }),
    })
  }

  return (
    <form className="form" onSubmit={submit} noValidate>
      <h2 className="h2">Comparador y avisos</h2>
      <Field label="Alternativa por defecto del comparador" problems={problems.defaultAlternative} hint="Si coincide con el activo de la compra, se usa la siguiente del catálogo.">
        <select value={alternative} disabled={readOnly} onChange={(e) => setAlternative(e.target.value)}>
          <option value="">Sin alternativa</option>
          {catalog.map((i) => <option key={i.isin} value={i.isin}>{codeOf(i, i.isin)} · {i.name}</option>)}
        </select>
      </Field>
      <div className="form-row">
        <Field label="Dato antiguo (días naturales)" problems={problems.staleDays} hint="Avisa si el último precio es más antiguo.">
          <input inputMode="numeric" value={stale} disabled={readOnly} onChange={(e) => setStale(e.target.value)} aria-invalid={!!problems.staleDays} />
        </Field>
        <Field label="Precio distinto del cierre (%)" problems={problems.priceDeviationPct} hint="Avisa al registrar una operación.">
          <input inputMode="decimal" value={deviation} disabled={readOnly} onChange={(e) => setDeviation(e.target.value)} aria-invalid={!!problems.priceDeviationPct} />
        </Field>
      </div>
      {problems['']?.map((m) => <p key={m} className="problem">{m}</p>)}
      {saved && <p className="notice" role="status">Ajustes guardados.</p>}
      {!readOnly && <div className="form-actions"><button type="submit" className="action" disabled={save.isPending}>Guardar ajustes</button></div>}
    </form>
  )
}

// --- copia de seguridad ------------------------------------------------------------------------------

function Backup({ portfolioId, readOnly, onRestored }: { portfolioId: number; readOnly: boolean; onRestored: (r: RestoreResult) => void }) {
  const source = useDataSource()
  const restore = useRestoreBackup()
  const [message, setMessage] = useState<string | null>(null)
  const [error, setError] = useState<unknown>(null)

  async function exportFile() {
    setError(null)
    try {
      const backup = await source.exportBackup(portfolioId)
      const blob = new Blob([JSON.stringify(backup, null, 2)], { type: 'application/json' })
      const link = document.createElement('a')
      link.href = URL.createObjectURL(blob)
      link.download = `cfinance-copia-${new Date().toISOString().slice(0, 10)}.json`
      link.click()
      URL.revokeObjectURL(link.href)
    } catch (e) {
      setError(e)
    }
  }

  async function importFile(event: ChangeEvent<HTMLInputElement>) {
    const file = event.target.files?.[0]
    event.target.value = ''
    if (!file) return
    setMessage(null)
    setError(null)
    let parsed: unknown
    try {
      parsed = JSON.parse(await file.text())
    } catch {
      setError(new Error('El fichero no es un JSON válido.'))
      return
    }
    restore.mutate(parsed, {
      onSuccess: (result) => {
        const warnings = result.warnings.length > 0 ? ` Avisos: ${result.warnings.map((w) => w.message).join(' ')}` : ''
        setMessage(`Se ha creado la cartera «${result.portfolio.name}» con ${result.trades} operaciones y ${result.cash} tramos de efectivo.${warnings}`)
        onRestored(result)
      },
      onError: setError,
    })
  }

  return (
    <section>
      <h2 className="h2">Copia de seguridad</h2>
      <p className="muted">
        Tus datos viven solo en tu máquina. La copia en JSON guarda operaciones, efectivo y ajustes de tu cartera; no es una importación del bróker.
      </p>
      <div className="form-actions">
        <button type="button" className="action" onClick={exportFile}>Exportar copia en JSON</button>
        {!readOnly && (
          <label className="text-button file-button">
            Importar copia…
            <input type="file" accept="application/json,.json" onChange={importFile} hidden />
          </label>
        )}
      </div>
      {!readOnly && <p className="notice">Importar una copia crea una cartera nueva con sus operaciones, efectivo y ajustes; no toca la actual.</p>}
      {message && <p className="notice" role="status">{message}</p>}
      {error !== null && <ErrorNote error={error} />}
    </section>
  )
}

// --- apariencia --------------------------------------------------------------------------------------

const THEMES: [ThemePreference, string][] = [['system', 'Según el sistema'], ['light', 'Claro'], ['dark', 'Oscuro']]

function Appearance() {
  const theme = useThemePreference()
  return (
    <section>
      <h2 className="h2">Apariencia</h2>
      <p className="muted small">La elección se guarda solo en este navegador.</p>
      <div className="segmented spaced" role="group" aria-label="Tema">
        {THEMES.map(([value, label]) => (
          <button key={value} type="button" aria-pressed={theme === value} onClick={() => setTheme(value)}>{label}</button>
        ))}
      </div>
    </section>
  )
}

// --- cartera -----------------------------------------------------------------------------------------

function PortfolioPicker({ portfolios, currentId, onSelect, readOnly }: {
  portfolios: { id: number; name: string }[]; currentId: number; onSelect: (id: number) => void; readOnly: boolean
}) {
  const create = useCreatePortfolio()
  const [name, setName] = useState('')
  const [adding, setAdding] = useState(false)

  function submit(event: FormEvent) {
    event.preventDefault()
    if (name.trim() === '') return
    create.mutate(name.trim(), { onSuccess: (created) => { setName(''); setAdding(false); onSelect(created.id) } })
  }

  return (
    <div className="stack small-gap">
      {portfolios.length > 1 && (
        <Field label="Cartera activa">
          <select value={currentId} onChange={(e) => onSelect(Number(e.target.value))}>
            {portfolios.map((p) => <option key={p.id} value={p.id}>{p.name}</option>)}
          </select>
        </Field>
      )}
      {!readOnly && (adding ? (
        <form className="inline-form" onSubmit={submit}>
          <Field label="Nombre de la nueva cartera"><input value={name} onChange={(e) => setName(e.target.value)} autoFocus /></Field>
          <div className="form-actions">
            <button type="submit" className="action" disabled={create.isPending}>Crear cartera</button>
            <button type="button" className="text-button" onClick={() => setAdding(false)}>Cancelar</button>
          </div>
          {create.isError && <ErrorNote error={create.error} />}
        </form>
      ) : <button type="button" className="text-button accent" onClick={() => setAdding(true)}>Crear otra cartera</button>)}
    </div>
  )
}

// --- estado de los precios ---------------------------------------------------------------------------

function PriceStatusTable({ rows, byIsin }: { rows: PriceStatus[]; byIsin: Map<string, Instrument> }) {
  const references = rows.filter((r) => r.role === 'referencia')
  const backups = new Map(rows.filter((r) => r.role === 'respaldo').map((r) => [r.isin, r]))
  const worst = [...backups.values()].filter((b) => b.backupDeviation !== null)
    .sort((x, y) => (y.backupDeviation as number) - (x.backupDeviation as number))[0]
  return (
    <section>
      <h2 className="h2">Estado de los precios</h2>
      <div className="table-scroll">
      <table className="table">
        <thead>
          <tr><th>Activo</th><th>Último precio</th><th className="num">Antigüedad</th><th>Listado</th></tr>
        </thead>
        <tbody>
          {references.map((r) => {
            const backup = backups.get(r.isin)
            return (
              <tr key={`${r.isin}-${r.symbol}`}>
                <td className="strong">{codeOf(byIsin.get(r.isin), r.isin)}</td>
                <td>{r.lastDate ? date(r.lastDate) : '\u2014'}</td>
                <td className="num">{r.ageDays === null ? '\u2014' : r.ageDays === 1 ? '1 día' : `${r.ageDays} días`}</td>
                <td>{marketName(r.market)}{backup?.firstDate ? ` · respaldo ${marketName(backup.market)} desde ${date(backup.firstDate)}` : ''}</td>
              </tr>
            )
          })}
        </tbody>
      </table>
      </div>
      {rows.some((r) => r.lastError) && (
        <p className="note">{rows.filter((r) => r.lastError).map((r) => `${r.symbol}: ${r.lastError}`).join(' ')}</p>
      )}
      {worst && (
        <p className="note">
          Desviación media del respaldo frente a la referencia: como mucho {pct(worst.backupDeviation, 1)}
          {' '}({codeOf(byIsin.get(worst.isin), worst.isin)}).
        </p>
      )}
    </section>
  )
}

function marketName(market: string): string {
  const names: Record<string, string> = { XETRA: 'Xetra', MILAN: 'Milán', MILÁN: 'Milán' }
  return names[market.toUpperCase()] ?? market
}
