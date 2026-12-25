import { screen } from '@testing-library/react'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { Shell } from '../components/Shell.tsx'
import { mockSource } from '../test/mockSource.ts'
import { mount } from '../test/mount.tsx'
import Ajustes from './Ajustes.tsx'
import Operaciones from './Operaciones.tsx'

// Lo que cambia en la demo pública: solo lectura y rotulada en todas las pantallas.

const demoSource = () => mockSource({
  readOnly: true,
  demo: async () => ({ cutOffDate: '2026-12-23', generatedOn: '2026-12-24', source: '', portfolioNotice: '' }),
})

describe('demo pública', () => {
  afterEach(() => vi.unstubAllEnvs())

  it('dice en el marco que la cartera es ficticia, de dónde salen los datos y hasta cuándo', async () => {
    mount(<Shell><p>contenido</p></Shell>, demoSource())
    expect(await screen.findByText(/Demo con una cartera ficticia, de solo lectura/)).toBeInTheDocument()
    expect(screen.getByText(/Datos de Yahoo Finance, uso demostrativo, hasta el 23\/12\/2026/)).toBeInTheDocument()
  })

  it('enlaza de vuelta a la ficha del portfolio desde el que se abre', async () => {
    vi.stubEnv('VITE_DEMO_HOME', '../../p/cfinance/')
    mount(<Shell><p>contenido</p></Shell>, demoSource())
    expect(await screen.findByRole('link', { name: 'Volver al portfolio' })).toHaveAttribute('href', '../../p/cfinance/')
  })

  it('en local no enseña ese rótulo', async () => {
    mount(<Shell><p>contenido</p></Shell>, mockSource())
    await screen.findByText('contenido')
    expect(screen.queryByText(/de solo lectura/)).not.toBeInTheDocument()
  })

  it('Operaciones enseña el cuaderno sin formulario ni botones de escribir', async () => {
    mount(<Operaciones />, demoSource())
    expect(await screen.findByRole('heading', { name: 'El cuaderno de operaciones' })).toBeInTheDocument()
    expect(screen.getAllByRole('listitem')).toHaveLength(7)
    expect(screen.queryByRole('button', { name: /Guardar|Editar|Borrar/ })).not.toBeInTheDocument()
    expect(screen.getAllByRole('link', { name: /Ver el análisis/ })).toHaveLength(7)
  })

  it('Ajustes no ofrece guardar ni copias de seguridad', async () => {
    mount(<Ajustes />, demoSource())
    await screen.findByRole('heading', { name: 'Ajustes' })
    expect(screen.queryByRole('button', { name: /Guardar|Exportar|Crear/ })).not.toBeInTheDocument()
    expect(screen.queryByRole('heading', { name: 'Copia de seguridad' })).not.toBeInTheDocument()
  })
})
