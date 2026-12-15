package com.cfinance.backend.efectivo;

import com.cfinance.backend.carteras.PortfolioRepository;
import com.cfinance.backend.validacion.RequestRejectedException;
import com.cfinance.backend.validacion.ValidationIssue;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Alta, consulta, edición y borrado de tramos de efectivo. */
@Service
public class CashService {

    private final CashRepository cash;
    private final PortfolioRepository portfolios;
    private final Clock clock;

    CashService(CashRepository cash, PortfolioRepository portfolios, Clock clock) {
        this.cash = cash;
        this.portfolios = portfolios;
        this.clock = clock;
    }

    @Transactional
    public CashView create(CashRequest request) {
        Long portfolioId = requirePortfolio(request.portfolioId());
        CashDraft draft = validated(request);
        requireFree(portfolioId, draft, null);
        return CashView.of(cash.save(new CashEntity(portfolioId, draft)));
    }

    @Transactional(readOnly = true)
    public List<CashView> list(Long portfolioId) {
        requirePortfolio(portfolioId);
        return cash.findByPortfolioIdOrderByNameAscSinceAsc(portfolioId).stream().map(CashView::of).toList();
    }

    @Transactional(readOnly = true)
    public Optional<CashView> find(Long id) {
        return cash.findById(id).map(CashView::of);
    }

    /** Vacío si el tramo no existe. */
    @Transactional
    public Optional<CashView> update(Long id, CashRequest request) {
        Optional<CashEntity> found = cash.findById(id);
        if (found.isEmpty()) {
            return Optional.empty();
        }
        CashEntity segment = found.get();
        if (request.portfolioId() != null && !request.portfolioId().equals(segment.getPortfolioId())) {
            throw RequestRejectedException.unprocessable(List.of(new ValidationIssue("CARTERA_NO_CAMBIABLE",
                    "portfolioId", "Un tramo no se puede mover a otra cartera.")));
        }
        CashDraft draft = validated(request);
        requireFree(segment.getPortfolioId(), draft, segment.getId());
        segment.apply(draft);
        return Optional.of(CashView.of(cash.saveAndFlush(segment)));
    }

    @Transactional
    public boolean delete(Long id) {
        if (!cash.existsById(id)) {
            return false;
        }
        cash.deleteById(id);
        return true;
    }

    private CashDraft validated(CashRequest request) {
        CashValidator.Result result = CashValidator.validate(request, LocalDate.now(clock));
        if (!result.errors().isEmpty()) {
            throw RequestRejectedException.unprocessable(result.errors());
        }
        return result.draft();
    }

    /** Un mismo nombre no puede tener dos tramos que empiecen el mismo día. */
    private void requireFree(Long portfolioId, CashDraft draft, Long ownId) {
        Optional<CashEntity> clash = cash.findByPortfolioIdAndNameAndSince(portfolioId, draft.name(), draft.since());
        if (clash.isPresent() && !clash.get().getId().equals(ownId)) {
            throw RequestRejectedException.conflict(List.of(new ValidationIssue("TRAMO_DUPLICADO", "since",
                    "Ya hay un tramo de «" + draft.name() + "» que empieza el " + draft.since() + ". Edítalo en lugar de crear otro.")));
        }
    }

    private Long requirePortfolio(Long portfolioId) {
        if (portfolioId == null) {
            throw RequestRejectedException.unprocessable(List.of(
                    new ValidationIssue("CARTERA_OBLIGATORIA", "portfolioId", "Indica la cartera.")));
        }
        if (!portfolios.existsById(portfolioId)) {
            throw RequestRejectedException.unprocessable(List.of(new ValidationIssue("CARTERA_DESCONOCIDA",
                    "portfolioId", "La cartera " + portfolioId + " no existe.")));
        }
        return portfolioId;
    }
}
