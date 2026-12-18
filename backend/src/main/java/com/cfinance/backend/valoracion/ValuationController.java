package com.cfinance.backend.valoracion;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
class ValuationController {

    private final PortfolioValuationService service;

    ValuationController(PortfolioValuationService service) {
        this.service = service;
    }

    @GetMapping("/positions")
    PositionsView positions(@RequestParam("portfolioId") Long portfolioId) {
        return service.positions(portfolioId);
    }

    @GetMapping("/portfolio/evolution")
    EvolutionView evolution(
            @RequestParam("portfolioId") Long portfolioId,
            @RequestParam(name = "isin", required = false) String isin) {
        return service.evolution(portfolioId, isin);
    }
}
