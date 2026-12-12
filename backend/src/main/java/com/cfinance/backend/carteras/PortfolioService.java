package com.cfinance.backend.carteras;

import com.cfinance.backend.validacion.RequestRejectedException;
import com.cfinance.backend.validacion.ValidationIssue;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PortfolioService {

    static final int MAX_NAME_LENGTH = 100;

    private final PortfolioRepository portfolios;

    PortfolioService(PortfolioRepository portfolios) {
        this.portfolios = portfolios;
    }

    @Transactional
    public PortfolioView create(PortfolioRequest request) {
        String name = request.name() == null ? "" : request.name().strip();
        if (name.isEmpty()) {
            throw RequestRejectedException.unprocessable(List.of(
                    new ValidationIssue("NOMBRE_OBLIGATORIO", "name", "Indica el nombre de la cartera.")));
        }
        if (name.length() > MAX_NAME_LENGTH) {
            throw RequestRejectedException.unprocessable(List.of(new ValidationIssue("NOMBRE_LARGO", "name",
                    "El nombre admite como máximo " + MAX_NAME_LENGTH + " caracteres.")));
        }
        return PortfolioView.of(portfolios.save(new PortfolioEntity(name, Boolean.TRUE.equals(request.demo()))));
    }

    @Transactional(readOnly = true)
    public List<PortfolioView> list() {
        return portfolios.findAll().stream().map(PortfolioView::of).toList();
    }
}
