import { useMutation, useQueries, useQuery, useQueryClient } from '@tanstack/react-query'
import { useDataSource } from './context.tsx'
import type {
  CashRequest, InstrumentRequest, IsoDate, SettingsRequest, TradeRequest,
} from './types.ts'

/** Consultas de lectura: una por endpoint. Las claves incluyen la cartera para no mezclar datos. */

export function usePortfolios() {
  const source = useDataSource()
  return useQuery({ queryKey: ['portfolios'], queryFn: () => source.portfolios() })
}

/** Solo responde en la demo pública. */
export function useDemo() {
  const source = useDataSource()
  return useQuery({ queryKey: ['demo'], queryFn: () => source.demo!(), enabled: source.demo !== undefined })
}

export function useInstruments() {
  const source = useDataSource()
  return useQuery({ queryKey: ['instruments'], queryFn: () => source.instruments() })
}

export function usePositions(portfolioId: number) {
  const source = useDataSource()
  return useQuery({ queryKey: ['positions', portfolioId], queryFn: () => source.positions(portfolioId) })
}

export function useEvolution(portfolioId: number, isin?: string) {
  const source = useDataSource()
  return useQuery({
    queryKey: ['evolution', portfolioId, isin ?? null],
    queryFn: () => source.evolution(portfolioId, isin),
  })
}

export function useTrades(portfolioId: number) {
  const source = useDataSource()
  return useQuery({ queryKey: ['trades', portfolioId], queryFn: () => source.trades(portfolioId) })
}

export function useReview(tradeId: number | null) {
  const source = useDataSource()
  return useQuery({
    queryKey: ['review', tradeId],
    queryFn: () => source.review(tradeId as number),
    enabled: tradeId !== null,
  })
}

/** La revisión de cada compra (comparte caché con `useReview`): sirve para buscar el hallazgo de Inicio. */
export function useReviews(tradeIds: number[]) {
  const source = useDataSource()
  return useQueries({
    queries: tradeIds.map((id) => ({ queryKey: ['review', id], queryFn: () => source.review(id) })),
  })
}

export function usePriceHistory(isin: string | null, portfolioId: number, from?: IsoDate) {
  const source = useDataSource()
  return useQuery({
    queryKey: ['history', isin, portfolioId, from ?? null],
    queryFn: () => source.priceHistory(isin as string, { portfolioId, from }),
    enabled: isin !== null,
  })
}

export function useScenario(isin: string | null, horizonMonths: number) {
  const source = useDataSource()
  return useQuery({
    queryKey: ['scenario', isin, horizonMonths],
    queryFn: () => source.scenarios(isin as string, horizonMonths),
    enabled: isin !== null,
  })
}

export function useInProgress(portfolioId: number) {
  const source = useDataSource()
  return useQuery({ queryKey: ['in-progress', portfolioId], queryFn: () => source.inProgress(portfolioId) })
}

export function useAlternatives(tradeId: number | null) {
  const source = useDataSource()
  return useQuery({
    queryKey: ['alternatives', tradeId],
    queryFn: () => source.alternatives(tradeId as number),
    enabled: tradeId !== null,
  })
}

export function useComparison(tradeId: number | null, alternativeIsin?: string) {
  const source = useDataSource()
  return useQuery({
    queryKey: ['compare', tradeId, alternativeIsin ?? null],
    queryFn: () => source.compare(tradeId as number, alternativeIsin),
    enabled: tradeId !== null,
  })
}

export function useCash(portfolioId: number) {
  const source = useDataSource()
  return useQuery({ queryKey: ['cash', portfolioId], queryFn: () => source.cash(portfolioId) })
}

export function useSettings(portfolioId: number) {
  const source = useDataSource()
  return useQuery({ queryKey: ['settings', portfolioId], queryFn: () => source.settings(portfolioId) })
}

export function usePriceStatus() {
  const source = useDataSource()
  return useQuery({ queryKey: ['priceStatus'], queryFn: () => source.priceStatus() })
}

/**
 * Mutaciones de escritura. Los datos son pocos y todo se deriva de las operaciones, así que tras cualquier
 * cambio se invalida todo: es más simple y no deja nunca una pantalla con cifras de antes.
 */
function useWrite<Args, Result>(run: (args: Args) => Promise<Result>) {
  const client = useQueryClient()
  return useMutation({
    mutationFn: run,
    onSuccess: () => client.invalidateQueries(),
  })
}

export function useSaveTrade() {
  const source = useDataSource()
  return useWrite(({ id, request }: { id: number | null; request: TradeRequest }) =>
    id === null ? source.createTrade(request) : source.updateTrade(id, request))
}

export function useDeleteTrade() {
  const source = useDataSource()
  return useWrite((id: number) => source.deleteTrade(id))
}

export function useSaveCash() {
  const source = useDataSource()
  return useWrite(({ id, request }: { id: number | null; request: CashRequest }) =>
    id === null ? source.createCash(request) : source.updateCash(id, request))
}

export function useDeleteCash() {
  const source = useDataSource()
  return useWrite((id: number) => source.deleteCash(id))
}

export function useSaveSettings(portfolioId: number) {
  const source = useDataSource()
  return useWrite((request: SettingsRequest) => source.updateSettings(portfolioId, request))
}

export function useSaveInstrument() {
  const source = useDataSource()
  return useWrite(({ isin, request }: { isin: string | null; request: InstrumentRequest }) =>
    isin === null ? source.createInstrument(request) : source.updateInstrument(isin, request))
}

export function useCreatePortfolio() {
  const source = useDataSource()
  return useWrite((name: string) => source.createPortfolio(name))
}

export function useRestoreBackup() {
  const source = useDataSource()
  return useWrite((file: unknown) => source.restoreBackup(file))
}
