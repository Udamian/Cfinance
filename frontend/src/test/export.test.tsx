/// <reference types="node" />
/**
 * La demo con una exportación de verdad: `DEMO_DATA_DIR` apunta a la carpeta que ha generado `cfinance-demo`.
 * Sin esa variable no se ejecuta; en CI la carpeta sale del backend real con precios inventados.
 */
import { cleanup, screen, waitFor } from '@testing-library/react'
import { readFile } from 'node:fs/promises'
import { join } from 'node:path'
import { afterAll, beforeAll, describe, expect, it, vi } from 'vitest'
import { staticSource } from '../api/static.ts'
import App from '../App.tsx'
import { MENU } from '../lib/menu.ts'
import { mount } from './mount.tsx'

const folder = process.env.DEMO_DATA_DIR
const HORIZONS = [1, 3, 6, 12, 24, 36, 60]

describe.skipIf(!folder)('la demo con los datos exportados', () => {
  beforeAll(() => {
    window.scrollTo = () => {}
    vi.stubGlobal('fetch', async (url: string) => {
      try {
        return new Response(await readFile(join(folder as string, url.replace(/^data\//, '')), 'utf-8'))
      } catch {
        return new Response('', { status: 404 })
      }
    })
  })
  afterAll(() => vi.unstubAllGlobals())

  const source = staticSource('data')

  it('tiene todo lo que las pantallas pueden pedir', async () => {
    const [portfolio] = await source.portfolios()
    expect(portfolio.demo).toBe(true)
    const trades = await source.trades(portfolio.id)
    expect(trades.length).toBeGreaterThanOrEqual(6)
    for (const trade of trades) {
      await source.review(trade.id)
      await source.priceHistory(trade.isin, { portfolioId: portfolio.id })
      if (trade.type !== 'BUY') continue
      const comparison = await source.compare(trade.id)
      // Las compras de la demo tienen ya los tres plazos cumplidos (documento v2.0, sección 15.3).
      expect(comparison.horizons.map((h) => h.available)).toEqual([true, true, true])
      expect((await source.alternatives(trade.id)).alternatives.length).toBeGreaterThan(5)
    }
    for (const instrument of (await source.instruments()).filter((i) => i.inCatalog)) {
      for (const horizon of HORIZONS) await source.scenarios(instrument.isin, horizon)
    }
    for (const position of (await source.positions(portfolio.id)).positions) {
      await source.evolution(portfolio.id, position.isin)
    }
    await Promise.all([
      source.evolution(portfolio.id), source.inProgress(portfolio.id), source.cash(portfolio.id),
      source.settings(portfolio.id), source.priceStatus(), source.demo!(),
    ])
  })

  it.each(MENU.map((item) => item.to))('pinta %s sin errores', async (route) => {
    cleanup()
    const { container } = mount(<App />, source, route)
    await screen.findByText(/Demo con una cartera ficticia/)
    await waitFor(() => {
      expect(screen.queryAllByText(/Cargando/)).toHaveLength(0)
      expect(container.querySelector('main h1, main h2')).not.toBeNull()
    }, { timeout: 5000 })
    expect([...container.querySelectorAll('.state.error')].map((e) => e.textContent)).toEqual([])
  })
})
