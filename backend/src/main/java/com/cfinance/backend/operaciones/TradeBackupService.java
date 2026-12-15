package com.cfinance.backend.operaciones;

import com.cfinance.backend.analisis.PriceSeries;
import com.cfinance.backend.instrumentos.InstrumentRepository;
import com.cfinance.backend.validacion.RequestRejectedException;
import com.cfinance.backend.validacion.ValidationIssue;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Exporta e importa las operaciones de una cartera para la copia de seguridad. Al restaurar se aplican las
 * reglas del formulario y la cobertura de las ventas, pero no se comparan los precios: tras perder los datos
 * locales los precios aún no están descargados. Los instrumentos sí deben estar dados de alta.
 */
@Service
public class TradeBackupService {

    /** Una operación aceptada, con su posición en el fichero y la fecha de su motivo. */
    private record Accepted(TradeDraft draft, Instant motiveNotedAt) {
    }

    private final OperationRepository operations;
    private final InstrumentRepository instruments;
    private final LotService lotService;
    private final Clock clock;

    TradeBackupService(OperationRepository operations, InstrumentRepository instruments, LotService lotService, Clock clock) {
        this.operations = operations;
        this.instruments = instruments;
        this.lotService = lotService;
        this.clock = clock;
    }

    /** Las operaciones de la cartera, de la más antigua a la más reciente (a igualdad, por orden de alta). */
    @Transactional(readOnly = true)
    public List<TradeBackupItem> export(Long portfolioId) {
        return operations.findByPortfolioId(portfolioId).stream()
                .sorted(Comparator.comparing(OperationEntity::getDate).thenComparing(OperationEntity::getId))
                .map(e -> new TradeBackupItem(e.getIsin(), e.getDate(), e.getType().name().toLowerCase(Locale.ROOT),
                        e.getQuantity(), e.getPrice(), e.getCommission(), e.getAmountEur(), e.getMotive(), e.getMotiveNotedAt()))
                .toList();
    }

    /**
     * Guarda las operaciones en una cartera (normalmente recién creada) y recalcula sus lotes.
     *
     * @throws RequestRejectedException con todos los problemas a la vez; {@code field} lleva el índice, como
     *     {@code trades[3].quantity}
     */
    @Transactional
    public int restore(Long portfolioId, List<TradeBackupItem> items) {
        LocalDate today = LocalDate.now(clock);
        List<ValidationIssue> errors = new ArrayList<>();
        Set<String> unknownReported = new HashSet<>();
        Map<String, Boolean> known = new HashMap<>();
        Map<String, List<ExistingTrade>> seenByIsin = new HashMap<>();
        List<Accepted> accepted = new ArrayList<>();

        // Se valida en el orden en que cuentan las operaciones (fecha y, ese día, primero las compras).
        List<Integer> order = new ArrayList<>();
        for (int i = 0; i < items.size(); i++) {
            order.add(i);
        }
        order.sort(Comparator
                .comparing((Integer i) -> items.get(i).date(), Comparator.nullsLast(Comparator.<LocalDate>naturalOrder()))
                .thenComparing(i -> TradeType.parse(items.get(i).type()).orElse(TradeType.BUY) == TradeType.BUY ? 0 : 1)
                .thenComparing(Comparator.naturalOrder()));

        for (int index : order) {
            TradeBackupItem item = items.get(index);
            String isin = item.isin() == null ? "" : item.isin().strip().toUpperCase(Locale.ROOT);
            boolean isKnown = !isin.isEmpty() && known.computeIfAbsent(isin, instruments::existsById);
            TradeContext context = new TradeContext(isKnown, null, PriceSeries.of(Map.of()),
                    seenByIsin.getOrDefault(isin, List.of()), BigDecimal.ONE, Integer.MAX_VALUE, today);
            TradeValidation validation = TradeValidator.validateForRestore(new TradeRequest(null, item.isin(), item.date(),
                    item.type(), item.quantity(), item.price(), item.commission(), item.amountEur(), item.motive()), context);
            if (!validation.errors().isEmpty()) {
                for (ValidationIssue issue : validation.errors()) {
                    // Un instrumento sin dar de alta se dice una sola vez, no una por cada operación suya.
                    if (issue.code().equals("ISIN_DESCONOCIDO") && !unknownReported.add(isin)) {
                        continue;
                    }
                    errors.add(new ValidationIssue(issue.code(), "trades[" + index + "]." + issue.field(), issue.message()));
                }
                continue;
            }
            TradeDraft draft = validation.draft();
            accepted.add(new Accepted(draft, item.motiveNotedAt()));
            seenByIsin.computeIfAbsent(draft.isin(), k -> new ArrayList<>())
                    .add(new ExistingTrade(null, draft.date(), draft.type(), draft.quantity(), draft.price()));
        }
        if (!errors.isEmpty()) {
            throw RequestRejectedException.unprocessable(errors);
        }

        Instant now = Instant.now(clock);
        for (Accepted a : accepted) {
            operations.save(new OperationEntity(portfolioId, a.draft(), a.motiveNotedAt() == null ? now : a.motiveNotedAt()));
        }
        for (String isin : seenByIsin.keySet()) {
            lotService.rebuild(portfolioId, isin);
        }
        return accepted.size();
    }
}
