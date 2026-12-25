import { afterEach, describe, expect, it, vi } from 'vitest'
import { staticSource } from './static.ts'

/** Sirve los ficheros de la demo desde un objeto: lo que no está da 404, como GitHub Pages. */
function serve(files: Record<string, unknown>) {
  const fetch = vi.fn(async (url: string) => (url in files
    ? new Response(JSON.stringify(files[url]))
    : new Response('<html>404</html>', { status: 404 })))
  vi.stubGlobal('fetch', fetch)
  return fetch
}

afterEach(() => vi.unstubAllGlobals())

describe('staticSource', () => {
  it('lee cada dato de su fichero y es de solo lectura', async () => {
    const fetch = serve({ './data/trades.json': [{ id: 1 }], './data/portfolio/evolution-IE1.json': { points: [] } })
    const source = staticSource('./data')
    expect(source.readOnly).toBe(true)
    expect(await source.trades(7)).toEqual([{ id: 1 }])
    await source.evolution(7, 'IE1')
    expect(fetch).toHaveBeenLastCalledWith('./data/portfolio/evolution-IE1.json')
    await expect(source.deleteTrade(1)).rejects.toMatchObject({ status: 405 })
    await expect(source.createCash({} as never)).rejects.toMatchObject({ status: 405 })
  })

  it('recorta la serie desde la fecha pedida', async () => {
    serve({ './data/instruments/IE1/history.json': { points: [{ date: '2025-01-02' }, { date: '2025-02-03' }], trades: [] } })
    const source = staticSource('./data')
    expect((await source.priceHistory('IE1', { from: '2025-02-01' })).points).toEqual([{ date: '2025-02-03' }])
    expect((await source.priceHistory('IE1', {})).points).toHaveLength(2)
  })

  it('busca la alternativa elegida entre las exportadas', async () => {
    serve({
      './data/trades/1/compare.json': { alternativeIsin: 'A' },
      './data/trades/1/alternatives.json': { alternatives: [{ alternativeIsin: 'B' }] },
    })
    const source = staticSource('./data')
    expect((await source.compare(1)).alternativeIsin).toBe('A')
    expect((await source.compare(1, 'B')).alternativeIsin).toBe('B')
    await expect(source.compare(1, 'Z')).rejects.toMatchObject({ status: 404 })
  })

  it('repite el rechazo que dio la API al exportar', async () => {
    const apiError = { status: 409, errors: [{ code: 'X', field: null, message: 'No hay alternativa.' }] }
    serve({ './data/trades/1/compare.json': { apiError }, './data/scenarios/IE1.json': { 12: { isin: 'IE1' }, 60: { apiError } } })
    const source = staticSource('./data')
    await expect(source.compare(1)).rejects.toMatchObject({ status: 409, message: 'No hay alternativa.' })
    await expect(source.scenarios('IE1', 60)).rejects.toMatchObject({ status: 409 })
    expect((await source.scenarios('IE1', 12)).isin).toBe('IE1')
    await expect(source.scenarios('IE2', 12)).rejects.toMatchObject({ status: 404 })
  })
})
