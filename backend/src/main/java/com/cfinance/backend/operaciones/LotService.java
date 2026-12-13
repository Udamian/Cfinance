package com.cfinance.backend.operaciones;

import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Mantiene la tabla {@code lote}. Los lotes se derivan de las operaciones: tras cualquier alta, edición o
 * borrado se recalculan desde cero para el instrumento afectado (documento v2.0, sección 11.5).
 *
 * <p>Se actualizan las filas existentes en lugar de borrarlas y volver a insertarlas: así la restricción
 * de un lote por compra no puede chocar a mitad de la operación. Los lotes de compras borradas
 * desaparecen solos por la clave foránea con {@code ON DELETE CASCADE}.
 */
@Service
class LotService {

    private final OperationRepository operations;
    private final LotRepository lots;

    LotService(OperationRepository operations, LotRepository lots) {
        this.operations = operations;
        this.lots = lots;
    }

    @Transactional
    void rebuild(Long portfolioId, String isin) {
        List<ExistingTrade> trades = operations.findByPortfolioIdAndIsin(portfolioId, isin).stream()
                .map(e -> new ExistingTrade(e.getId(), e.getDate(), e.getType(), e.getQuantity(), e.getPrice()))
                .toList();
        FifoLedger.Result ledger = FifoLedger.compute(trades);
        if (ledger.lots().isEmpty()) {
            return;
        }

        Map<Long, LotEntity> existing = lots
                .findByPurchaseIdIn(ledger.lots().stream().map(FifoLedger.LotState::purchaseId).toList()).stream()
                .collect(Collectors.toMap(LotEntity::getPurchaseId, Function.identity()));
        for (FifoLedger.LotState state : ledger.lots()) {
            LotEntity entity = existing.get(state.purchaseId());
            if (entity == null) {
                lots.save(new LotEntity(state.purchaseId(), state.initialQuantity(), state.pendingQuantity()));
            } else {
                entity.update(state.initialQuantity(), state.pendingQuantity());
            }
        }
    }
}
