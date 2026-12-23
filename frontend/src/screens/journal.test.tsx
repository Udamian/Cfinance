import { fireEvent, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { initialState } from '../../mock/engine.ts'
import { setTheme } from '../lib/theme.ts'
import { mockSource } from '../test/mockSource.ts'
import { mount } from '../test/mount.tsx'
import Ajustes from './Ajustes.tsx'
import Analisis from './Analisis.tsx'
import Inicio from './Inicio.tsx'
import Operaciones from './Operaciones.tsx'

// Las pantallas con la cartera de demostración completa: comprueban lo que la persona lee y lo que se envía.

describe('Inicio', () => {
  it('enseña el patrimonio y abre el Corte de la última compra con su motivo', async () => {
    mount(<Inicio />, mockSource())
    expect(await screen.findByText('Patrimonio a 4 de diciembre de 2026')).toBeInTheDocument()
    expect(await screen.findByRole('heading', { name: /Compra del 14\/10\/2025 · VUAA/ })).toBeInTheDocument()
    expect(screen.getByText(/no intento adivinar el momento/)).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Ver el análisis completo' })).toHaveAttribute('href', '/analisis?op=6')
  })

  it('cambia el Corte al elegir otra operación', async () => {
    mount(<Inicio />, mockSource())
    const trades = await screen.findByRole('list', { name: 'Operaciones' })
    await userEvent.click(within(trades).getByRole('button', { name: /11\/02\/2025/ }))
    expect(await screen.findByRole('heading', { name: /Compra del 11\/02\/2025/ })).toBeInTheDocument()
  })

  it('invita a registrar la primera operación si la cartera está vacía', async () => {
    mount(<Inicio />, mockSource({}, { ...initialState(), trades: [] }))
    expect(await screen.findByRole('heading', { name: 'Tu cartera está vacía' })).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Registrar una operación' })).toHaveAttribute('href', '/operaciones')
  })
})

describe('Operaciones', () => {
  it('lista el cuaderno de la más reciente a la más antigua, avisando de las que no tienen motivo', async () => {
    const state = initialState()
    state.trades[0].motive = null
    mount(<Operaciones />, mockSource({}, state))
    await screen.findByRole('heading', { name: 'Tu cuaderno de operaciones' })
    const entries = screen.getAllByRole('listitem')
    expect(entries).toHaveLength(7)
    expect(entries[0]).toHaveTextContent('Venta del 12/11/2025')
    expect(entries[6]).toHaveTextContent('Compra del 14/01/2025')
    expect(entries[6]).toHaveTextContent('Sin motivo anotado.')
  })

  it('pide confirmación antes de borrar', async () => {
    const deleteTrade = vi.fn(async () => {})
    mount(<Operaciones />, mockSource({ deleteTrade }))
    await userEvent.click(await screen.findByRole('button', { name: 'Borrar la operación del 14/10/2025' }))
    expect(deleteTrade).not.toHaveBeenCalled()
    await userEvent.click(screen.getByRole('button', { name: 'Sí, borrar' }))
    expect(deleteTrade).toHaveBeenCalledWith(6)
  })

  it('señala los campos que faltan sin enviar nada', async () => {
    const createTrade = vi.fn()
    mount(<Operaciones />, mockSource({ createTrade }))
    await userEvent.click(await screen.findByRole('button', { name: 'Guardar operación' }))
    expect(screen.getByText('Elige un instrumento.')).toBeInTheDocument()
    expect(screen.getByText('La fecha es obligatoria.')).toBeInTheDocument()
    expect(screen.getByText('La cantidad es obligatoria.')).toBeInTheDocument()
    expect(screen.getByText('El precio es obligatorio.')).toBeInTheDocument()
    expect(createTrade).not.toHaveBeenCalled()
  })

  it('envía los decimales escritos con coma como números', async () => {
    const createTrade = vi.fn(async () => ({ trade: initialState().trades[0], warnings: [] }))
    mount(<Operaciones />, mockSource({ createTrade }))
    await userEvent.selectOptions(await screen.findByRole('combobox', { name: /Instrumento/ }), 'IE00DEMO0001')
    fireEvent.change(screen.getByLabelText('Fecha'), { target: { value: '2026-03-02' } })
    await userEvent.type(screen.getByLabelText('Cantidad'), '2,5')
    await userEvent.type(screen.getByLabelText('Precio unitario (€)'), '101,28')
    await userEvent.click(screen.getByRole('button', { name: 'Guardar operación' }))
    await waitFor(() => expect(createTrade).toHaveBeenCalledWith(expect.objectContaining({
      portfolioId: 1, isin: 'IE00DEMO0001', date: '2026-03-02', type: 'buy', quantity: 2.5, price: 101.28,
      commission: null, amountEur: null, motive: null,
    })))
    expect(await screen.findByText('Operación guardada.')).toBeInTheDocument()
  })
})

describe('Análisis', () => {
  it('abre la operación que dice la dirección y permite elegir otra', async () => {
    mount(<Analisis />, mockSource(), '/analisis?op=1')
    expect(await screen.findByRole('heading', { name: /Compra del 14\/01\/2025/ })).toBeInTheDocument()
    expect(await screen.findByRole('heading', { name: /El mismo dinero en/ })).toBeInTheDocument()
    const picker = screen.getByRole('navigation', { name: 'Operaciones' })
    await userEvent.click(within(picker).getByRole('button', { name: /venta/ }))
    expect(await screen.findByRole('heading', { name: /Venta del 12\/11\/2025/ })).toBeInTheDocument()
    expect(screen.queryByRole('heading', { name: /El mismo dinero en/ })).not.toBeInTheDocument()
  })
})

describe('Ajustes', () => {
  afterEach(() => setTheme('system'))

  it('guarda los umbrales escritos con coma', async () => {
    const updateSettings = vi.fn(async () => initialState().settings)
    mount(<Ajustes />, mockSource({ updateSettings }))
    const deviation = await screen.findByLabelText(/Precio distinto del cierre/)
    await userEvent.clear(deviation)
    await userEvent.type(deviation, '7,5')
    await userEvent.click(screen.getByRole('button', { name: 'Guardar ajustes' }))
    await waitFor(() => expect(updateSettings).toHaveBeenCalledWith(1, {
      defaultAlternative: 'IE00DEMO0005', staleDays: 5, priceDeviationPct: 7.5,
    }))
    expect(await screen.findByText('Ajustes guardados.')).toBeInTheDocument()
  })

  it('permite forzar el tema y volver al del sistema', async () => {
    mount(<Ajustes />, mockSource())
    await userEvent.click(await screen.findByRole('button', { name: 'Oscuro' }))
    expect(document.documentElement.dataset.theme).toBe('dark')
    await userEvent.click(screen.getByRole('button', { name: 'Según el sistema' }))
    expect(document.documentElement.dataset.theme).toBeUndefined()
  })
})
