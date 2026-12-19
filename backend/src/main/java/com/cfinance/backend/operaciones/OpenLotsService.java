package com.cfinance.backend.operaciones;

import com.cfinance.backend.carteras.PortfolioRepository;
import com.cfinance.backend.validacion.RequestRejectedException;
import com.cfinance.backend.validacion.ValidationIssue;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Las compras de una cartera que todavía tienen participaciones sin vender (lotes FIFO abiertos). */
@Service
public class OpenLotsService {

    /** Lo que queda sin vender de una compra. */
    public record OpenLot(long purchaseId, String isin, LocalDate date, BigDecimal pendingQuantity) {
    }

    private final OperationRepository operations;
    private final PortfolioRepository portfolios;

    OpenLotsService(OperationRepository operations, PortfolioRepository portfolios) {
        this.operations = operations;
        this.portfolios = portfolios;
    }

    /** Lotes abiertos por fecha de compra y, a igualdad, por identificador. */
    @Transactional(readOnly = true)
    public List<OpenLot> open(Long portfolioId) {
        if (portfolioId == null || !portfolios.existsById(portfolioId)) {
            throw RequestRejectedException.unprocessable(List.of(new ValidationIssue(
                    "CARTERA_DESCONOCIDA", "portfolioId", "La cartera " + portfolioId + " no existe.")));
        }
        Map<String, List<OperationEntity>> byIsin = operations.findByPortfolioId(portfolioId).stream()
                .collect(Collectors.groupingBy(OperationEntity::getIsin));
        return byIsin.entrySet().stream()
                .flatMap(entry -> FifoLedger.compute(entry.getValue().stream()
                        .map(e -> new ExistingTrade(e.getId(), e.getDate(), e.getType(), e.getQuantity(), e.getPrice()))
                        .toList()).lots().stream()
                        .filter(lot -> lot.pendingQuantity().signum() > 0)
                        .map(lot -> new OpenLot(lot.purchaseId(), entry.getKey(), lot.date(), lot.pendingQuantity())))
                .sorted(Comparator.comparing(OpenLot::date).thenComparing(OpenLot::purchaseId))
                .toList();
    }
}
